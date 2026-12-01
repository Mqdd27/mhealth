<script>
  import Icon from '../lib/Icon.svelte';
  import Timeline from '../lib/Timeline.svelte';
  import BarChart from '../lib/BarChart.svelte';
  import { cardHead, metric, sourceChip, empty } from '../lib/ui.svelte';
  import { MIN, STAGES, STAGE_LABEL, stagePct, insights, addDays, avg, dur, time, signed, md, wd, wmd } from '../lib/health.js';
  let { m } = $props();

  let history = $state('monthly');
  const C = 2 * Math.PI * 64; // ring circumference (r = 64)
  const n = $derived(m.night(m.date));
  const prev = $derived(m.night(addDays(m.date, -1)));
  const goal = $derived(m.sleepGoalMin);

  // donut: cumulative offsets per stage
  const arcs = $derived.by(() => {
    if (!n) return [];
    let acc = 0;
    return STAGES.map((s) => { const len = (n.by[s] / n.inBed) * C; const a = { s, len, off: acc }; acc += len; return a; });
  });

  const hn = $derived(history === 'weekly' ? 7 : 30);
  const hdays = $derived(m.days(hn));
  const hnights = $derived(hdays.map(m.night));
  const have = $derived(hnights.filter(Boolean));
  const maxH = $derived(Math.max(10, Math.ceil(Math.max(0, ...have.map((x) => x.asleep)) / 60 / 2) * 2));
  const longest = $derived(have.reduce((a, x) => (!a || x.asleep > a.asleep ? x : a), null));
  const shortest = $derived(have.reduce((a, x) => (!a || x.asleep < a.asleep ? x : a), null));
  const hits = $derived(have.filter((x) => x.asleep >= goal).length);
  const hLabels = $derived(hdays.map((d, i) => (i === hn - 1 ? md(d) : hn === 7 ? wd(d) : i === 0 ? md(d) : i % 2 === 0 ? d.getDate() : '')));
  const notes = $derived(insights(m));
</script>

