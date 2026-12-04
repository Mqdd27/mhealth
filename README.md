# MHealth

Dashboard self-hosted untuk data sleep & steps dari Apple Health. Server Go (stdlib + SQLite pure-Go, tanpa CGO) dengan UI Svelte yang di-embed ke dalam satu binary.

## Tech stack

- **Go**: server pakai stdlib `net/http`, SQLite pure-Go (`modernc.org/sqlite`, tanpa CGO), satu binary statis.
- **Svelte + Vite**: UI di `web/`, hasil build `web/dist` di-embed ke binary Go.
- **Docker**: multi-stage build (`node:24` → `golang:1.27` → `scratch`).
- Node hanya dipakai untuk build UI, test UI, dan `scripts/demo.mjs`. Tidak dipakai saat runtime.

## Build & jalankan

Butuh Go ≥ 1.27 dan Node ≥ 20 (Node hanya untuk build UI).

```sh
make build                      # build web/ → web/dist, lalu go build → ./mhealth
INGEST_TOKEN=$(openssl rand -hex 24) NAME="Jane Doe" ./mhealth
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

Deploy ke server (tanpa clone repo di server, `.env` di server tidak tersentuh):

```sh
git archive HEAD | ssh <server> 'mkdir -p ~/mhealth && tar -x -C ~/mhealth'
ssh <server> 'cd ~/mhealth && docker compose up -d --build'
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

Apple Health tidak punya API server, jadi iPhone yang push. Buat Shortcut-nya di Mac:

```sh
python3 scripts/make-shortcut.py http://<ip-server>:8080   # → "MHealth Sync.shortcut"
```

1. AirDrop file itu ke iPhone, lalu buka. Saat import, isi URL server dan `INGEST_TOKEN`.
2. Jalankan sekali dari app Shortcuts. Izinkan akses Health (Steps + Sleep) dan Local Network.
3. Jadwalkan lewat **Automation** → Time of Day (mis. jam 9 pagi & 9 malam) → Run Immediately.

Shortcut mengambil steps per jam dan sleep 2 hari terakhir, lalu mengirimnya sebagai kolom (`steps_start`, `steps_end`, `steps_value`, `steps_source`, sama untuk `sleep_*`), tiap kolom berisi daftar yang dipisah baris baru. Format array `{"steps":[{start,end,value,source}],"sleep":[...]}` juga diterima.

Kirim ulang aman: sample di-dedupe per `(type, start, end, source)`.
