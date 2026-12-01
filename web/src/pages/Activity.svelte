<script>
  import StepsChart from '../lib/StepsChart.svelte';
  import ActivityTrends from '../lib/ActivityTrends.svelte';
  let { m, range } = $props();
</script>

<StepsChart {m} {range} />
<ActivityTrends {m} {range} />
