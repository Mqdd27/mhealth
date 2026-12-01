<script>
  import Icon from '../lib/Icon.svelte';
  import Timeline from '../lib/Timeline.svelte';
  import StepsChart from '../lib/StepsChart.svelte';
  import ActivityTrends from '../lib/ActivityTrends.svelte';
  import { cardHead, metric, trend, sourceChip, empty } from '../lib/ui.svelte';
  import { STAGES, STAGE_LABEL, stagePct, stepsStats, sleepStats, addDays, avg, sd, clockStr, num, dur, time, fmt, wd, wmd, isToday, pct1 } from '../lib/health.js';
  let { m, range } = $props();

  const n = $derived(m.night(m.date));
  const prevN = $derived(m.night(addDays(m.date, -1)));
  const steps = $derived(m.steps(m.date));
  const st = $derived(stepsStats(m, range));
  const now = $derived(isToday(m.date));
  const goalH = $derived(m.sleepGoalMin / 60);

  const hour = new Date().getHours();
  const greet = hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening';
  const sentence = $derived.by(() => {
    const slept = n && `slept ${dur(n.asleep)} ${now ? 'last night' : 'that night'}`;
    const walked = steps != null && `${now ? 'have walked' : 'walked'} ${num(steps)} steps${now ? ' today' : ''} — ${Math.round((steps / m.stepGoal) * 100)}% of your daily goal`;
    return slept || walked ? `You ${[slept, walked].filter(Boolean).join(' and ')}.` : 'No data synced for this day yet.';
  });

  // sleep trends
  const cur = $derived(sleepStats(m, range));
  const prev = $derived(sleepStats(m, range, addDays(m.date, -range)));
  const recent = $derived(m.days(range).map(m.night));
  const topSleep = $derived(Math.max(1, ...recent.map((x) => x?.asleep ?? 0)));
</script>

<div class="hello">
  <h2>{greet}, {m.name.split(' ')[0]}</h2>
  <p>Your health overview for {fmt(m.date, { month: 'long', day: 'numeric', year: 'numeric' })}. {sentence}</p>
</div>

<div class="grid4">
  <section class="card">
    <div class="stat-head"><span class="ico sleep"><Icon name="moon" /></span><b>Sleep duration</b><small>{n?.source ?? ''}</small></div>
    {#if n}
      <div class="big">{dur(n.asleep)}<span>/ {goalH}h goal</span></div>
      <div class="bar"><i style:width="{Math.min(100, (n.asleep / m.sleepGoalMin) * 100)}%" style:background="var(--sleep)"></i></div>
      {#if prevN}<div class="foot">{@render trend(n.asleep - prevN.asleep, dur)}vs. previous night ({dur(prevN.asleep)})</div>{/if}
    {:else}{@render empty('No sleep data')}{/if}
  </section>

  <section class="card">
    <div class="stat-head"><span class="ico sleep"><Icon name="moon" /></span><b>Sleep quality</b><small>{n?.source ?? ''}</small></div>
    {#if n}
      <div class="big">{Math.round(n.efficiency * 100)}%<span>sleep efficiency</span></div>
      <div class="bar">{#each STAGES as s}<i style:flex={n.by[s]} style:background="var(--{s})"></i>{/each}</div>
      <div class="legend legend-2col">
        {#each STAGES as s}<span><i class="sw {s}"></i>{STAGE_LABEL[s]}<b>{stagePct(n, s)}%</b></span>{/each}
      </div>
    {:else}{@render empty('No sleep data')}{/if}
  </section>

  <section class="card">
    <div class="stat-head"><span class="ico steps"><Icon name="steps" /></span><b>Daily steps</b><small>{m.stepSource(m.date)}</small></div>
    <div class="big">{num(steps ?? 0)}<span>/ {num(m.stepGoal)}</span></div>
    <div class="bar"><i style:width="{Math.min(100, ((steps ?? 0) / m.stepGoal) * 100)}%" style:background="var(--steps)"></i></div>
    <div class="foot">
      <span class="chip">{Math.round(((steps ?? 0) / m.stepGoal) * 100)}%</span>of goal ·
      {(steps ?? 0) >= m.stepGoal ? 'goal reached' : `${num(m.stepGoal - (steps ?? 0))} steps to go`}
    </div>
  </section>

  <section class="card">
    <div class="stat-head"><span class="ico steps"><Icon name="steps" /></span><b>Average steps</b><small>{m.stepSource(m.date)}</small></div>
    <div class="big">{num(st.avg)}<span>/ day</span></div>
    <div class="foot foot-gap">
      {#if st.change != null}{@render trend(st.change, pct1)}vs. previous {range} days ({num(st.prevAvg)}){:else}last {range} days{/if}
    </div>
  </section>
</div>

<div class="grid2">
  <section class="card">
    {#snippet src()}{#if n}{@render sourceChip(n.source)}{/if}{/snippet}
    {@render cardHead('Last night', n ? `${wmd(n.bedStart)}, ${time(n.bedStart)} → ${wmd(n.bedEnd)}, ${time(n.bedEnd)}` : '', src)}
    {#if n}
      <Timeline night={n} />
      <div class="divider"></div>
      <div class="metrics">
        {@render metric('Time asleep', dur(n.asleep), `Goal ${goalH}h`)}
        {@render metric('Time in bed', dur(n.inBed), `${time(n.bedStart)} – ${time(n.bedEnd)}`)}
        {@render metric('Sleep efficiency', `${Math.round(n.efficiency * 100)}%`, 'Asleep ÷ in bed')}
      </div>
      <div class="legend legend-top">
        {#each STAGES as s}<span><i class="sw {s}"></i>{STAGE_LABEL[s]}<b>{stagePct(n, s)}% · {dur(n.by[s])}</b></span>{/each}
      </div>
    {:else}{@render empty('No sleep recorded for this night.')}{/if}
  </section>
  <StepsChart {m} {range} />
</div>

<div class="grid2">
  <section class="card">
    {#snippet chip()}{#if cur.nights.length && prev.nights.length}{@render trend(cur.avg - prev.avg, dur, ' avg')}{/if}{/snippet}
    {@render cardHead('Sleep trends', `Last ${range} nights vs. previous ${range} nights`, chip)}
    {#if cur.nights.length}
      <div class="metrics">
        {@render metric('Avg duration', dur(cur.avg), prev.nights.length ? `prev. ${dur(prev.avg)}` : 'no previous data')}
        {@render metric('Avg bedtime', clockStr(avg(cur.bed)), `± ${Math.round(sd(cur.bed))} min`)}
        {@render metric('Avg wake-up', clockStr(avg(cur.wake)), `± ${Math.round(sd(cur.wake))} min`)}
        {@render metric('Consistency', `±${Math.round(sd(cur.bed))} min`, 'bedtime variation')}
      </div>
      <div class="minibars">
        {#each recent as x, i}
          <i class:now={i === range - 1} style:height="{x ? Math.max(8, (x.asleep / topSleep) * 100) : 4}%" title={x ? dur(x.asleep) : 'No data'}></i>
        {/each}
      </div>
      {#if range <= 14}<div class="minilabels">{#each m.days(range) as d}<span>{wd(d)[0]}</span>{/each}</div>{/if}
    {:else}{@render empty('No sleep data in this range.')}{/if}
  </section>
  <ActivityTrends {m} {range} />
</div>
