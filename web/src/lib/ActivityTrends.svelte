<script>
  import Icon from './Icon.svelte';
  import { cardHead, metric, trend } from './ui.svelte';
  import { stepsStats, num, wd, wmd, pct1 } from './health.js';
  let { m, range } = $props();
  const st = $derived(stepsStats(m, range));
</script>

<section class="card">
  {#snippet chip()}{#if st.change != null}{@render trend(st.change, pct1)}{/if}{/snippet}
  {@render cardHead('Activity trends', `Last ${range} days vs. previous ${range} days`, chip)}
  <div class="metrics">
    {@render metric('Avg daily steps', num(st.avg), st.prevAvg ? `prev. ${num(st.prevAvg)}` : 'no previous data')}
    {@render metric('Total steps', num(st.total), `last ${range} days`)}
    {@render metric('Best day', st.bestVal ? num(st.bestVal) : '—', st.bestVal ? wmd(st.best) : '')}
    {@render metric('Goal reached', `${st.hits} / ${range}`, 'days')}
  </div>
  <div class="dots">
    {#each st.days as d, i}
      {@const hit = st.vals[i] >= m.stepGoal}
      <div><i class:hit>{#if hit}<Icon name="check" size={18} />{/if}</i>{range <= 14 ? wd(d)[0] : ''}</div>
    {/each}
  </div>
</section>
