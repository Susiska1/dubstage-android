<script>
  import { t } from '$lib/i18n';
  import { backendAvailable, settings } from '$lib/stores/app';
  import { goto } from '$app/navigation';
  import { page } from '$app/state';

  const features = [
    {
      icon: 'mic',
      title: 'Record Your Voice',
      description: 'Replace dialogue line by line with real-time waveform comparison'
    },
    {
      icon: 'video_library',
      title: 'Sync with Video',
      description: 'See the scene while you record, perfect timing every take'
    },
    {
      icon: 'graphic_eq',
      title: 'Vocal Separation',
      description: 'Optional AI-powered vocal removal for clean backing tracks'
    },
    {
      icon: 'download',
      title: 'Export & Share',
      description: 'Export your dubbed scenes as MP4 ready to share'
    }
  ];

  function back() {
    if (page.state.fromHome) history.back();
    else goto('/', {replaceState: true});
  }
</script>

<svelte:head><title>{$t('About the app')} · DubStage</title></svelte:head>
<article>
  <button on:click={back}>← {$t('Back')}</button>
  <h1>{$t('About the app')}</h1>
  <section class="features">
    <h2 class="section-title">{$t('Features')}</h2>
    <div class="features-grid">
      {#each features as feature}
        <div class="feature-card">
          <h3 class="feature-title">{$t(feature.title)}</h3>
          <p class="feature-description">{$t(feature.description)}</p>
        </div>
      {/each}
    </div>
  </section>

  <section class="how-it-works">
    <h2 class="section-title">{$t('How It Works')}</h2>
    <div class="steps">
      <div class="step">
        <div class="step-number">1</div>
        <h3>{$t('Create a Pack')}</h3>
        <p>{$t('Upload a video or paste a YouTube link, trim to your scene, detect clips')}</p>
      </div>
      <div class="step">
        <div class="step-number">2</div>
        <h3>{$t('Record Line by Line')}</h3>
        <p>{$t('See the video, hear the original, record your voice with visual timing feedback')}</p>
      </div>
      <div class="step">
        <div class="step-number">3</div>
        <h3>{$t('Export & Share')}</h3>
        <p>{$t('Play the full scene in your voice, export as MP4')}</p>
      </div>
    </div>
  </section>
{#if !$backendAvailable && $settings.separationMode !== 'local'}
      <div class="server-notice">
        <div>
          <strong>{$t('Vocal separation unavailable')}</strong>
          <p>
            {$t('Recording works without a server. For vocal separation, start the backend:')}
            <code>cd backend && ./start-server.sh</code>
          </p>
        </div>
      </div>
    {/if}
</article>

<style>
  article { max-width: 42rem; margin: auto; padding-bottom: 1rem; }
  h1, section { margin-top: 1rem; }
  .features-grid, .steps { display: grid; gap: .6rem; margin-top: .5rem; }
  .feature-card, .step, .server-notice { background: var(--md-sys-color-surface-container); padding: 1rem 1.25rem; border-radius: 20px; }
  .step { display: grid; grid-template-columns: 2rem 1fr; column-gap: .75rem; }
  .step-number { grid-row: span 2; border-radius: 50%; height: 2rem; display: grid; place-items: center; background: var(--md-sys-color-primary-container); }
  p { color: var(--md-sys-color-on-surface-variant); }
  .server-notice { margin-top: 1rem; }
  code { display: block; overflow-wrap: anywhere; }
</style>
