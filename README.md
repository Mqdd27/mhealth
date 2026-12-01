# MHealth

Dashboard self-hosted untuk data sleep & steps dari Apple Health. Server Go (stdlib + SQLite pure-Go, tanpa CGO) dengan UI Svelte yang di-embed ke dalam satu binary.

## Build & jalankan

Butuh Go ≥ 1.24 dan Node ≥ 20 (Node hanya untuk build UI).

```sh
make build                      # build web/ → web/dist, lalu go build → ./mhealth
INGEST_TOKEN=$(openssl rand -hex 24) NAME="Ahmad Miqdad" ./mhealth
# buka http://localhost:8080
```

Cross-compile untuk server (mis. Raspberry Pi / VPS ARM): `GOOS=linux GOARCH=arm64 go build -o mhealth .` setelah `make web`.

Development UI dengan hot reload:

```sh
INGEST_TOKEN=dev ./mhealth      # API di :8080
cd web && npm run dev           # Vite di :5173, /api di-proxy ke :8080
```

Test: `make test`.

## Docker

Image `scratch` sekitar 15 MB, jalan sebagai non-root, data di volume `/data`.

```sh
echo "INGEST_TOKEN=$(openssl rand -hex 24)" > .env   # tambah NAME, AUTH_USER, AUTH_PASS kalau perlu
docker compose up -d --build
```

Env vars:

| Var | Default | Fungsi |
|---|---|---|
| `INGEST_TOKEN` | — (wajib) | Bearer token untuk `POST /api/ingest` |
| `AUTH_USER` / `AUTH_PASS` | kosong | Basic auth untuk dashboard (disarankan kalau server bisa diakses dari luar LAN) |
| `NAME` | `Owner` | Nama di sapaan & sidebar |
| `STEP_GOAL` | `10000` | Target langkah harian |
| `SLEEP_GOAL_MIN` | `480` | Target tidur (menit) |
| `PORT` / `DB_PATH` | `8080` / `mhealth.db` | |

Data demo (45 hari, lewat endpoint ingest yang asli, sekaligus self-check):

```sh
INGEST_TOKEN=... node scripts/demo.mjs http://localhost:8080
```

## Kirim data dari iPhone (Shortcuts)

Apple Health tidak punya API server, jadi iPhone yang push. Buat Shortcut:

1. **Find Health Samples** → Steps, start date in the last 2 days.
2. **Find Health Samples** → Sleep Analysis, start date in the last 2 days.
3. Ubah tiap sample jadi `{start, end, value, source}` (Repeat with Each + Dictionary). Untuk sleep, `value` = nilai sample (`Asleep Core`, `Asleep Deep`, `Asleep REM`, `Awake`, `In Bed`).
4. **Get Contents of URL** → `POST https://<server>/api/ingest`, header `Authorization: Bearer <INGEST_TOKEN>`, body JSON:

```json
{ "via": "Shortcuts", "steps": [ ... ], "sleep": [ ... ] }
```

5. Jadwalkan lewat Automation (mis. tiap pagi jam 9 & malam jam 9).

Kirim ulang aman: sample di-dedupe per `(type, start, end, source)`.
