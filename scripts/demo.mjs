// Seeds ~45 days of fake data through the real ingest endpoint, then checks it reads back.
// Usage: INGEST_TOKEN=... node scripts/demo.mjs [http://localhost:8080]
import assert from 'node:assert/strict';

const base = process.argv[2] ?? 'http://localhost:8080';
const rnd = (a, b) => a + Math.random() * (b - a);
const M = 60e3;
const steps = [], sleep = [];
const today = new Date(); today.setHours(0, 0, 0, 0);

for (let d = 45; d >= 0; d--) {
  const day = new Date(today.getTime() - d * 864e5);
  // steps: hourly samples 7:00–21:00, weekend-ish variation
  const total = rnd(5500, 13000) * (d === 0 ? Math.min(1, new Date().getHours() / 21) : 1);
  for (let h = 7; h < 21; h++) {
    const start = new Date(day); start.setHours(h);
    steps.push({ start: start.toISOString(), end: new Date(+start + 3600e3).toISOString(), value: Math.round(total / 14 * rnd(.5, 1.5)), source: "Ahmad's iPhone" });
  }
  if (d === 13) continue; // one missing night
  // sleep: night ending on `day`
  let t = new Date(day); t.setHours(-1, Math.round(rnd(-40, 40)));
  const seg = (stage, min) => { const end = new Date(+t + min * M); sleep.push({ start: t.toISOString(), end: end.toISOString(), value: stage, source: "Ahmad's Apple Watch" }); t = end; };
  seg('Awake', rnd(2, 6));
  seg('Asleep Core', rnd(5, 12));
  const cycles = Math.round(rnd(4, 5.4));
  for (let c = 0; c < cycles; c++) {
    seg('Asleep Core', rnd(15, 35));
    if (c < 3) seg('Asleep Deep', rnd(8, 32) * (1 - c * .25));
    seg('Asleep Core', rnd(15, 35));
    seg('Asleep REM', rnd(12, 26) + c * 6);
    if (Math.random() < .5) seg('Awake', rnd(2, 7));
  }
  seg('Asleep Core', rnd(10, 30));
  seg('Awake', rnd(3, 8));
}

const res = await fetch(`${base}/api/ingest`, {
  method: 'POST',
  headers: { authorization: `Bearer ${process.env.INGEST_TOKEN}`, 'content-type': 'application/json' },
  body: JSON.stringify({ via: 'Shortcuts', steps, sleep }),
});
const body = await res.json();
assert.equal(res.status, 200, JSON.stringify(body));
assert.equal(body.count, steps.length + sleep.length);

const bad = await fetch(`${base}/api/ingest`, { method: 'POST', headers: { authorization: 'Bearer nope' }, body: '{}' });
assert.equal(bad.status, 401);

const from = new Date(+today - 50 * 864e5).toISOString(), to = new Date(+today + 864e5).toISOString();
const data = await (await fetch(`${base}/api/data?from=${from}&to=${to}`)).json();
assert.ok(data.steps.length >= steps.length && data.sleep.length >= sleep.length);
console.log(`ok: ingested ${body.count} samples (${steps.length} steps, ${sleep.length} sleep)`);
