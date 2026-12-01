<script>
  import BarChart from './BarChart.svelte';
  import { cardHead, metric } from './ui.svelte';
  import { stepsStats, num, md, wd, wmd, isToday } from './health.js';
  let { m, range } = $props();

  const st = $derived(stepsStats(m, range));
  const top = $derived(Math.max(m.stepGoal, ...st.vals.filter((v) => v != null)) * 1.12);
  const step = $derived(top > 30000 ? 10000 : 5000);
  const max = $derived(Math.ceil(top / step) * step);
  const labels = $derived(st.days.map((d, i) =>
    i === range - 1 && isToday(d) ? 'Today' : range <= 7 ? wd(d) : i % Math.ceil(range / 10) === 0 || i === range - 1 ? d.getDate() : ''));
  const today = $derived(m.steps(m.date) ?? 0);
</script>

<section class="card">
  {#snippet legend()}
    <div class="legend"><span><i class="sw steps"></i>Steps</span><span><i class="sw dash"></i>Goal</span></div>
  {/snippet}
  {@render cardHead(`Steps · last ${range} days`, `${md(st.days[0])} – ${md(m.date)}, ${m.date.getFullYear()} · Avg ${num(st.avg)} / day`, legend)}
  <BarChart values={st.vals} {labels} {max} ticks={Array.from({ length: max / step + 1 }, (_, i) => i * step)}
    goal={m.stepGoal} goalLabel="Goal {m.stepGoal / 1000}k" color="var(--steps)" soft="var(--steps-soft)"
    valueLabel={range <= 14 ? num : null} gap={range <= 7 ? 18 : range <= 14 ? 10 : 4} tickFmt={(t) => (t ? `${t / 1000}k` : '0')} />
  <div class="divider"></div>
  <div class="metrics">
    {@render metric(range === 7 ? 'Weekly average' : `${range}-day average`, num(st.avg), 'steps / day')}
    {@render metric(isToday(m.date) ? 'Today' : wmd(m.date), num(today), `${Math.round((today / m.stepGoal) * 100)}% of goal`)}
    {@render metric('Goal reached', `${st.hits} of ${range}`, 'days in range')}
  </div>
</section>
