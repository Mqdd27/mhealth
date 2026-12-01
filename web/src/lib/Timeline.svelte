<script>
  import { HOUR, MIN, STAGE_LABEL, time, hourLabel } from './health.js';
  let { night: n, large = false } = $props();

  const pos = (d) => ((d - n.bedStart) / (n.bedEnd - n.bedStart)) * 100;
  const ticks = $derived.by(() => {
    const out = [];
    const first = new Date(n.bedStart); first.setMinutes(0, 0, 0);
    for (let h = first.getTime() + HOUR; h < n.bedEnd; h += HOUR) if (pos(h) < 97) out.push(new Date(h));
    return out;
  });
  // Edge labels show exact in/out of bed; hour labels in between skip any that would collide with them.
  const labels = $derived((large ? ticks : ticks.filter((_, i) => i % 2 === 1)).filter((h) => pos(h) > 19 && pos(h) < 86));
</script>

<div class="tl" class:lg={large}>
  {#if large}
    <div class="tl-grid">{#each ticks as h}<i style:left="{pos(h)}%"></i>{/each}</div>
  {/if}
  {#each ['awake', 'rem', 'core', 'deep'] as st}
    <div class="tl-label">{STAGE_LABEL[st]}</div>
    <div class="tl-row">
      {#each n.segs.filter((s) => s.stage === st) as s}
        <i class="seg {st}" style:left="{pos(s.start)}%" style:width="{pos(s.end) - pos(s.start)}%"
          data-tip="{time(s.start)} – {time(s.end)}&#10;{STAGE_LABEL[st]} · {Math.round((s.end - s.start) / MIN)} min"></i>
      {/each}
    </div>
  {/each}
  <div class="tl-axis">
    <span style:left="0">{time(n.bedStart)}</span>
    {#each labels as h}<span style:left="{pos(h)}%">{hourLabel(h)}</span>{/each}
    <span style:left="100%">{time(n.bedEnd)}</span>
  </div>
</div>
