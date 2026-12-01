import assert from 'node:assert/strict';
import { model, startOfDay } from './health.js';
const d = startOfDay(new Date(2026, 11, 1));
const at = (h, m = 0) => new Date(2026, 11, 1, h, m).toISOString();
const atPrev = (h, m = 0) => new Date(2026, 10, 30, h, m).toISOString();
const m = model({
  config: { name: 'T', stepGoal: 10000, sleepGoalMin: 480 },
  steps: [
    { start: at(8), end: at(8, 30), value: '500', source: "Jane's iPhone" },
    { start: at(8, 30), end: at(9), value: '400', source: "Jane's iPhone" },
    { start: at(8), end: at(9), value: '1000', source: "Jane's Apple Watch" }, // same walk, watch saw more
    { start: at(10), end: at(11), value: '300', source: "Jane's iPhone" },     // watch off
  ],
  sleep: [
    { start: atPrev(23), end: at(1), value: 'Core', source: "Jane's Apple Watch" },
    { start: at(1), end: at(2), value: 'Deep', source: "Jane's Apple Watch" },
    { start: at(2), end: at(3), value: 'REM', source: "Jane's Apple Watch" },
    { start: atPrev(22, 30), end: at(7), value: 'Asleep', source: "Jane's iPhone" }, // phone's coarse guess
  ],
}, d);
assert.equal(m.steps(d), 1300);                 // max per hour (1000) + 300, not 2200
const n = m.night(d);
assert.equal(n.asleep, 240);                    // watch only: 2h core + 1h deep + 1h REM
assert.equal(n.source, 'Apple Watch');
console.log('ok: dedupe across iPhone + Watch');
