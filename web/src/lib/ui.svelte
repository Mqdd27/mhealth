<!-- Small shared snippets: card header, metric, trend chip, source chip, empty state. -->
<script module>
  import Icon from './Icon.svelte';
  import { signed } from './health.js';
  export { cardHead, metric, trend, sourceChip, empty };
</script>

{#snippet cardHead(title, sub, right)}
  <div class="card-head">
    <div><h3>{title}</h3>{#if sub}<p>{sub}</p>{/if}</div>
    {@render right?.()}
  </div>
{/snippet}

{#snippet metric(label, value, sub = '')}
  <div><span>{label}</span><strong>{value}</strong><small>{sub}</small></div>
{/snippet}

{#snippet trend(v, f, suffix = '')}
  <span class="chip {v >= 0 ? 'up' : 'down'}"><Icon name={v >= 0 ? 'up' : 'dn'} />{signed(v, f)}{suffix}</span>
{/snippet}

{#snippet sourceChip(src)}
  {#if src}<span class="chip"><Icon name="watch" size={14} />{src}</span>{/if}
{/snippet}

{#snippet empty(msg)}
  <p class="empty">{msg}</p>
{/snippet}
