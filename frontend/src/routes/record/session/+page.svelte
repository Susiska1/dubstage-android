<script>
  import './controls.css';
  import { t } from '$lib/i18n';
  import { page } from '$app/state';
  import Session from './Session.svelte';
  const packId = $derived(page.url.searchParams.get('packId'));
</script>

<svelte:head><title>{$t('Recording session · DubStage')}</title></svelte:head>

<a href="/record">← {$t('Your packs')}</a>
{#key packId}
  <Session {packId} />
{/key}
