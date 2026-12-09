<script>

  import { palettes, t } from '$lib/i18n';
  import { onMount } from 'svelte';
  import { settings, checkServer } from '$lib/stores/app';
  import { ApiClient, serverAddress } from '$lib/api/client';
  let address = $settings.serverUrl, message = '', models = [], testing = false;
  async function connect() {
    message = ''; models = []; testing = true;
    try {
      const url = serverAddress(address);
      $settings.serverUrl = url;
      const client = new ApiClient(url);
      await checkServer();
      models = await client.getModels();
      if (!models.some(m => m.name === $settings.separationModel)) $settings.separationModel = models[0]?.name || 'htdemucs';
      message = 'Demucs connected';
    } catch (err) { message = err.message; }
    finally { testing = false; }
  }
  let plugin = 'missing';
  function refreshPlugin() { plugin = window.DubStageDemucs?.pluginStatus() || 'missing'; }
  onMount(() => {
    refreshPlugin();
    window.addEventListener('focus', refreshPlugin);
    document.addEventListener('visibilitychange', refreshPlugin);
    return () => { window.removeEventListener('focus', refreshPlugin); document.removeEventListener('visibilitychange', refreshPlugin); };
  });
  function changeMode(mode) { $settings.separationMode = mode; message = ''; checkServer(); refreshPlugin(); }
</script>

<svelte:head><title>{$t('Settings')} · DubStage</title></svelte:head>
<h1>{$t('Settings')}</h1>
<fieldset>
  <legend>{$t('Language')}</legend>
  <div class="choices" style:--count={2} style:--index={$settings.language === 'ru' ? 0 : 1}>
    {#each [['ru', 'Русский'], ['en', 'English']] as [code, name]}
      <label><input type="radio" name="language" value={code} bind:group={$settings.language} /><span lang={code}>{name}</span></label>
    {/each}
  </div>
</fieldset>
<fieldset>
  <legend>{$t('App color')}</legend>
  <div class="choices" style:--count={Object.keys(palettes).length} style:--index={Object.keys(palettes).indexOf($settings.accent)}>
    {#each Object.entries(palettes) as [code, color]}
      <label><input type="radio" name="accent" value={code} bind:group={$settings.accent} /><span><i style:background={color.primary}></i>{$t(color.name)}</span></label>
    {/each}
  </div>
</fieldset>

<fieldset>
  <legend>{$t('Sections without a take')}</legend>
  <div class="choices" style:--count={2} style:--index={$settings.soundOutsideTakes ? 1 : 0}>
    {#each [[false, 'Muted'], [true, 'Original sound']] as [enabled, label]}
      <label><input type="radio" name="outside-sound" value={enabled} bind:group={$settings.soundOutsideTakes} /><span>{$t(label)}</span></label>
    {/each}
  </div>
</fieldset>

<fieldset class="demucs">
  <legend>Demucs</legend>
  <div class="choices" style:--count={2} style:--index={$settings.separationMode === 'local' ? 1 : 0}>
    {#each [['server', 'Server'], ['local', 'On device']] as [mode, label]}
      <label><input type="radio" name="demucs-mode" checked={$settings.separationMode === mode} on:change={() => changeMode(mode)} /><span>{$t(label)}</span></label>
    {/each}
  </div>
  {#if $settings.separationMode === 'local'}
    <p role="status">{$t(plugin === 'missing' ? 'Install DubStage-Demucs.apk to process clips on this phone.' : plugin === 'ready' ? 'Local model ready' : 'Download HTDemucs (158 MiB) in the plugin.')}</p>
    {#if plugin !== 'missing'}<button on:click={() => window.DubStageDemucs.openPlugin($settings.language)}>{$t('Open Demucs plugin')}</button>{/if}
  {:else}
    <label class="url">{$t('Server address')}<input type="url" bind:value={address} placeholder="http://192.168.1.10:8000" disabled={testing} /></label>
    <button disabled={testing} on:click={connect}>{testing ? $t('Checking server...') : $t('Save and connect')}</button>
    {#if models.length}<label>{$t('Model')} <select bind:value={$settings.separationModel}>{#each models as model}<option value={model.name}>{model.name}</option>{/each}</select></label>{/if}
    <p role="status">{$t(message)}</p>
  {/if}
</fieldset>

<style>
  .demucs { display: grid; gap: .7rem; max-width: 30rem; }
  .url input, select { padding: .65rem; font: inherit; }
  fieldset { border: 0; margin-top: 1.5rem; }
  legend { margin-bottom: .65rem; font-size: 1.15rem; font-weight: 600; }
  .choices {
    position: relative; isolation: isolate; display: grid;
    grid-template-columns: repeat(var(--count), minmax(0, 1fr));
    max-width: 30rem; padding: 4px; border-radius: 26px;
    background: var(--md-sys-color-surface-container);
  }
  .choices::before {
    content: ''; position: absolute; z-index: -1; left: 4px; top: 4px; bottom: 4px;
    width: calc((100% - 8px) / var(--count)); border-radius: 22px;
    background: var(--md-sys-color-primary-container);
    transform: translateX(calc(var(--index) * 100%));
    transition: transform 300ms cubic-bezier(.2,.85,.2,1), background-color 200ms;
  }
  label { display: grid; position: relative; cursor: pointer; }
  .choices input { position: absolute; opacity: 0; }
  span { display: flex; flex-wrap: wrap; justify-content: center; align-content: center; align-items: center; gap: .35rem; min-height: 48px; padding: .4rem; border-radius: 22px; overflow-wrap: anywhere; text-align: center; }
  i { width: .85rem; height: .85rem; border-radius: 50%; }
  input:checked + span { font-weight: 650; }
  @media (prefers-reduced-motion: reduce) { .choices::before { transition: none; } }
  input:focus-visible + span { outline: 2px solid var(--md-sys-color-primary); outline-offset: 2px; }
</style>