<section class="card">
  {#snippet src()}{#if n}{@render sourceChip(n.source)}{/if}{/snippet}
  {@render cardHead('Sleep summary', `Night of ${wmd(addDays(m.date, -1))} → ${wmd(m.date)}, ${m.date.getFullYear()}`, src)}
  {#if n}
    <div class="summary">
      <div class="ring">
        <svg viewBox="0 0 148 148">
          <circle cx="74" cy="74" r="64" fill="none" stroke="var(--sleep-soft)" stroke-width="11" />
          <circle cx="74" cy="74" r="64" fill="none" stroke="var(--sleep)" stroke-width="11" stroke-linecap="round"
            stroke-dasharray="{C * Math.min(1, n.asleep / goal)} {C}" />
        </svg>
        <div><strong>{Math.round((n.asleep / goal) * 100)}%</strong><span>of {goal / 60}h goal</span></div>
      </div>
      <div class="metrics">
        {@render metric('Total sleep', dur(n.asleep), prev ? `${signed(n.asleep - prev.asleep, dur)} vs. previous night` : '')}
        {@render metric('Time in bed', dur(n.inBed), `${time(n.bedStart)} – ${time(n.bedEnd)}`)}
        {@render metric('Sleep start', time(n.sleepStart), `${Math.round((n.sleepStart - n.bedStart) / MIN)} min to fall asleep`)}
        {@render metric('Wake-up', time(n.wake), `Out of bed ${time(n.bedEnd)}`)}
        {@render metric('Sleep efficiency', `${Math.round(n.efficiency * 100)}%`, 'Time asleep ÷ time in bed')}
      </div>
    </div>
  {:else}{@render empty('No sleep recorded for this night.')}{/if}
</section>

<div class="grid21">
  <section class="card">
    {#snippet legend()}
      <div class="legend">{#each STAGES as s}<span><i class="sw {s}"></i>{STAGE_LABEL[s]}</span>{/each}</div>
    {/snippet}
    {@render cardHead('Sleep stages', 'Horizontal timeline · hover a segment for details', legend)}
    {#if n}
      <Timeline night={n} large />
      <div class="divider"></div>
      <div class="metrics">
        {@render metric('Sleep cycles', n.cycles, 'Core → Deep/REM sequences')}
        {@render metric('Longest REM', n.longestRem ? `${Math.round((n.longestRem.end - n.longestRem.start) / MIN)} min` : '—',
          n.longestRem ? `${time(n.longestRem.start)} – ${time(n.longestRem.end)}` : '')}
        {@render metric('Awakenings', n.awakenings, `Total awake ${dur(n.by.awake)}`)}
      </div>
    {:else}{@render empty('No stage data.')}{/if}
  </section>

  <section class="card">
    {@render cardHead('Stage distribution', n ? `Share of time in bed (${dur(n.inBed)})` : '')}
    {#if n}
      <div class="ring donut">
        <svg viewBox="0 0 148 148">
          {#each arcs as a}
            <circle cx="74" cy="74" r="64" fill="none" stroke="var(--{a.s})" stroke-width="20"
              stroke-dasharray="{Math.max(0, a.len - 2)} {C}" stroke-dashoffset={-a.off} />
          {/each}
        </svg>
        <div><strong>{dur(n.asleep)}</strong><span>asleep</span></div>
      </div>
      {#each STAGES as s}
        <div class="dist-row"><span><i class="sw {s}"></i>{STAGE_LABEL[s]}</span><span>{dur(n.by[s])}</span><b>{stagePct(n, s)}%</b></div>
      {/each}
    {:else}{@render empty('No stage data.')}{/if}
  </section>
</div>

<section class="card">
  {#snippet controls()}
    <div class="head-controls">
      <div class="legend">
        <span><i class="sw sleep"></i>Asleep</span><span><i class="sw dash"></i>Goal {goal / 60}h</span><span><i class="sw none"></i>No data</span>
      </div>
      <div class="seg-toggle">
        <button class:on={hn === 7} onclick={() => (history = 'weekly')}>Weekly</button>
        <button class:on={hn === 30} onclick={() => (history = 'monthly')}>Monthly</button>
      </div>
    </div>
  {/snippet}
  {@render cardHead('Sleep history', `Nightly sleep duration · ${md(hdays[0])} – ${md(m.date)}, ${m.date.getFullYear()} · ${have.length} of ${hn} nights recorded`, controls)}
  <BarChart values={hnights.map((x) => (x ? x.asleep / 60 : null))} labels={hLabels} max={maxH}
    ticks={Array.from({ length: maxH / 2 + 1 }, (_, i) => i * 2)} goal={goal / 60} goalLabel="Goal {goal / 60}h"
    color="var(--sleep)" soft="var(--sleep-soft)" emptyBars gap={hn === 7 ? 24 : 8}
    valueLabel={hn === 7 ? (v) => dur(v * 60) : null} tickFmt={(t) => `${t}h`} />
  <div class="metrics metrics-top">
    {@render metric(`${hn}-night average`, have.length ? dur(avg(have.map((x) => x.asleep))) : '—', `${have.length} nights with data`)}
    {@render metric('Longest night', longest ? dur(longest.asleep) : '—', longest ? wmd(longest.bedEnd) : '')}
    {@render metric('Shortest night', shortest ? dur(shortest.asleep) : '—', shortest ? wmd(shortest.bedEnd) : '')}
    {@render metric(`Nights ≥ ${goal / 60}h goal`, `${hits} of ${have.length}`, have.length ? `${Math.round((hits / have.length) * 100)}% of recorded nights` : '')}
  </div>
</section>

<section class="card">
  {#snippet badge()}<span class="chip"><Icon name="info" size={14} />Informational only</span>{/snippet}
  {@render cardHead('Sleep insights', 'Automatically generated from your recent data', badge)}
  {#if notes.length}
    <div class="insights">
      {#each notes as [title, detail]}
        <div class="insight"><span class="ico sleep"><Icon name="bulb" /></span><div><p>{title}</p><small>{detail}</small></div></div>
      {/each}
    </div>
  {:else}{@render empty('Not enough nights yet — insights appear after about a week of data.')}{/if}
  <p class="note"><Icon name="info" />These observations describe patterns in your Apple Health data. They are not medical advice or a diagnosis.</p>
</section>
