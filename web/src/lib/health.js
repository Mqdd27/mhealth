// Formatting + health math. Runs in the browser so everything uses the viewer's timezone.
export const MIN = 60e3, HOUR = 36e5;

// ---------- formatting ----------
const pad = (n) => String(n).padStart(2, '0');
export const dayKey = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
export const startOfDay = (d) => new Date(d.getFullYear(), d.getMonth(), d.getDate());
export const addDays = (d, n) => new Date(d.getFullYear(), d.getMonth(), d.getDate() + n);
export const num = (n) => Math.round(n).toLocaleString('en-US');
export const dur = (m) => { m = Math.round(m); return m < 60 ? `${m}m` : `${Math.floor(m / 60)}h ${pad(m % 60)}m`; };
export const time = (d) => d.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit' });
export const hourLabel = (d) => d.toLocaleTimeString('en-US', { hour: 'numeric' });
export const fmt = (d, o) => d.toLocaleDateString('en-US', o);
export const wd = (d) => fmt(d, { weekday: 'short' });
export const md = (d) => fmt(d, { month: 'short', day: 'numeric' });
export const wmd = (d) => fmt(d, { weekday: 'short', month: 'short', day: 'numeric' });
export const signed = (v, f) => `${v >= 0 ? '+' : '−'}${f(Math.abs(v))}`;
export const pct1 = (v) => `${v.toFixed(1)}%`;
export const isToday = (d) => dayKey(d) === dayKey(new Date());
const sum = (a) => a.reduce((s, x) => s + x, 0);
export const avg = (a) => (a.length ? sum(a) / a.length : 0);
export const sd = (a) => { const m = avg(a); return Math.sqrt(avg(a.map((x) => (x - m) ** 2))); };
const device = (src) => (/watch/i.test(src) ? 'Apple Watch' : /iphone/i.test(src) ? 'iPhone' : src || '');
const mode = (a) => { const c = {}; let best = ''; for (const x of a) if ((c[x] = (c[x] || 0) + 1) > (c[best] || 0)) best = x; return best; };
// Clock minutes measured from noon, so 11 PM and 1 AM average to midnight, not noon.
const clockMin = (d) => (d.getHours() * 60 + d.getMinutes() + 720) % 1440;
export const clockStr = (m) => time(new Date(2000, 0, 1, 12, Math.round(m)));

// ---------- sleep ----------
export const STAGES = ['deep', 'core', 'rem', 'awake'];
export const STAGE_LABEL = { deep: 'Deep', core: 'Core', rem: 'REM', awake: 'Awake' };
// Apple Health stage names: "Asleep Core", "Asleep Deep", "Asleep REM", "Awake", "In Bed", "Asleep Unspecified".
// ponytail: unspecified "Asleep" (older watches) is counted as core; split it out if that matters.
const stageOf = (v) => { v = v.toLowerCase(); return v.includes('deep') ? 'deep' : v.includes('rem') ? 'rem' : v.includes('awake') ? 'awake' : v.includes('bed') ? 'inbed' : 'core'; };
// A sample belongs to the night that ends on (start + 12h)'s date: 11 PM Mon and 3 AM Tue are both "Tue".
const nightKey = (d) => dayKey(new Date(d.getTime() + 12 * HOUR));
export const stagePct = (n, st) => Math.round((n.by[st] / n.inBed) * 100);

// iPhone and Apple Watch both log sleep for the same night; summing both double-counts.
// Keep one source: the one with stage detail (Watch), else the one with the most samples.
function pickSource(raw) {
  const by = Map.groupBy(raw, (s) => s.source);
  if (by.size < 2) return raw;
  const staged = [...by.values()].filter((l) => l.some((s) => /deep|rem|core/i.test(s.value)));
  return (staged.length ? staged : [...by.values()]).reduce((a, b) => (b.length > a.length ? b : a));
}

function buildNight(raw) {
  raw = pickSource(raw);
  const segs = raw.map((s) => ({ start: new Date(s.start), end: new Date(s.end), stage: stageOf(s.value), source: s.source })).sort((a, b) => a.start - b.start);
  const asleep = segs.filter((s) => s.stage !== 'awake' && s.stage !== 'inbed');
  if (!asleep.length) return null;
  const bedStart = new Date(Math.min(...segs.map((s) => s.start)));
  const bedEnd = new Date(Math.max(...segs.map((s) => s.end)));
  const inBed = (bedEnd - bedStart) / MIN;
  const by = { deep: 0, core: 0, rem: 0 };
  for (const s of asleep) by[s.stage] += (s.end - s.start) / MIN;
  const asleepMin = by.deep + by.core + by.rem;
  by.awake = Math.max(0, inBed - asleepMin); // everything in bed that wasn't sleep
  const sleepStart = asleep[0].start;
  const wake = new Date(Math.max(...asleep.map((s) => s.end)));
  const stages = segs.filter((s) => s.stage !== 'inbed');
  const rems = stages.filter((s) => s.stage === 'rem');
  return {
    segs: stages, bedStart, bedEnd, inBed, asleep: asleepMin, by, sleepStart, wake,
    longestRem: rems.reduce((a, s) => (!a || s.end - s.start > a.end - a.start ? s : a), null),
    efficiency: inBed ? asleepMin / inBed : 0,
    // ponytail: one REM block ≈ one cycle; a real cycle detector needs hypnogram smoothing.
    cycles: rems.length,
    awakenings: stages.filter((s) => s.stage === 'awake' && s.start > sleepStart && s.end < wake).length,
    source: device(mode(segs.map((s) => s.source))),
  };
}

