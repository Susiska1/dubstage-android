<script>
  import { t } from '$lib/i18n';
  import { onMount } from 'svelte';
  import { db } from '$lib/db';
  import ClipRecorder from './ClipRecorder.svelte';
  import Mix from './Mix.svelte';

  export let packId;
  let pack, videoBlob, videoUrl, clips = [], takes = {};
  let loading = true, error = '', index = 0, busy = false;
  let mixing = false;

  onMount(() => {
    let active = true;
    async function load() {
      try {
        if (!packId) throw new Error('Select a pack to start recording.');
        const [item, video, lines, recordings] = await Promise.all([
          db.getPack(packId), db.getVideo(packId), db.getClipsByPack(packId), db.getRecordingsByPack(packId)
        ]);
        if (!active) return;
        if (!item) throw new Error('This pack was not found in this browser.');
        if (!video?.blob) throw new Error('The video for this pack is missing.');
        pack = item;
        videoBlob = video.blob;
        videoUrl = URL.createObjectURL(videoBlob);
        clips = lines;
        for (const take of recordings) {
          if (!takes[take.clipId] || takes[take.clipId].createdAt <= take.createdAt) takes[take.clipId] = take;
        }
        index = Math.max(0, clips.findIndex(clip => !takes[clip.id]));
      } catch (err) {
        error = err.message;
      } finally {
        loading = false;
      }
    }
    load();
    return () => {
      active = false;
      if (videoUrl) URL.revokeObjectURL(videoUrl);
    };
  });

  function saved(take) {
    takes = { ...takes, [take.clipId]: take };
  }
  $: completed = clips.filter(clip => takes[clip.id]).length;
</script>

{#if loading}
  <p>{$t('Loading recording session…')}</p>
{:else if error}
  <p role="alert">{$t(error)}</p>
{:else if !clips.length}
  <h1>{pack.title}</h1>
  <p>{$t('No clips yet.')} <a href={'/create/clips?packId=' + encodeURIComponent(packId)}>{$t('Add clips to this video')}</a></p>
{:else}
  <h1>{pack.title}</h1>
  <p aria-live="polite">{$t('Recorded clips')}: {completed} / {clips.length}{#if completed === clips.length} · {$t('Pack complete')}{/if}</p>
  <button class="session-button" disabled={busy || !completed} on:click={() => mixing = !mixing}>{mixing ? $t('Back to recording') : $t('Mix & export')}</button>
  {#if mixing}
    <Mix {clips} {takes} {videoBlob} {videoUrl} title={pack.title} />
  {:else}
  <nav aria-label={$t('Choose clip')}>
    <button class="session-button" disabled={busy || index === 0} on:click={() => index--}>{$t('Previous')}</button>
    <strong>{$t('Clip')} {index + 1} / {clips.length}</strong>
    <button class="session-button" disabled={busy || index === clips.length - 1} on:click={() => index++}>{$t('Next')}</button>
  </nav>
  {#key clips[index].id}
    <ClipRecorder clip={clips[index]} {videoUrl} take={takes[clips[index].id]} {saved} bind:busy />
  {/key}
  {/if}
{/if}

<style>
  nav { display: flex; flex-wrap: wrap; align-items: center; gap: .65rem; margin-block: 1rem; }
</style>
