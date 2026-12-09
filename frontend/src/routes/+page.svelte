<script>
  import { t } from '$lib/i18n';
  import { goto } from '$app/navigation';

  function startRecording() {
    goto('/record');
  }

  function createPack() {
    goto('/create');
  }
</script>

<svelte:head>
  <title>{$t('DubStage - Voice Dubbing Made Simple')}</title>
</svelte:head>

<div class="home">
  <section class="hero">
    <h1 class="hero-title">{$t('Dub scenes from video yourself')}</h1>
    <p class="hero-subtitle">
      {$t('Record your voice line by line, see your timing match the original in real-time')}
    </p>

    <div class="hero-actions">
      <button class="btn-primary" on:click={startRecording}>
        {$t('Start Recording')}
      </button>
      <button class="btn-secondary" on:click={createPack}>
        <span aria-hidden="true">＋</span>
        {$t('Create Pack')}
      </button>
    </div>

  </section>
</div>

<style>
  .home {
    max-width: 1200px;
    margin: 0 auto;
  }

  .hero {
    background: var(--md-sys-color-primary-container);
    border-radius: 44px 20px 44px 20px;
    margin-bottom: 1.5rem;
    text-align: center;
    padding: 4rem 1rem;
  }

  .hero-title {
    font-size: clamp(2rem, 5vw, 3.5rem);
    font-weight: 800;
    letter-spacing: -.045em;
    color: var(--md-sys-color-on-surface);
    margin-bottom: 1rem;
    line-height: 1.2;
  }

  .hero-subtitle {
    font-size: clamp(1rem, 2.5vw, 1.25rem);
    color: var(--md-sys-color-on-surface-variant);
    margin-bottom: 2rem;
    max-width: 600px;
    margin-left: auto;
    margin-right: auto;
  }

  .hero-actions {
    display: flex;
    gap: 1rem;
    justify-content: center;
    flex-wrap: wrap;
  }

  .btn-primary,
  .btn-secondary {
    display: inline-flex;
    align-items: center;
    gap: 0.5rem;
    padding: 1rem 2rem;
    border-radius: var(--md-sys-shape-corner-large);
    font-size: var(--md-sys-typescale-label-large-size);
    font-weight: var(--md-sys-typescale-label-large-weight);
    border: none;
    cursor: pointer;
    transition: all 0.2s;
    font-family: inherit;
  }

  .btn-primary {
    background: var(--md-sys-color-primary);
    color: var(--md-sys-color-on-primary);
    box-shadow: var(--md-sys-elevation-1);
  }

  .btn-primary:hover {
    box-shadow: var(--md-sys-elevation-2);
  }

  .btn-secondary {
    background: var(--md-sys-color-secondary-container);
    color: var(--md-sys-color-on-secondary-container);
  }

  .btn-secondary:hover {
    background: var(--md-sys-color-secondary);
    color: var(--md-sys-color-on-secondary);
  }

</style>
