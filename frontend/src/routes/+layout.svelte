<script>
  import { palette, t } from '$lib/i18n';
  import { backendAvailable, checkServer, checkingBackend, settings } from '$lib/stores/app';
  import { afterNavigate, goto } from '$app/navigation';
  let path = '';
  const native = typeof window !== 'undefined' && window.DubStageNavigation;
  $: if (typeof document !== 'undefined') {
    document.documentElement.lang = $settings.language;
    native?.appearance?.(JSON.stringify({language: $settings.language, ...$palette,
      tabs: [$t('Home'), $t('Packs'), $t('Settings')], packs: $t('Your packs'),
      create: $t('Create a pack'), edit: $t('Edit clips')}));
  }
  onMount(() => {
    window.dubStageNavigate = route => goto(route);
    return () => { delete window.dubStageNavigate; };
  });
  afterNavigate(({ to }) => {
    path = to?.url.pathname || '/';
    native?.route?.(path);
  });
  import { onMount } from 'svelte';
  onMount(() => { checkServer(); });
</script>

<div class="app" data-theme="dark"
  style:--md-sys-color-primary={$palette.primary} style:--md-sys-color-on-primary={$palette.onPrimary}
  style:--md-sys-color-primary-container={$palette.container} style:--md-sys-color-surface={$palette.surface}
  style:--md-sys-color-surface-container={$palette.card}>
  <header class="app-header">
    <div class="container">
      <div class="brand" role="img" aria-label="DubStage"><span></span></div>
      <div class="header-actions">
        {#if $settings.separationMode === 'local'}
          <span class="status">{$t('On device')}</span>
        {:else if $checkingBackend}
          <span class="status checking">{$t('Checking server...')}</span>
        {:else if $backendAvailable}
          <span class="status online">
            <span class="status-indicator"></span>
            {$t('Server online')}
          </span>
        {:else}
          <span class="status offline">
            <span class="status-indicator"></span>
            {$t('Server offline')}
          </span>
        {/if}
        {#if path === '/'}
          <button class="info-button" aria-label={$t('About the app')} title={$t('About the app')}
            on:click={() => goto('/info', {state: {fromHome: true}})}>i</button>
        {/if}
      </div>
    </div>
  </header>

  <main class="app-main">
    <div class="container">
      <slot />
    </div>
  </main>

  {#if !native}
  <footer class="app-footer">
    <div class="container">
      <nav aria-label={$t('App navigation')}>
        <a href="/" aria-current={path === '/' || path === '/info' ? 'page' : undefined}>{$t('Home')}</a>
        <a href="/record" aria-current={path === '/record' ? 'page' : undefined}>{$t('Packs')}</a>
        <a href="/settings" aria-current={path === '/settings' ? 'page' : undefined}>{$t('Settings')}</a>
      </nav>
    </div>
  </footer>
  {/if}
</div>

<style>
  :global(:root) {
    /* Material Design 3 Color Tokens - Light Theme */
    --md-sys-color-primary: #1976D2;
    --md-sys-color-on-primary: #FFFFFF;
    --md-sys-color-primary-container: #BBDEFB;
    --md-sys-color-on-primary-container: #004881;

    --md-sys-color-secondary: #4CAF50;
    --md-sys-color-on-secondary: #FFFFFF;
    --md-sys-color-secondary-container: #C8E6C9;
    --md-sys-color-on-secondary-container: #1B5E20;

    --md-sys-color-surface: #FEFBFF;
    --md-sys-color-on-surface: #1C1B1E;
    --md-sys-color-surface-variant: #E7E0EB;
    --md-sys-color-on-surface-variant: #49454E;

    --md-sys-color-surface-container: #F3EDF7;
    --md-sys-color-surface-container-low: #F7F2FA;
    --md-sys-color-surface-container-high: #ECE6F0;
    --md-sys-color-surface-container-highest: #E6E0E9;

    --md-sys-color-error: #BA1A1A;
    --md-sys-color-on-error: #FFFFFF;

    --md-sys-color-outline: #79747E;
    --md-sys-color-outline-variant: #CAC4D0;

    /* Typography */
    --md-sys-typescale-display-large-size: 57px;
    --md-sys-typescale-display-large-weight: 400;
    --md-sys-typescale-headline-large-size: 32px;
    --md-sys-typescale-headline-large-weight: 400;
    --md-sys-typescale-body-large-size: 16px;
    --md-sys-typescale-body-large-weight: 400;
    --md-sys-typescale-label-large-size: 14px;
    --md-sys-typescale-label-large-weight: 500;

    /* Elevation */
    --md-sys-elevation-1: 0 1px 3px rgba(0,0,0,0.12), 0 1px 2px rgba(0,0,0,0.24);
    --md-sys-elevation-2: 0 3px 6px rgba(0,0,0,0.16), 0 3px 6px rgba(0,0,0,0.23);
    --md-sys-elevation-3: 0 10px 20px rgba(0,0,0,0.19), 0 6px 6px rgba(0,0,0,0.23);

    /* Shape */
    --md-sys-shape-corner-extra-small: 4px;
    --md-sys-shape-corner-small: 8px;
    --md-sys-shape-corner-medium: 12px;
    --md-sys-shape-corner-large: 16px;
    --md-sys-shape-corner-extra-large: 28px;
  }

  :global([data-theme="dark"]) {
    --md-sys-color-primary: #90CAF9;
    --md-sys-color-on-primary: #003258;
    --md-sys-color-primary-container: #004881;
    --md-sys-color-on-primary-container: #D3E4FF;

    --md-sys-color-secondary: #81C784;
    --md-sys-color-on-secondary: #00390D;
    --md-sys-color-secondary-container: #1B5E20;
    --md-sys-color-on-secondary-container: #97F990;

    --md-sys-color-surface: #1C1B1E;
    --md-sys-color-on-surface: #E6E1E6;
    --md-sys-color-surface-variant: #49454E;
    --md-sys-color-on-surface-variant: #CAC4CF;

    --md-sys-color-surface-container: #211F22;
    --md-sys-color-surface-container-low: #1C1B1E;
    --md-sys-color-surface-container-high: #2B2930;
    --md-sys-color-surface-container-highest: #36343B;

    --md-sys-color-outline: #948F99;
    --md-sys-color-outline-variant: #49454E;
  }

  :global(*) {
    box-sizing: border-box;
    margin: 0;
    padding: 0;
  }

  :global(body) {
    font-family: 'Roboto', system-ui, -apple-system, sans-serif;
    font-size: var(--md-sys-typescale-body-large-size);
    font-weight: var(--md-sys-typescale-body-large-weight);
    line-height: 1.5;
    color: var(--md-sys-color-on-surface);
    background: var(--md-sys-color-surface);
  }

  .app {
    --md-sys-color-primary: #d3baff;
    --md-sys-color-on-primary: #38146b;
    --md-sys-color-primary-container: #553385;
    --md-sys-color-on-primary-container: #f0deff;
    --md-sys-color-secondary: #9ee4d2;
    --md-sys-color-on-secondary: #00392f;
    --md-sys-color-secondary-container: #185047;
    --md-sys-color-on-secondary-container: #b6f5e5;
    --md-sys-color-surface: #17121e;
    --md-sys-color-on-surface: #f2e9fa;
    --md-sys-color-surface-container: #302739;
    --md-sys-color-surface-container-low: var(--md-sys-color-surface-container);
    --md-sys-color-surface-container-high: var(--md-sys-color-primary-container);
    --md-sys-color-error: #ffb4ab;
    --md-sys-shape-corner-large: 24px;
    background: var(--md-sys-color-surface);
    color: var(--md-sys-color-on-surface);
    color-scheme: dark;
    accent-color: var(--md-sys-color-primary);
    -webkit-tap-highlight-color: transparent;
    -webkit-user-select: none;
    user-select: none;
    height: 100vh;
    height: 100dvh;
    overflow: hidden;
    display: flex;
    flex-direction: column;
  }

  .app-header {
    background: var(--md-sys-color-surface-container);
    border-bottom: 1px solid var(--md-sys-color-outline-variant);
    padding: 1rem 0;
    position: sticky;
    top: 0;
    z-index: 100;
  }

  .app-header .container {
    display: flex;
    justify-content: space-between;
    align-items: center;
  }

  .brand {
    position: relative;
    width: 52px;
    height: 44px;
    display: grid;
    place-items: center;
    isolation: isolate;
    flex: none;
  }
  .brand::before, .brand::after {
    content: '';
    position: absolute;
    inset: 3px 5px;
    z-index: -1;
    border-radius: 46% 44% 48% 17%;
  }
  .brand::before { transform: translate(4px, 2px) rotate(10deg); background: var(--md-sys-color-secondary); }
  .brand::after { transform: rotate(-9deg); background: var(--md-sys-color-primary); }
  .brand span, .brand span::before, .brand span::after {
    width: 4px;
    border-radius: 4px;
    background: var(--md-sys-color-on-primary);
  }
  .brand span { position: relative; height: 20px; transform: rotate(-9deg); }
  .brand span::before, .brand span::after { content: ''; position: absolute; }
  .brand span::before { left: -7px; top: 5px; height: 10px; }
  .brand span::after { left: 7px; top: 3px; height: 14px; }
  .info-button {
    width: 44px; height: 44px; border: 0; border-radius: 50%;
    background: var(--md-sys-color-primary-container); color: var(--md-sys-color-primary);
    font: bold 1.45rem Georgia, serif; cursor: pointer;
  }

  .header-actions {
    display: flex;
    gap: 1rem;
    align-items: center;
  }

  .status {
    display: flex;
    align-items: center;
    gap: 0.5rem;
    font-size: var(--md-sys-typescale-label-large-size);
    font-weight: var(--md-sys-typescale-label-large-weight);
    padding: 0.5rem 1rem;
    border-radius: var(--md-sys-shape-corner-medium);
  }

  .status.online {
    background: rgba(76, 175, 80, 0.1);
    color: #2E7D32;
  }

  .status.offline {
    background: var(--md-sys-color-secondary-container);
    color: var(--md-sys-color-on-secondary-container);
  }

  .status.checking {
    background: rgba(33, 150, 243, 0.1);
    color: #1976D2;
  }

  .status-indicator {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: currentColor;
  }

  .status.online .status-indicator {
    animation: pulse 2s infinite;
  }

  @keyframes pulse {
    0%, 100% { opacity: 1; }
    50% { opacity: 0.5; }
  }

  .app-main {
    flex: 1;
    min-height: 0;
    overflow: auto;
    overscroll-behavior: contain;
    padding: 1rem 0;
  }

  :global(.app a) { color: var(--md-sys-color-primary); }
  :global(.app input[type="text"]), :global(.app input[type="number"]), :global(.app textarea) {
    -webkit-user-select: text;
    user-select: text;
  }
  :global(.app button:not([class])) {
    min-height: 44px; padding: .6rem 1.2rem; border: 0; border-radius: 24px;
    font: inherit; font-weight: 650; color: var(--md-sys-color-on-primary);
    background: var(--md-sys-color-primary);
  }
  :global(.app button:active:not(:disabled)) { filter: brightness(.85); }
  :global(.app button:disabled) { opacity: .5; }
  :global(.app :focus-visible) { outline: 3px solid var(--md-sys-color-secondary); outline-offset: 2px; }

  .container {
    max-width: 1200px;
    margin: 0 auto;
    padding: 0 1rem;
  }

  .app-footer nav { display: flex; justify-content: space-evenly; }
  .app-footer nav a { padding: .4rem .8rem; }
  .app-footer [aria-current] { font-weight: bold; }
  .app-footer {
    background: var(--md-sys-color-surface-container-low);
    border-top: 1px solid var(--md-sys-color-outline-variant);
    padding: .5rem 0;
    text-align: center;
    color: var(--md-sys-color-on-surface-variant);
    font-size: 14px;
  }
</style>