/** Turns the /api/data payload into lookups keyed by local day. */
export function model(data, date) {
  const stepsByDay = {}, stepSrc = {}, nightsRaw = {};
  // iPhone and Watch count the same walking. Per hour, take the source with the most steps
  // instead of adding them up. ponytail: Health's own merge is per-sample priority; per-hour max is close enough.
  const hourly = {}; // "YYYY-MM-DD HH" -> { source: steps }
  for (const s of data.steps) {
    const d = new Date(s.start), h = `${dayKey(d)} ${d.getHours()}`;
    (hourly[h] ||= {})[s.source] = (hourly[h][s.source] || 0) + Number(s.value);
  }
  for (const [h, bySrc] of Object.entries(hourly)) {
    const [src, v] = Object.entries(bySrc).reduce((a, b) => (b[1] > a[1] ? b : a));
    const k = h.split(' ')[0];
    stepsByDay[k] = (stepsByDay[k] || 0) + v;
    (stepSrc[k] ||= []).push(src);
  }
  for (const s of data.sleep) (nightsRaw[nightKey(new Date(s.start))] ||= []).push(s);
  const nights = {};
  for (const k in nightsRaw) nights[k] = buildNight(nightsRaw[k]);
  return {
    ...data.config, stepsByDay, nights, date,
    days: (n, end = date) => Array.from({ length: n }, (_, i) => addDays(end, i - n + 1)),
    night: (d) => nights[dayKey(d)] ?? null,
    steps: (d) => stepsByDay[dayKey(d)] ?? null,
    stepSource: (d) => device(mode(stepSrc[dayKey(d)] || [])),
  };
}

export function stepsStats(m, n) {
  const days = m.days(n);
  const vals = days.map(m.steps);
  const have = vals.filter((v) => v != null);
  const prevHave = m.days(n, addDays(m.date, -n)).map(m.steps).filter((v) => v != null);
  const best = days.reduce((b, d) => ((m.steps(d) ?? -1) > (m.steps(b) ?? -1) ? d : b), days[0]);
  const a = avg(have), prevAvg = prevHave.length ? avg(prevHave) : null;
  return {
    days, vals, avg: a, prevAvg, total: sum(have), best, bestVal: m.steps(best),
    hits: have.filter((v) => v >= m.stepGoal).length,
    change: prevAvg ? ((a - prevAvg) / prevAvg) * 100 : null,
  };
}

export function sleepStats(m, n, end = m.date) {
  const nights = m.days(n, end).map(m.night).filter(Boolean);
  return { nights, avg: avg(nights.map((x) => x.asleep)), bed: nights.map((x) => clockMin(x.bedStart)), wake: nights.map((x) => clockMin(x.wake)) };
}

/** Descriptive (never diagnostic) observations. Returns [headline, detail] pairs. */
export function insights(m) {
  const out = [];
  const a = sleepStats(m, 7), b = sleepStats(m, 7, addDays(m.date, -7));
  if (a.nights.length >= 3 && b.nights.length >= 3) {
    const d = a.avg - b.avg;
    out.push([Math.abs(d) < 5 ? 'Your average sleep duration was about the same as last week.'
      : `Your average sleep duration ${d > 0 ? 'increased' : 'decreased'} by ${dur(Math.abs(d)).replace('m', ' minutes')} this week.`,
      `Last 7 nights ${dur(a.avg)} vs. ${dur(b.avg)}`]);
  }
  const five = sleepStats(m, 5);
  if (five.nights.length >= 4) {
    const mean = avg(five.bed), dev = Math.max(...five.bed.map((x) => Math.abs(x - mean)));
    out.push(dev <= 15
      ? [`Your bedtime has been consistent over the last ${five.nights.length} nights.`, `Within ±15 min of ${clockStr(mean)}`]
      : [`Your bedtime varied by up to ${Math.round(dev)} min over the last ${five.nights.length} nights.`, `Average bedtime ${clockStr(mean)}`]);
  }
  const month = sleepStats(m, 30).nights;
  const isWknd = (x) => [0, 6].includes(x.bedEnd.getDay());
  const we = month.filter(isWknd), wk = month.filter((x) => !isWknd(x));
  if (we.length >= 2 && wk.length >= 4) {
    const weAvg = avg(we.map((x) => x.asleep)), wkAvg = avg(wk.map((x) => x.asleep));
    out.push([Math.abs(weAvg - wkAvg) < 15 ? 'You sleep about the same on weekends and weekdays.' : `You tend to sleep longer on ${weAvg > wkAvg ? 'weekends' : 'weekdays'}.`,
      `Sat–Sun avg ${dur(weAvg)} vs. weekdays ${dur(wkAvg)} (last 30 nights)`]);
  }
  return out;
}
