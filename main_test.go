package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"strings"
	"testing"
)

func TestIngestAndQuery(t *testing.T) {
	db, err := openDB(filepath.Join(t.TempDir(), "t.db"))
	if err != nil {
		t.Fatal(err)
	}
	s := &server{db: db, token: "tok", cfg: config{Name: "T", StepGoal: 10000, SleepGoalMin: 480}}
	h := s.routes()
	do := func(method, path, auth, body string) *httptest.ResponseRecorder {
		req := httptest.NewRequest(method, path, strings.NewReader(body))
		if auth != "" {
			req.Header.Set("Authorization", auth)
		}
		rec := httptest.NewRecorder()
		h.ServeHTTP(rec, req)
		return rec
	}
	payload := `{"via":"Shortcuts",
		"steps":[{"start":"2026-12-01T08:00:00+07:00","end":"2026-12-01T09:00:00+07:00","value":1240,"source":"iPhone"}],
		"sleep":[{"start":"2026-11-30T23:04:00.5+07:00","end":"2026-11-30T23:31:00+07:00","value":"Asleep Core","source":"Watch"}]}`

	if c := do("POST", "/api/ingest", "Bearer nope", payload).Code; c != 401 {
		t.Fatalf("bad token: got %d", c)
	}
	if c := do("POST", "/api/ingest", "Bearer tok", `{"steps":[{"start":"x","end":"y","value":1}]}`).Code; c != 400 {
		t.Fatalf("bad sample: got %d", c)
	}
	for range 2 { // second send must dedupe, not duplicate
		if rec := do("POST", "/api/ingest", "Bearer tok", payload); rec.Code != 200 {
			t.Fatalf("ingest: %d %s", rec.Code, rec.Body)
		}
	}

	rec := do("GET", "/api/data?from=2026-11-30T00:00:00Z&to=2026-12-02T00:00:00Z", "", "")
	var got struct {
		Steps    []sample          `json:"steps"`
		Sleep    []sample          `json:"sleep"`
		LastSync map[string]string `json:"lastSync"`
	}
	if err := json.Unmarshal(rec.Body.Bytes(), &got); err != nil {
		t.Fatal(rec.Code, rec.Body)
	}
	if len(got.Steps) != 1 || len(got.Sleep) != 1 || got.Steps[0].Value != "1240" || got.LastSync["via"] != "Shortcuts" {
		t.Fatalf("unexpected data: %+v", got)
	}
	if got.Steps[0].Start != "2026-12-01T01:00:00.000Z" {
		t.Fatalf("start not normalized to UTC: %s", got.Steps[0].Start)
	}

	s.authUser, s.authPass = "u", "p"
	h = s.routes()
	if c := do("GET", "/api/data?from=2026-11-30T00:00:00Z&to=2026-12-02T00:00:00Z", "", "").Code; c != http.StatusUnauthorized {
		t.Fatalf("basic auth not enforced: %d", c)
	}
	if c := do("POST", "/api/ingest", "Bearer tok", payload).Code; c != 200 {
		t.Fatalf("ingest must bypass basic auth: %d", c)
	}
}

func TestFromColumns(t *testing.T) {
	cols := map[string]string{
		"steps_start":  "2026-12-01T08:00:00+07:00\n2026-12-01T09:00:00+07:00\n",
		"steps_end":    "2026-12-01T09:00:00+07:00\n2026-12-01T10:00:00+07:00",
		"steps_value":  "1.240\n87",
		"steps_source": "",
	}
	got, err := fromColumns(cols, "steps")
	if err != nil || len(got) != 2 || got[0].Value != "1240" || got[1].Value != "87" || got[0].Source != "" {
		t.Fatalf("steps: %+v %v", got, err)
	}
	if got, err := fromColumns(cols, "sleep"); err != nil || len(got) != 0 {
		t.Fatalf("empty sleep: %+v %v", got, err)
	}
	cols["steps_end"] = "2026-12-01T09:00:00+07:00"
	if _, err := fromColumns(cols, "steps"); err == nil {
		t.Fatal("mismatched columns must be rejected")
	}
}
