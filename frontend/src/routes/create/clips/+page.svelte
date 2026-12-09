<script>
  import { t } from '$lib/i18n';
  import PlaybackSlider from '$lib/components/PlaybackSlider.svelte';
  import NativeVideo from '$lib/components/NativeVideo.svelte';
  import { onMount, onDestroy } from 'svelte';
  import { goto } from '$app/navigation';
  import { page } from '$app/state';

  let packId = '';
  let editingPack = false;
  let pack = null;
  let videoUrl = null;
  let videoElement;
  let clips = [];
  let currentTime = 0;
  let duration = 0;
  let isPlaying = false;
  let loading = true;
  let saving = false;
  let error = null;

  // Current clip being edited
  let editingClip = null;
  let editingIndex = -1;

  // New clip form
  let newClipStart = 0;
  let newClipEnd = 0;
  let showNewClipForm = false;

  onMount(async () => {
    editingPack = page.url.searchParams.get('edit') === '1';
    packId = page.url.searchParams.get('packId');
    if (!packId) {
      error = 'No pack ID provided';
      loading = false;
      return;
    }

    await loadPackAndVideo();
    loading = false;
  });

  onDestroy(() => { if (videoUrl) URL.revokeObjectURL(videoUrl); });

  async function loadPackAndVideo() {
    try {
      const { db } = await import('$lib/db');

      pack = await db.getPack(packId);
      if (!pack) {
        error = 'Pack not found';
        return;
      }

      const videoData = await db.getVideo(packId);
      if (!videoData?.blob) {
        error = 'Video not found';
        return;
      }

      videoUrl = URL.createObjectURL(videoData.blob);

      // Load existing clips if any
      clips = await db.getClipsByPack(packId);
    } catch (err) {
      console.error('Failed to load pack:', err);
      error = 'Failed to load pack data';
    }
  }

  function handleVideoLoaded() {
    if (videoElement) {
      duration = videoElement.duration;
    }
  }

  let clipEnd = null;
  function handleTimeUpdate() {
    if (videoElement) {
      currentTime = videoElement.currentTime;
      if (clipEnd !== null && currentTime >= clipEnd) {
        clipEnd = null;
        videoElement.pause();
      }
    }
  }

  function togglePlay() {
    if (!videoElement?.duration) return;

    if (isPlaying) {
      videoElement.pause();
    } else {
      videoElement.play().catch(err => error = err.message);
    }

  }

  function seekTo(time) {
    if (videoElement) {
      videoElement.currentTime = time;
      currentTime = time;
    }
  }

  function formatTime(seconds) {
    if (!seconds || isNaN(seconds)) return '0:00';
    const mins = Math.floor(seconds / 60);
    const secs = Math.floor(seconds % 60);
    return `${mins}:${secs.toString().padStart(2, '0')}`;
  }

  function setCurrentTimeAsStart() {
    newClipStart = currentTime;
    if (newClipEnd <= newClipStart) {
      newClipEnd = Math.min(currentTime + 5, duration);
    }
  }

  function setCurrentTimeAsEnd() {
    newClipEnd = currentTime;
    if (newClipStart >= newClipEnd) {
      newClipStart = Math.max(0, currentTime - 5);
    }
  }

  function addNewClip() {
    if (!Number.isFinite(newClipStart) || !Number.isFinite(newClipEnd) ||
        newClipStart < 0 || newClipStart >= newClipEnd || newClipEnd > duration) {
      error = 'Choose a start and a later end within the video.';
      return;
    }

    const newClip = {
      id: null, // Will be assigned by DB
      startTime: newClipStart,
      endTime: newClipEnd,
      originalText: '',
      translatedText: '',
      speakerName: '',
      order: clips.length
    };

    clips = [...clips, newClip];
    showNewClipForm = false;
    newClipStart = newClipEnd;
    newClipEnd = Math.min(newClipEnd + 5, duration);
  }

  function editClip(clip, index) {
    editingClip = { ...clip };
    editingIndex = index;
  }

  function saveClipEdit() {
    if (editingIndex >= 0 && editingClip) {
      clips[editingIndex] = editingClip;
      clips = clips; // Trigger reactivity
      editingClip = null;
      editingIndex = -1;
    }
  }

  function cancelClipEdit() {
    editingClip = null;
    editingIndex = -1;
  }

  function deleteClip(index) {
    if (editingIndex === index) cancelClipEdit();
    else if (editingIndex > index) editingIndex--;
    clips = clips.filter((_, i) => i !== index);
    // Reorder remaining clips
    clips = clips.map((c, i) => ({ ...c, order: i }));
  }

  function playClip(clip) {
    clipEnd = clip.endTime;
    seekTo(clip.startTime);
    if (!isPlaying) {
      togglePlay();
    }
  }

  async function saveClips() {
    if (!editingPack && clips.length === 0) {
      error = 'Please add at least one clip';
      return;
    }

    saving = true;
    error = null;

    try {
      const { processVideoForDubbing } = await import('$lib/utils/pack-manager');

      await processVideoForDubbing(packId, clips, pack.updatedAt);

      // Navigate to recording session
      await goto(editingPack ? '/record' : `/record/session?packId=${encodeURIComponent(packId)}`);
    } catch (err) {
      console.error('Failed to save clips:', err);
      error = err.message || 'Failed to save clips.';
      saving = false;
    }
  }

  function cancel() {
    goto('/record');
  }


