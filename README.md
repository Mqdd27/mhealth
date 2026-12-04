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
git archive HEAD | ssh <server> 'tar -x -C /opt/mhealth'
ssh <server> 'cd /opt/mhealth && docker compose up -d --build'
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

## Android app (android/)

Native Android app (Kotlin, Jetpack Compose) that tracks steps and sleep with the phone alone (no Samsung Health, no Health Connect, no watch) and can upload them to this server's `POST /api/ingest`. It is a separate Gradle project and does not affect the Go build.

**Does:** counts steps with the phone's step sensor, guesses sleep from the screen, shows today and the last 7/30 days (Summary, Sleep, Steps, Profile), adds homescreen widgets (Steps 2×2, Sleep 2×2, Summary 4×2, Strip 4×1; One UI also lets you place them on the Flex Window), and shows today's steps as a Live Update in the Now Bar on the lock screen and AOD. With a server URL and token it uploads every 15 minutes (WorkManager, only when online) and on "Sync now".

**Does not:** measure sleep stages (a phone cannot), read any other data type, or send data anywhere except the server URL you enter. Server sync is optional.

Android only delivers step sensor events and screen on/off broadcasts to a running app, so tracking runs as a foreground service (its notification is the Live Update) and restarts after reboot. Data from before it was turned on is not available. On Samsung, allow MHealth to run without battery restrictions (the app has a button for it).

Sleep: the longest stretch between 18:00 and 12:00 with the screen off and no walking (a minute with 15+ steps), allowing breaks of up to 10 minutes, at least 3 hours. Breaks are shown and sent as `Awake`, the rest as `Asleep` (the dashboard counts it as core sleep). Score = time asleep against your goal, minus 5 per break (at most 20). A night is uploaded once its window closes at noon. Steps go up as hourly samples, source `Phone`. Distance and calories are estimates from height and weight in Profile. Re-sending overlapping data is safe: the server dedupes on `(type, start, end, source)`.

### Install

1. Download `mhealth-vX.Y.Z.apk` from [Releases](https://github.com/Mqdd27/mhealth/releases).
2. Allow "Install unknown apps" for your browser or file manager.
3. Open the APK, tap "Allow tracking", then allow background use. Optional: in Profile, enter the server URL and `INGEST_TOKEN`, tap "Test connection".

Without signing secrets, CI builds a debug-signed APK with a fresh key each run, so an update will not install over an older version: uninstall first. Add the `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` repo secrets to get release-signed APKs that update in place.

### Release

```sh
git tag android-v0.1.0 && git push origin android-v0.1.0
```

`.github/workflows/android.yml` runs the unit tests, builds the APK, and attaches `mhealth-v0.1.0.apk` to a GitHub Release. Version name comes from the tag, version code from the run number. A manual run (workflow_dispatch) only uploads a zipped run artifact, not a release. Tests: `cd android && ./gradlew test`.

### Privacy

Health data goes only to the server you configure. The token is stored encrypted with an Android Keystore key and is never committed or logged.
