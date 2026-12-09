<script>
  import { t } from '$lib/i18n';
  import NativeVideo from '$lib/components/NativeVideo.svelte';
  import { onDestroy } from 'svelte';
  import { renderMix } from '$lib/utils/render-mix.js';
  import { settings } from '$lib/stores/app';
  import { saveDocument } from '$lib/utils/pack-file';

  export let clips, takes, videoBlob, videoUrl, title;
  let voice = 100, music = 20, controller, result, mixed, saving = false, saved = false, error = '';

  function clearResult() {
    if (result) URL.revokeObjectURL(result);
    result = null;
    mixed = null;
    saved = false;
  }

  async function render() {
    clearResult();
    error = '';
    controller = new AbortController();
    try {
      const blob = await renderMix(videoBlob, videoUrl, clips, takes, voice / 100, music / 100, $settings.soundOutsideTakes, controller.signal);
      if (controller.signal.aborted) return;
      result = URL.createObjectURL(blob);
      mixed = blob;
    } catch (err) {
      if (!controller.signal.aborted) error = err.message;
    } finally {
      controller = null;
    }
  }

  async function save() {
    saving = true;
    try {
      if (!mixed) await render();
      if (mixed) saved = await saveDocument(mixed, title, 'mp4');
    } catch (err) { error = err.message; }
    finally { saving = false; }
  }

  onDestroy(() => { controller?.abort(); clearResult(); });
</script>

<h2>{$t('Mix & export')}</h2>
<fieldset disabled={!!controller || saving}>
  <legend>{$t('Mix levels')}</legend>
  <label>{$t('Recorded voice:')} {voice}% <input type="range" bind:value={voice} on:input={clearResult} /></label>
  <label>{$t('Demucs backing track')} {music}% <input type="range" bind:value={music} on:input={clearResult} /></label>
  <label><input type="checkbox" bind:checked={$settings.soundOutsideTakes} on:change={clearResult} /> {$t('Original sound outside dubbed clips')}</label>
</fieldset>
{#if controller}
  <p role="status">{$t('Rendering video…')}</p>
  <button class="session-button" on:click={() => controller.abort()}>{$t('Cancel')}</button>
{:else}
  {#if !result}<button class="session-button" disabled={saving} on:click={render}>{$t('Render preview')}</button>{/if}
  <button class="session-button primary" disabled={saving} on:click={save}>{$t('Export MP4')}</button>
{/if}
{#if saved}<p role="status">{$t('MP4 saved')}</p>{/if}
{#if error}<p role="alert">{$t(error)}</p>{/if}
{#if result}
  <NativeVideo src={result} controls />
{/if}

<style>
  label { display: block; margin: .75rem 0; }
  button { margin-top: .75rem; }
</style>
