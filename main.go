// MHealth — self-hosted Apple Health dashboard. Single binary; the Svelte UI is embedded from web/dist.
package main

import (
	"crypto/subtle"
	"database/sql"
	"embed"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"log"
	"net/http"
	"os"
	"regexp"
	"strconv"
	"strings"
	"time"

	_ "modernc.org/sqlite"
)

//go:embed all:web/dist
var webDist embed.FS

type config struct {
	Name         string `json:"name"`
	StepGoal     int    `json:"stepGoal"`
	SleepGoalMin int    `json:"sleepGoalMin"`
	Host         string `json:"host"`
}

type sample struct {
	Start  string `json:"start"`
	End    string `json:"end"`
	Value  any    `json:"value"`
	Source string `json:"source"`
}

type server struct {
	db                        *sql.DB
	token, authUser, authPass string
	cfg                       config
}

func env(k, def string) string {
	if v := os.Getenv(k); v != "" {
		return v
	}
	return def
}

func envInt(k string, def int) int {
	n, err := strconv.Atoi(os.Getenv(k))
	if err != nil {
		return def
	}
	return n
}

func eq(a, b string) bool { return subtle.ConstantTimeCompare([]byte(a), []byte(b)) == 1 }

func writeJSON(w http.ResponseWriter, code int, v any) {
	w.Header().Set("content-type", "application/json")
	w.WriteHeader(code)
	json.NewEncoder(w).Encode(v)
}

// parseTime accepts RFC 3339 with or without fractional seconds and normalizes to UTC,
// so string comparison in SQLite orders correctly.
func parseTime(s string) (string, error) {
	t, err := time.Parse(time.RFC3339Nano, s)
	if err != nil {
		return "", err
	}
	return t.UTC().Format("2006-01-02T15:04:05.000Z"), nil
}

func openDB(path string) (*sql.DB, error) {
	db, err := sql.Open("sqlite", path+"?_pragma=journal_mode(WAL)&_pragma=busy_timeout(5000)")
	if err != nil {
		return nil, err
	}
	db.SetMaxOpenConns(1) // ponytail: single writer connection; plenty for one owner's data.
	_, err = db.Exec(`
		CREATE TABLE IF NOT EXISTS samples (
			type TEXT NOT NULL, start TEXT NOT NULL, end TEXT NOT NULL,
			value TEXT NOT NULL, source TEXT NOT NULL DEFAULT '',
			PRIMARY KEY (type, start, end, source));
		CREATE INDEX IF NOT EXISTS samples_start ON samples (type, start);
		CREATE TABLE IF NOT EXISTS syncs (at TEXT NOT NULL, via TEXT NOT NULL, count INTEGER NOT NULL);`)
	return db, err
}

// ingest stores {steps:[...], sleep:[...], via} atomically; re-sent samples are upserted.
func (s *server) ingest(body []byte) (int, error) {
	var in struct {
		Steps []sample `json:"steps"`
		Sleep []sample `json:"sleep"`
		Via   string   `json:"via"`
	}
	// Column form, sent by the bundled iOS Shortcut: newline-separated lists, no Repeat loop needed.
	var cols map[string]string
	if err := json.Unmarshal(body, &in); err != nil {
		return 0, fmt.Errorf("invalid JSON: %w", err)
	}
	json.Unmarshal(body, &cols) // non-string fields fail to decode; those keys are ignored
	for typ, dst := range map[string]*[]sample{"steps": &in.Steps, "sleep": &in.Sleep} {
		list, err := fromColumns(cols, typ)
		if err != nil {
			return 0, err
		}
		*dst = append(*dst, list...)
	}
	tx, err := s.db.Begin()
	if err != nil {
		return 0, err
	}
	defer tx.Rollback()
	stmt, err := tx.Prepare(`INSERT INTO samples (type, start, end, value, source) VALUES (?, ?, ?, ?, ?)
		ON CONFLICT DO UPDATE SET value = excluded.value`)
	if err != nil {
		return 0, err
	}
	count := 0
	for typ, list := range map[string][]sample{"steps": in.Steps, "sleep": in.Sleep} {
		for _, smp := range list {
			start, err1 := parseTime(smp.Start)
			end, err2 := parseTime(smp.End)
			if err1 != nil || err2 != nil || smp.Value == nil {
				return 0, fmt.Errorf("invalid %s sample: %+v", typ, smp)
			}
			if _, err := stmt.Exec(typ, start, end, fmt.Sprint(smp.Value), smp.Source); err != nil {
				return 0, err
			}
			count++
		}
	}
	via := in.Via
	if via == "" {
		via = "API"
	}
	if _, err := tx.Exec(`INSERT INTO syncs VALUES (?, ?, ?)`, time.Now().UTC().Format(time.RFC3339), via, count); err != nil {
		return 0, err
	}
	return count, tx.Commit()
}

// groupSep matches a thousands separator ("1,240" or id-ID "1.240"); Shortcuts formats numbers by locale.
var groupSep = regexp.MustCompile(`[.,](\d{3})\b`)

