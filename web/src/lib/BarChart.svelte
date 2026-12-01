<script>
  // Vertical bars; the last bar is "now" (strong hue), the rest use the soft hue. null = no data.
  let { values, labels, max, ticks, goal, goalLabel, color, soft, valueLabel = null, emptyBars = false, gap = 18, tickFmt } = $props();
  const pct = (v) => (v / max) * 100;
</script>

<div class="chart">
  <div class="y">{#each ticks as t}<span style:bottom="{pct(t)}%">{tickFmt(t)}</span>{/each}</div>
  <div class="plot" style:--gap="{gap}px">
    {#each ticks.slice(1) as t}<div class="gl" style:bottom="{pct(t)}%"></div>{/each}
    {#if goal}<div class="goal" style:bottom="{pct(goal)}%"><span>{goalLabel}</span></div>{/if}
    {#each values as v, i}
      <div class="col">
        {#if v == null}
          {#if emptyBars}<i class="empty-bar" title="No data"></i>{/if}
        {:else}
          {#if valueLabel}<em>{valueLabel(v)}</em>{/if}
          <i style:height="{pct(v)}%" style:background={i === values.length - 1 ? color : soft} title={valueLabel?.(v)}></i>
        {/if}
      </div>
    {/each}
  </div>
  <div class="x" style:--gap="{gap}px">
    {#each labels as l, i}<span class:now={i === labels.length - 1}>{l}</span>{/each}
  </div>
</div>
