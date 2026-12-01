<script>
  import Icon from './lib/Icon.svelte';
  import Overview from './pages/Overview.svelte';
  import Sleep from './pages/Sleep.svelte';
  import Activity from './pages/Activity.svelte';
  import Settings from './pages/Settings.svelte';
  import { model, startOfDay, addDays, dayKey, fmt, md, time, isToday } from './lib/health.js';

  const PAGES = { overview: Overview, sleep: Sleep, activity: Activity, settings: Settings };
  const today = startOfDay(new Date());

  let date = $state(today);
  let range = $state(7);
  let data = $state(null);
  let error = $state('');
  let latency = $state(0);
  let syncing = $state(false);
  let hash = $state(location.hash);

  const page = $derived.by(() => { const p = hash.match(/^#\/(\w+)/)?.[1]; return p in PAGES ? p : 'overview'; });
  const Page = $derived(PAGES[page]);
  const title = $derived(page[0].toUpperCase() + page.slice(1));
  const m = $derived(data && model(data, date));
  const initials = $derived(data ? data.config.name.split(/\s+/).map((w) => w[0]).slice(0, 2).join('').toUpperCase() : '');
  const lastSync = $derived(data?.lastSync ? new Date(data.lastSync.at) : null);
  const syncText = $derived(lastSync ? `${isToday(lastSync) ? 'Today' : md(lastSync)}, ${time(lastSync)}` : 'Never');

  $effect(() => { document.title = `${title} · MHealth`; });

  async function load() {
    syncing = true;
    const t0 = performance.now();
    try {
      // 62 days covers 30-day ranges plus the previous period they're compared against.
      const res = await fetch(`/api/data?from=${addDays(date, -62).toISOString()}&to=${addDays(date, 1).toISOString()}`);
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      data = await res.json();
      latency = Math.round(performance.now() - t0);
      error = '';
    } catch (e) {
      error = e.message || String(e);
    }
    syncing = false;
  }

  function setDate(d) {
    date = d > today ? today : d;
    load();
  }

  load();
</script>

<svelte:window onhashchange={() => (hash = location.hash)} />

<aside class="sidebar">
  <a class="brand" href="#/overview">
    <span class="brand-mark"><Icon name="heart" /></span>
    <span><b>MHealth</b><small>Personal health dashboard</small></span>
  </a>
  <div class="menu-label">Menu</div>
  <nav class="nav">
    {#each [['overview', 'grid', 'Overview'], ['sleep', 'moon', 'Sleep'], ['activity', 'steps', 'Activity'], ['settings', 'sliders', 'Settings']] as [id, icon, label]}
      <a href="#/{id}" class:active={page === id} aria-current={page === id ? 'page' : undefined}><Icon name={icon} />{label}</a>
    {/each}
  </nav>
  <div class="status">
    <div>
      <i class="dot" class:ok={data && !error} class:err={error}></i>{error ? 'Server unreachable' : data ? 'Server connected' : 'Connecting…'}
      <small>{error || (data ? `${data.config.host} · ${latency} ms` : '')}</small>
    </div>
    <div>
      <i class="dot" class:ok={lastSync}></i>Data synced
      <small>{data?.lastSync ? `${syncText} · via ${data.lastSync.via}` : 'No data yet'}</small>
    </div>
  </div>
  <div class="user">
    <span class="avatar">{initials}</span>
    <span><b>{data?.config.name ?? ''}</b><small>Owner · self-hosted</small></span>
  </div>
</aside>

<div class="main">
  <header class="topbar">
    <h1>{title}</h1>
    <div class="controls">
      <div class="datenav">
        <button aria-label="Previous day" onclick={() => setDate(addDays(date, -1))}><Icon name="left" /></button>
        <label class="date-btn">
          <Icon name="calendar" />{fmt(date, { weekday: 'short', month: 'short', day: 'numeric', year: 'numeric' })}
          <input type="date" aria-label="Pick date" value={dayKey(date)} max={dayKey(today)}
            onclick={(e) => e.currentTarget.showPicker?.()}
            onchange={(e) => e.currentTarget.value && setDate(new Date(`${e.currentTarget.value}T00:00`))} />
        </label>
        <button aria-label="Next day" disabled={isToday(date)} onclick={() => setDate(addDays(date, 1))}><Icon name="right" /></button>
      </div>
      <label class="select">
        <select aria-label="Range" bind:value={range}>
          <option value={7}>Last 7 days</option>
          <option value={14}>Last 14 days</option>
          <option value={30}>Last 30 days</option>
        </select><Icon name="down" />
      </label>
      <div class="synced"><small>Last synced</small><b>{data ? syncText : '—'}</b></div>
      <button class="btn-primary" class:spin={syncing} onclick={load}><Icon name="refresh" />Sync Now</button>
      <span class="avatar top-avatar">{initials}</span>
    </div>
  </header>
  <main id="view">
    {#if m}<Page {m} {range} />{/if}
  </main>
</div>