</script>

<svelte:head><title>{editingPack ? $t('Edit clips') : $t('Create Clips')} · DubStage</title></svelte:head>

<div class="container">
  <header>
    <button class="back-button" on:click={cancel} disabled={saving}>
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
        <path d="M19 12H5m0 0l7 7m-7-7l7-7"/>
      </svg>
      {$t('Back')}
    </button>
    <div class="header-content">
      <h1>{editingPack ? $t('Edit clips') : $t('Create Clips')}</h1>
      {#if pack}
        <p class="subtitle">{pack.title}</p>
      {/if}
    </div>
  </header>

  {#if loading}
    <div class="loading-state">
      <div class="spinner"></div>
      <p>{$t('Loading video...')}</p>
    </div>
  {:else if error && !pack}
    <div class="error-state">
      <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
        <circle cx="12" cy="12" r="10"/>
        <path d="M12 8v4m0 4h.01"/>
      </svg>
      <p>{$t(error)}</p>
      <button class="primary-button" on:click={cancel}>{$t('Go Back')}</button>
    </div>
  {:else}
    {#if error}
      <div class="error-banner">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
          <circle cx="12" cy="12" r="10"/>
          <path d="M12 8v4m0 4h.01"/>
        </svg>
        {$t(error)}
        <button aria-label={$t('Dismiss message')} class="dismiss-button" on:click={() => error = null}>
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M18 6L6 18M6 6l12 12"/>
          </svg>
        </button>
      </div>
    {/if}

    <div class="content">
      <div class="video-section">
        <div class="video-wrapper">
          <NativeVideo src={videoUrl} bind:handle={videoElement}
            on:loadedmetadata={handleVideoLoaded} on:timeupdate={handleTimeUpdate}
            on:play={() => isPlaying = true} on:pause={() => isPlaying = false}
            on:suspend={() => isPlaying = false} on:ended={() => isPlaying = false} />
        </div>

        <div class="controls">
          <button aria-label={isPlaying ? $t('Pause') : $t('Play')} class="play-button" disabled={!duration} on:click={togglePlay}>
            {#if isPlaying}
              <svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor">
                <rect x="6" y="4" width="4" height="16" rx="1"/>
                <rect x="14" y="4" width="4" height="16" rx="1"/>
              </svg>
            {:else}
              <svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor">
                <path d="M8 5v14l11-7z"/>
              </svg>
            {/if}
          </button>

          <div class="time-display">
            {formatTime(currentTime)} / {formatTime(duration)}
          </div>

          <PlaybackSlider position={currentTime} {duration} playing={isPlaying} {clips}
            label={$t('Video position')} seek={seekTo} />
        </div>

        <div class="marker-controls">
          <button class="secondary-button" on:click={setCurrentTimeAsStart}>
            {$t('Set as Start')} ({formatTime(currentTime)})
          </button>
          <button class="secondary-button" on:click={setCurrentTimeAsEnd}>
            {$t('Set as End')} ({formatTime(currentTime)})
          </button>
        </div>

        {#if !showNewClipForm}
          <button class="add-clip-button" on:click={() => showNewClipForm = true}>
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <path d="M12 5v14m-7-7h14"/>
            </svg>
            {$t('Add Clip')}
          </button>
        {:else}
          <div class="new-clip-form">
            <h3>{$t('New Clip')}</h3>
            <div class="time-inputs">
              <label>
                {$t('Start Time')}
                <input type="number" bind:value={newClipStart} min="0" max={duration} step="0.1" />
              </label>
              <label>
                {$t('End Time')}
                <input type="number" bind:value={newClipEnd} min="0" max={duration} step="0.1" />
              </label>
            </div>
            <div class="form-actions">
              <button class="secondary-button" on:click={() => showNewClipForm = false}>{$t('Cancel')}</button>
              <button class="primary-button" on:click={addNewClip}>{$t('Add')}</button>
            </div>
          </div>
        {/if}
      </div>

      <div class="clips-section">
        <div class="clips-header">
          <h2>{$t('Clips')} ({clips.length})</h2>
          <p class="hint">{$t('Segment your video into dialogue lines')}</p>
        </div>

        {#if clips.length === 0}
          <div class="empty-clips">
            <svg width="64" height="64" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
              <rect x="3" y="3" width="18" height="18" rx="2"/>
              <path d="M9 3v18m6-18v18M3 9h18M3 15h18"/>
            </svg>
            <p>{$t('No clips yet')}</p>
            <span>{$t('Add clips to segment your video')}</span>
          </div>
        {:else}
          <div class="clips-list">
            {#each clips as clip, index}
              <div class="clip-card">
                <div class="clip-header">
                  <span class="clip-number">#{index + 1}</span>
                  <span class="clip-time">{formatTime(clip.startTime)} - {formatTime(clip.endTime)}</span>
                  <div class="clip-actions">
                    <button class="icon-button" on:click={() => playClip(clip)} title={$t('Play clip')}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor">
                        <path d="M8 5v14l11-7z"/>
                      </svg>
                    </button>
                    <button class="icon-button" on:click={() => editClip(clip, index)} title={$t('Edit')}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                        <path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"/>
                        <path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"/>
                      </svg>
                    </button>
                    <button class="icon-button danger" on:click={() => deleteClip(index)} title={$t('Delete')}>
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                        <path d="M3 6h18m-2 0v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/>
                      </svg>
                    </button>
                  </div>
                </div>

                {#if editingIndex === index}
                  <div class="clip-edit-form">
                    <label>
                      {$t('Original Text')}
                      <textarea bind:value={editingClip.originalText} placeholder={$t('Enter original dialogue')} rows="2"></textarea>
                    </label>
                    <label>
                      {$t('Translated Text')}
                      <textarea bind:value={editingClip.translatedText} placeholder={$t('Enter translated dialogue')} rows="2"></textarea>
                    </label>
                    <label>
                      {$t('Speaker Name')}
                      <input type="text" bind:value={editingClip.speakerName} placeholder={$t('e.g., John, Mary')} />
                    </label>
                    <div class="form-actions">
                      <button class="secondary-button" on:click={cancelClipEdit}>{$t('Cancel')}</button>
                      <button class="primary-button" on:click={saveClipEdit}>{$t('Save')}</button>
                    </div>
                  </div>
                {:else}
                  <div class="clip-info">
                    {#if clip.originalText || clip.translatedText || clip.speakerName}
                      {#if clip.speakerName}
                        <div class="info-item">
                          <span class="label">{$t('Speaker:')}</span>
                          <span class="value">{clip.speakerName}</span>
                        </div>
                      {/if}
                      {#if clip.originalText}
                        <div class="info-item">
                          <span class="label">{$t('Original:')}</span>
                          <span class="value">{clip.originalText}</span>
                        </div>
                      {/if}
                      {#if clip.translatedText}
                        <div class="info-item">
                          <span class="label">{$t('Translation:')}</span>
                          <span class="value">{clip.translatedText}</span>
                        </div>
                      {/if}
                    {:else}
                      <span class="empty-info">{$t('No details yet — click edit to add')}</span>
                    {/if}
                  </div>
                {/if}
              </div>
            {/each}
          </div>
        {/if}
      </div>
    </div>

    <div class="footer">
      <button class="secondary-button" on:click={cancel} disabled={saving}>
        {$t('Cancel')}
      </button>
      <button class="primary-button" on:click={saveClips} disabled={saving || !videoUrl || editingIndex >= 0 || (!editingPack && clips.length === 0)}>
        {#if saving}
          <div class="spinner-small"></div>
          {$t('Saving...')}
        {:else}
          {editingPack ? $t('Save changes') : $t('Continue to Recording')}
        {/if}
      </button>
    </div>
  {/if}
</div>

<style>
  .container {
    max-width: 1400px;
    margin: 0 auto;
    padding: 1.5rem 1rem;
    display: flex;
    flex-direction: column;
  }

  header {
    margin-bottom: 1.5rem;
  }

  .back-button {
    display: inline-flex;
    align-items: center;
    gap: 0.5rem;
    padding: 0.5rem 0;
    background: none;
    border: none;
    color: var(--md-sys-color-primary);
    font-size: 0.95rem;
    cursor: pointer;
    margin-bottom: 1rem;
    transition: opacity 0.2s ease;
  }

  .back-button:hover:not(:disabled) {
    opacity: 0.7;
  }

  .back-button:disabled {
    opacity: 0.5;
    cursor: not-allowed;
  }

  .header-content h1 {
    font-size: 1.75rem;
    font-weight: 600;
    color: var(--md-sys-color-on-surface);
    margin: 0 0 0.25rem 0;
  }

  .subtitle {
    font-size: 1rem;
    color: var(--md-sys-color-on-surface-variant);
    margin: 0;
  }

  .loading-state,
  .error-state {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    padding: 4rem 2rem;
    text-align: center;
    color: var(--md-sys-color-on-surface-variant);
  }

  .error-state svg {
    color: var(--md-sys-color-error);
    margin-bottom: 1rem;
  }

  .spinner {
    width: 48px;
    height: 48px;
    border: 4px solid var(--md-sys-color-surface-container-highest);
    border-top-color: var(--md-sys-color-primary);
    border-radius: 50%;
    animation: spin 0.8s linear infinite;
    margin-bottom: 1rem;
  }

  .error-banner {
    display: flex;
    align-items: center;
    gap: 0.75rem;
    padding: 1rem;
    background: var(--md-sys-color-error-container);
    color: var(--md-sys-color-on-error-container);
    border-radius: 12px;
    margin-bottom: 1.5rem;
    font-size: 0.95rem;
  }

  .dismiss-button {
    margin-left: auto;
    background: none;
    border: none;
    color: inherit;
    cursor: pointer;
    padding: 0.25rem;
    border-radius: 4px;
    display: flex;
    align-items: center;
    justify-content: center;
    transition: opacity 0.2s;
  }

  .dismiss-button:hover {
    opacity: 0.7;
  }

  .content {
    display: grid;
    grid-template-columns: 1fr 400px;
    gap: 1.5rem;
    flex: 1;
  }

  .video-section {
    display: flex;
    flex-direction: column;
    gap: 1rem;
  }

  .video-wrapper {
    background: #000;
    border-radius: 12px;
    overflow: hidden;
  }


  .controls {
    display: flex;
    align-items: center;
    gap: 1rem;
    padding: 1rem;
    background: var(--md-sys-color-surface-container-low);
    border-radius: 12px;
  }

  .play-button {
    width: 48px;
    height: 48px;
    display: flex;
    align-items: center;
    justify-content: center;
    background: var(--md-sys-color-primary);
    color: var(--md-sys-color-on-primary);
    border: none;
    border-radius: 50%;
    cursor: pointer;
    transition: all 0.2s ease;
    flex-shrink: 0;
  }

  .play-button:hover {
    background: var(--md-sys-color-primary-container);
    color: var(--md-sys-color-on-primary-container);
  }

  .time-display {
    font-size: 0.9rem;
    font-variant-numeric: tabular-nums;
    color: var(--md-sys-color-on-surface);
    white-space: nowrap;
    flex-shrink: 0;
  }

  .marker-controls {
    display: flex;
    gap: 0.75rem;
  }

  .add-clip-button {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 0.5rem;
    padding: 0.875rem 1.5rem;
    background: var(--md-sys-color-primary);
    color: var(--md-sys-color-on-primary);
    border: none;
    border-radius: 100px;
    font-size: 0.95rem;
    font-weight: 500;
    cursor: pointer;
    transition: all 0.2s ease;
  }

  .add-clip-button:hover {
    background: var(--md-sys-color-primary-container);
    color: var(--md-sys-color-on-primary-container);
  }

  .new-clip-form {
    padding: 1.5rem;
    background: var(--md-sys-color-surface-container-low);
    border-radius: 12px;
  }

  .new-clip-form h3 {
    font-size: 1rem;
    font-weight: 500;
    color: var(--md-sys-color-on-surface);
    margin: 0 0 1rem 0;
  }

  .time-inputs {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 1rem;
    margin-bottom: 1rem;
  }

  .clips-section {
    display: flex;
    flex-direction: column;
    background: var(--md-sys-color-surface-container-low);
    border-radius: 12px;
    padding: 1.5rem;
    overflow-y: auto;
  }

  .clips-header {
    margin-bottom: 1.5rem;
  }

  .clips-header h2 {
    font-size: 1.25rem;
    font-weight: 600;
    color: var(--md-sys-color-on-surface);
    margin: 0 0 0.25rem 0;
  }

  .hint {
    font-size: 0.9rem;
    color: var(--md-sys-color-on-surface-variant);
    margin: 0;
  }

  .empty-clips {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    padding: 3rem 1rem;
    text-align: center;
    color: var(--md-sys-color-on-surface-variant);
  }

  .empty-clips svg {
    margin-bottom: 1rem;
    opacity: 0.5;
  }

  .empty-clips p {
    font-size: 1.125rem;
    font-weight: 500;
    margin: 0 0 0.25rem 0;
  }

  .empty-clips span {
    font-size: 0.9rem;
  }

  .clips-list {
    display: flex;
    flex-direction: column;
    gap: 0.75rem;
  }

  .clip-card {
    padding: 1rem;
    background: var(--md-sys-color-surface);
    border: 1px solid var(--md-sys-color-outline-variant);
    border-radius: 8px;
  }

  .clip-header {
    display: flex;
    align-items: center;
    gap: 0.75rem;
    margin-bottom: 0.75rem;
  }

  .clip-number {
    font-weight: 600;
    color: var(--md-sys-color-primary);
    font-size: 0.9rem;
  }

  .clip-time {
    font-size: 0.85rem;
    font-variant-numeric: tabular-nums;
    color: var(--md-sys-color-on-surface-variant);
  }

  .clip-actions {
    margin-left: auto;
    display: flex;
    gap: 0.25rem;
  }

  .icon-button {
    width: 32px;
    height: 32px;
    display: flex;
    align-items: center;
    justify-content: center;
    background: none;
    border: none;
    border-radius: 50%;
    color: var(--md-sys-color-on-surface-variant);
    cursor: pointer;
    transition: all 0.2s ease;
  }

  .icon-button:hover {
    background: var(--md-sys-color-surface-container-highest);
  }

  .icon-button.danger {
    color: var(--md-sys-color-error);
  }

  .icon-button.danger:hover {
    background: var(--md-sys-color-error-container);
  }

  .clip-info {
    display: flex;
    flex-direction: column;
    gap: 0.5rem;
  }

  .info-item {
    display: flex;
    gap: 0.5rem;
    font-size: 0.9rem;
  }

  .info-item .label {
    color: var(--md-sys-color-on-surface-variant);
    font-weight: 500;
    min-width: 90px;
  }

  .info-item .value {
    color: var(--md-sys-color-on-surface);
    flex: 1;
  }

  .empty-info {
    font-size: 0.85rem;
    color: var(--md-sys-color-on-surface-variant);
    font-style: italic;
  }

  .clip-edit-form {
    display: flex;
    flex-direction: column;
    gap: 0.75rem;
  }

  label {
    display: block;
    font-size: 0.9rem;
    font-weight: 500;
    color: var(--md-sys-color-on-surface);
    margin-bottom: 0.25rem;
  }

  input[type="text"],
  input[type="number"],
  textarea {
    width: 100%;
    padding: 0.75rem;
    background: var(--md-sys-color-surface-container);
    border: 1px solid var(--md-sys-color-outline);
    border-radius: 8px;
    font-size: 0.95rem;
    color: var(--md-sys-color-on-surface);
    font-family: inherit;
    transition: all 0.2s ease;
  }

  input[type="text"]:focus,
  input[type="number"]:focus,
  textarea:focus {
    outline: none;
    border-color: var(--md-sys-color-primary);
    box-shadow: 0 0 0 1px var(--md-sys-color-primary);
  }

  textarea {
    resize: vertical;
  }

  .form-actions {
    display: flex;
    gap: 0.75rem;
    justify-content: flex-end;
  }

  .footer {
    display: flex;
    gap: 1rem;
    justify-content: flex-end;
    padding-top: 1.5rem;
    margin-top: 1.5rem;
    border-top: 1px solid var(--md-sys-color-outline-variant);
  }

  .primary-button,
  .secondary-button {
    display: inline-flex;
    align-items: center;
    gap: 0.5rem;
    padding: 0.875rem 1.5rem;
    border: none;
    border-radius: 100px;
    font-size: 0.95rem;
    font-weight: 500;
    cursor: pointer;
    transition: all 0.2s ease;
  }

  .primary-button {
    background: var(--md-sys-color-primary);
    color: var(--md-sys-color-on-primary);
  }

  .primary-button:hover:not(:disabled) {
    background: var(--md-sys-color-primary-container);
    color: var(--md-sys-color-on-primary-container);
  }

  .secondary-button {
    background: var(--md-sys-color-surface-container-high);
    color: var(--md-sys-color-on-surface);
  }

  .secondary-button:hover:not(:disabled) {
    background: var(--md-sys-color-surface-container-highest);
  }

  .primary-button:disabled,
  .secondary-button:disabled {
    opacity: 0.6;
    cursor: not-allowed;
  }

  .spinner-small {
    width: 16px;
    height: 16px;
    border: 2px solid currentColor;
    border-top-color: transparent;
    border-radius: 50%;
    animation: spin 0.8s linear infinite;
  }

  @keyframes spin {
    to { transform: rotate(360deg); }
  }

  @media (max-width: 1024px) {
    .content {
      grid-template-columns: 1fr;
    }

    .clips-section {
      max-height: 400px;
    }
  }

  @media (max-width: 768px) {
    .container {
      padding: 1rem;
    }

    .header-content h1 {
      font-size: 1.5rem;
    }

    .marker-controls {
      flex-direction: column;
    }

    .time-inputs {
      grid-template-columns: 1fr;
    }

    .footer {
      flex-direction: column-reverse;
    }

    .primary-button,
    .secondary-button {
      width: 100%;
      justify-content: center;
    }
  }
</style>
