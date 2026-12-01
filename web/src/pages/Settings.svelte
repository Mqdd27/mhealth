<script>
  import { cardHead } from '../lib/ui.svelte';
  import { num, dur } from '../lib/health.js';
  let { m } = $props();
  const example = `{
  "via": "Shortcuts",
  "steps": [{ "start": "2026-12-01T08:00:00+07:00", "end": "2026-12-01T09:00:00+07:00", "value": 1240, "source": "iPhone" }],
  "sleep": [{ "start": "2026-11-30T23:04:00+07:00", "end": "2026-11-30T23:31:00+07:00", "value": "Asleep Core", "source": "Apple Watch" }]
}`;
</script>

<section class="card">
  {@render cardHead('Settings', 'Configured with environment variables on the server; restart to apply.')}
  <dl class="kv">
    <dt>Name</dt><dd>{m.name} <code>NAME</code></dd>
    <dt>Daily step goal</dt><dd>{num(m.stepGoal)} <code>STEP_GOAL</code></dd>
    <dt>Sleep goal</dt><dd>{dur(m.sleepGoalMin)} <code>SLEEP_GOAL_MIN</code></dd>
    <dt>Ingest endpoint</dt><dd><code>POST {location.origin}/api/ingest</code></dd>
  </dl>
  <div class="divider"></div>
  <p class="hint">Send this from an iOS Shortcut (Get Contents of URL, method POST, header <code>Authorization: Bearer $INGEST_TOKEN</code>):</p>
  <pre><code>{example}</code></pre>
</section>
