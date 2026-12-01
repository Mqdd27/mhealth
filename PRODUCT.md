# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Stack

User-chosen: Go backend (stdlib `net/http` + `modernc.org/sqlite`, pure Go, no CGO) and a Svelte 5 + Vite frontend. The built UI is embedded into the Go binary, so self-hosters run one file with no runtime to install.

## Users

The owner of an iPhone / Apple Watch who wants to see their own Apple Health data on a server they control. The author uses it personally, and it is meant to be released open source so other people can self-host their own instance. Each instance belongs to one person (the owner); multi-user is not a confirmed requirement.

## Product Purpose

MHealth is a personal health dashboard for Apple Health data that lives on your own server instead of a third-party cloud. It answers "how did I sleep, how much did I move, and how is that trending" at a glance. Success: the owner checks it daily, the data stays current without manual steps, and setup is simple enough for other self-hosters.

## Positioning

Self-hosted and dependency-free: health data goes from the owner's iPhone straight to a server they run, stored in a single SQLite file, with no account, vendor cloud, or build toolchain in between.

## Operating Context

- Apple Health has no server API, so the iPhone pushes data: an iOS Shortcut (on an Automation schedule) POSTs samples to `POST /api/ingest` with a bearer token. Re-sends are deduplicated.
- The dashboard is read in a desktop or phone browser. "Sync Now" only reloads from the server; it cannot trigger the phone.
- Configuration (name, goals, tokens) is via environment variables; there is no settings UI yet.

## Capabilities and Constraints

- Shipped: Overview and Sleep pages (from the Figma design), Activity (steps), read-only Settings.
- Metrics now: sleep stages (Deep / Core / REM / Awake, In Bed) and step counts.
- Confirmed future scope: heart rate / HRV, workouts, and body metrics (weight, body fat, etc.). Not yet designed or built.
- Insights are descriptive patterns only, never medical advice or diagnosis; the UI says so.
- Open decision: network exposure (LAN/VPN only vs. public internet) is undecided. Optional basic auth exists; the ingest endpoint always requires a token.
- Open decision: whether an instance ever serves more than one person.

## Brand Commitments

- Name: **MHealth**, subtitle "Personal health".
- The Figma file "Personal Health Dashboard" (Overview and Sleep frames) is the binding visual reference for existing screens, including the Inter typeface.

## Evidence on Hand

- Figma design: Overview and Sleep frames (user-supplied screenshots).
- Demo data generator: `scripts/demo.mjs` (synthetic; not real user data).
- No testimonials, users, benchmarks, or public deployment exist; do not fabricate them.

## Product Principles

1. The owner's data never leaves their infrastructure.
2. Zero-dependency, single-command setup beats features; every addition must keep self-hosting simple.
3. Glanceable first: today's numbers and the trend vs. the previous period, before detail.
4. Describe, don't diagnose.
5. New metrics follow the established card/chart patterns rather than inventing new ones per metric.