// fromColumns zips {typ}_start / _end / _value / _source (newline-separated) into samples.
func fromColumns(cols map[string]string, typ string) ([]sample, error) {
	lines := func(k string) []string {
		v := strings.TrimSpace(strings.ReplaceAll(cols[typ+"_"+k], "\r", ""))
		if v == "" {
			return nil
		}
		return strings.Split(v, "\n")
	}
	start, end, value, source := lines("start"), lines("end"), lines("value"), lines("source")
	if len(end) != len(start) || len(value) != len(start) {
		return nil, fmt.Errorf("%s columns differ in length: start %d, end %d, value %d", typ, len(start), len(end), len(value))
	}
	out := make([]sample, len(start))
	for i := range start {
		v := strings.TrimSpace(value[i])
		if typ == "steps" {
			// ponytail: treats ".ddd"/",ddd" as grouping, so a step count with 3 decimals would misparse; steps are integers.
			v = strings.ReplaceAll(groupSep.ReplaceAllString(v, "$1"), ",", ".")
			if _, err := strconv.ParseFloat(v, 64); err != nil {
				return nil, fmt.Errorf("invalid steps value %q", value[i])
			}
		}
		out[i] = sample{Start: strings.TrimSpace(start[i]), End: strings.TrimSpace(end[i]), Value: v}
		if len(source) == len(start) {
			out[i].Source = strings.TrimSpace(source[i])
		}
	}
	return out, nil
}

func (s *server) query(typ, from, to string) ([]sample, error) {
	rows, err := s.db.Query(`SELECT start, end, value, source FROM samples
		WHERE type = ? AND end >= ? AND start < ? ORDER BY start`, typ, from, to)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	out := []sample{}
	for rows.Next() {
		var smp sample
		var v string
		if err := rows.Scan(&smp.Start, &smp.End, &v, &smp.Source); err != nil {
			return nil, err
		}
		smp.Value = v
		out = append(out, smp)
	}
	return out, rows.Err()
}

func (s *server) handleIngest(w http.ResponseWriter, r *http.Request) {
	// Pasting a token into iOS often drags along a space or newline; tolerate that.
	got := strings.TrimSpace(strings.TrimPrefix(strings.TrimSpace(r.Header.Get("Authorization")), "Bearer"))
	if !eq(got, s.token) {
		// Log shape, never the value, so a mismatch is debuggable without leaking the token.
		log.Printf("ingest from %s: bad token (got %d chars, want %d; Authorization header present: %t)",
			r.RemoteAddr, len(got), len(s.token), r.Header.Get("Authorization") != "")
		writeJSON(w, 401, map[string]string{"error": "bad token"})
		return
	}
	body, err := io.ReadAll(http.MaxBytesReader(w, r.Body, 20<<20))
	if err != nil {
		writeJSON(w, 413, map[string]string{"error": "too large"})
		return
	}
	n, err := s.ingest(body)
	if err != nil {
		log.Printf("ingest from %s rejected: %v", r.RemoteAddr, err)
		writeJSON(w, 400, map[string]string{"error": err.Error()})
		return
	}
	log.Printf("ingest from %s: %d samples", r.RemoteAddr, n)
	writeJSON(w, 200, map[string]any{"ok": true, "count": n})
}

func (s *server) handleData(w http.ResponseWriter, r *http.Request) {
	from, err1 := parseTime(r.URL.Query().Get("from"))
	to, err2 := parseTime(r.URL.Query().Get("to"))
	if err1 != nil || err2 != nil {
		writeJSON(w, 400, map[string]string{"error": "from/to required (RFC 3339)"})
		return
	}
	fail := func(err error) { log.Print(err); writeJSON(w, 500, map[string]string{"error": "internal error"}) }
	steps, err := s.query("steps", from, to)
	if err != nil {
		fail(err)
		return
	}
	sleep, err := s.query("sleep", from, to)
	if err != nil {
		fail(err)
		return
	}
	var lastSync any // null until the first ingest
	var at, via string
	if err := s.db.QueryRow(`SELECT at, via FROM syncs ORDER BY at DESC LIMIT 1`).Scan(&at, &via); err == nil {
		lastSync = map[string]string{"at": at, "via": via}
	} else if !errors.Is(err, sql.ErrNoRows) {
		fail(err)
		return
	}
	cfg := s.cfg
	cfg.Host = r.Host
	writeJSON(w, 200, map[string]any{"steps": steps, "sleep": sleep, "lastSync": lastSync, "config": cfg})
}

// basicAuth guards everything except ingest (which has its own token) when AUTH_USER is set.
func (s *server) basicAuth(next http.Handler) http.Handler {
	if s.authUser == "" {
		return next
	}
	want := "Basic " + base64.StdEncoding.EncodeToString([]byte(s.authUser+":"+s.authPass))
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if !eq(r.Header.Get("Authorization"), want) {
			w.Header().Set("WWW-Authenticate", `Basic realm="MHealth"`)
			w.WriteHeader(401)
			return
		}
		next.ServeHTTP(w, r)
	})
}

func (s *server) routes() http.Handler {
	dist, _ := fs.Sub(webDist, "web/dist")
	app := http.NewServeMux()
	app.HandleFunc("GET /api/data", s.handleData)
	app.Handle("GET /", http.FileServerFS(dist))

	mux := http.NewServeMux()
	mux.HandleFunc("POST /api/ingest", s.handleIngest)
	mux.Handle("/", s.basicAuth(app))
	return mux
}

func main() {
	s := &server{
		token:    os.Getenv("INGEST_TOKEN"),
		authUser: os.Getenv("AUTH_USER"),
		authPass: os.Getenv("AUTH_PASS"),
		cfg: config{
			Name:         env("NAME", "Owner"),
			StepGoal:     envInt("STEP_GOAL", 10000),
			SleepGoalMin: envInt("SLEEP_GOAL_MIN", 480),
		},
	}
	if s.token == "" {
		log.Fatal("INGEST_TOKEN is required")
	}
	db, err := openDB(env("DB_PATH", "mhealth.db"))
	if err != nil {
		log.Fatal(err)
	}
	s.db = db
	addr := ":" + env("PORT", "8080")
	log.Printf("MHealth on http://localhost%s", addr)
	log.Fatal(http.ListenAndServe(addr, s.routes()))
}
