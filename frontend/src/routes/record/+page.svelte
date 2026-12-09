<script>
  import { t } from '$lib/i18n';
  import { onMount } from 'svelte';
  import { chooseArchive, saveArchive, exportPackFile, importPackFile } from '$lib/utils/pack-file';
  import { db } from '$lib/db';

  import { settings } from '$lib/stores/app';
  const native = typeof window !== 'undefined' && window.DubStageNavigation;
  let packs = [];
  let error = '';
  let loading = true;

  let picker;
  let busy = false, message = '', mounted = false;
  onMount(() => {
    mounted = true;
    native?.packs?.('[]', $t('Loading packs…'));
    window.dubStagePackAction = act;
    reload();
    return () => { mounted = false; delete window.dubStagePackAction; };
  });
  async function reload() {
    try { packs = await db.getAllPacks(); }
    catch { error = 'Could not load packs from this browser.'; }
    finally { loading = false; display(); }
  }
  function display() {
    if (!mounted || !native) return;
    const cards = packs.map(pack => ({id: pack.id, title: pack.title,
      detail: `${$t('Clips')}: ${pack.lineCount} · ${formatDuration(pack.duration)} · ${formatDate(pack.createdAt)}`}));
    native.packs(JSON.stringify(cards), $t(error || message || (cards.length ? '' : 'No packs yet. Create one from a video to start recording.')));
  }
  async function act(action, id, file) {
    if (busy) return;
    busy = true; error = ''; message = '';
    try {
      if (action === 'import') {
        file ??= await chooseArchive();
        if (!file) return;
        await importPackFile(file);
        message = 'Pack imported';
      } else if (action === 'export') {
        const pack = packs.find(p => p.id === id);
        if (pack && await saveArchive(await exportPackFile(id), pack.title)) message = 'Pack exported';
      } else if (action === 'delete') {
        await db.deletePack(id);
        message = 'Pack deleted';
      }
    } catch (err) { error = err.message; }
    finally { busy = false; if (mounted) await reload(); }
  }

  function formatDuration(seconds) {
    const mins = Math.floor(seconds / 60);
    const secs = seconds % 60;
    return `${mins}:${secs.toString().padStart(2, '0')}`;
  }

  function formatDate(timestamp) {
    const date = new Date(timestamp);
    const now = new Date();
    const diff = now - date;
    const days = Math.floor(diff / 86400000);

    if (days === 0) return $t('Today');
    if (days === 1) return $t('Yesterday');
    if (days < 7) return new Intl.RelativeTimeFormat($settings.language).format(-days, 'day');
    return date.toLocaleDateString($settings.language);
  }
</script>

<svelte:head><title>{$t('Your packs')} · DubStage</title></svelte:head>

{#if !native}
<h1>{$t('Your packs')}</h1>
<a href="/create">{$t('Create a pack')}</a>
<button disabled={busy} on:click={() => picker.click()}>{$t('Import')}</button>
<input hidden type="file" accept=".dubpack" bind:this={picker} on:change={e => { const file = e.target.files[0]; e.target.value = ''; if (file) act('import', '', file); }} />
{#if message}<p role="status">{$t(message)}</p>{/if}
{#if error}<p role="alert">{$t(error)}</p>{/if}
{#if loading}
  <p>{$t('Loading packs…')}</p>
{:else if !packs.length}
  <p>{$t('No packs yet. Create one from a video to start recording.')}</p>
{:else}
  <div class="packs">
    {#each packs as pack (pack.id)}
      <article class="pack">
      <a href={'/record/session?packId=' + encodeURIComponent(pack.id)}>
        <strong>{pack.title}</strong>
        <span>{$t('Clips')}: {pack.lineCount} · {formatDuration(pack.duration)} · {formatDate(pack.createdAt)}</span>
      </a>
      <a href={'/create/clips?edit=1&packId=' + encodeURIComponent(pack.id)}>{$t('Edit clips')}</a>
      <button disabled={busy} on:click={() => act('export', pack.id)}>{$t('Export')}</button>
      <button disabled={busy} on:click={() => { if (confirm(`${$t('Delete pack?')} ${pack.title}`)) act('delete', pack.id); }}>{$t('Delete')}</button>
      </article>
    {/each}
  </div>
{/if}

{/if}

<style>
  .packs { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(16rem, 100%), 1fr)); gap: 1rem; margin-top: 1rem; }
  .pack span { display: block; }
  .pack { display: grid; gap: .5rem; padding: 1rem; border-radius: 12px; color: inherit; background: var(--md-sys-color-surface-container); }
</style>
