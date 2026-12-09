<script>
  import { t } from '$lib/i18n';
  import NativeVideo from '$lib/components/NativeVideo.svelte';
  import { goto } from '$app/navigation';
  import { onMount } from 'svelte';

  let videoFile = null;
  let videoPreviewUrl = null;
  let packTitle = '';
  let isProcessing = false;
  let error = null;
  let dragActive = false;

  let fileInput;

  async function handleFileSelect(event) {
    const file = event.target.files?.[0];
    if (file) {
      processFile(file);
    }
  }

  function handleDragEnter(event) {
    event.preventDefault();
    dragActive = true;
  }

  function handleDragLeave(event) {
    event.preventDefault();
    dragActive = false;
  }

  function handleDragOver(event) {
    event.preventDefault();
  }

  function handleDrop(event) {
    event.preventDefault();
    dragActive = false;

    const file = event.dataTransfer.files?.[0];
    if (file) {
      processFile(file);
    }
  }

  function processFile(file) {
    error = null;

    if (!file.type.startsWith('video/')) {
      error = 'Please select a valid video file';
      return;
    }

    videoFile = file;

    // Generate preview URL
    if (videoPreviewUrl) {
      URL.revokeObjectURL(videoPreviewUrl);
    }
    videoPreviewUrl = URL.createObjectURL(file);

    // Auto-fill title from filename
    if (!packTitle) {
      packTitle = file.name.replace(/\.[^/.]+$/, '');
    }
  }

  function clearVideo() {
    if (videoPreviewUrl) {
      URL.revokeObjectURL(videoPreviewUrl);
    }
    videoFile = null;
    videoPreviewUrl = null;
  }

  async function createPack() {
    if (!videoFile) {
      error = 'Please select a video file';
      return;
    }

    if (!packTitle.trim()) {
      error = 'Please enter a pack title';
      return;
    }

    isProcessing = true;
    error = null;

    try {
      const { createPackFromVideo, generateThumbnail, updatePackThumbnail } =
        await import('$lib/utils/pack-manager');

      // Create pack with video
      const pack = await createPackFromVideo(videoFile, packTitle.trim());

      // Generate and save thumbnail
      try {
        const thumbnailUrl = await generateThumbnail(videoFile, 1);
        await updatePackThumbnail(pack.id, thumbnailUrl);
      } catch (thumbError) {
        console.warn('Failed to generate thumbnail:', thumbError);
      }

      // Navigate to clips editor
      goto(`/create/clips?packId=${pack.id}`);
    } catch (err) {
      console.error('Failed to create pack:', err);
      error = 'Failed to create pack. Please try again.';
      isProcessing = false;
    }
  }

  function cancel() {
    goto('/record');
  }

  onMount(() => {
    return () => {
      if (videoPreviewUrl) {
        URL.revokeObjectURL(videoPreviewUrl);
      }
    };
  });
</script>

<svelte:head><title>{$t('Create New Pack')} · DubStage</title></svelte:head>

<div class="container">
  <header>
    <button class="back-button" on:click={cancel}>
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
        <path d="M19 12H5m0 0l7 7m-7-7l7-7"/>
      </svg>
      {$t('Back')}
    </button>
    <h1>{$t('Create New Pack')}</h1>
    <p class="subtitle">{$t('Upload a video to start dubbing')}</p>
  </header>

  {#if error}
    <div class="error-banner">
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
        <circle cx="12" cy="12" r="10"/>
        <path d="M12 8v4m0 4h.01"/>
      </svg>
      {$t(error)}
    </div>
  {/if}

  <div class="upload-section">
    {#if !videoFile}
      <div
        class="drop-zone"
        class:active={dragActive}
        on:dragenter={handleDragEnter}
        on:dragleave={handleDragLeave}
        on:dragover={handleDragOver}
        on:drop={handleDrop}
        role="group"
      >
        <button class="browse-button" type="button" on:click={() => fileInput.click()}>{$t('Choose video')}</button>
        <p>MP4 · MOV · AVI</p>
      </div>

      <input
        bind:this={fileInput}
        type="file"
        accept="video/*"
        on:change={handleFileSelect}
        style="display: none;"
      />
    {:else}
      <div class="video-preview">
        <div class="preview-header">
          <h3>{$t('Video Preview')}</h3>
          <button class="icon-button" on:click={clearVideo} title={$t('Remove video')}>
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <path d="M18 6L6 18M6 6l12 12"/>
            </svg>
          </button>
        </div>

        {#key videoPreviewUrl}<NativeVideo src={videoPreviewUrl} controls />{/key}

        <div class="video-info">
          <div class="info-row">
            <span class="label">{$t('File:')}</span>
            <span class="value">{videoFile.name}</span>
          </div>
          <div class="info-row">
            <span class="label">{$t('Size:')}</span>
            <span class="value">{(videoFile.size / 1024 / 1024).toFixed(2)} {$t('MB')}</span>
          </div>
          <div class="info-row">
            <span class="label">{$t('Type:')}</span>
            <span class="value">{videoFile.type}</span>
          </div>
        </div>
      </div>

      <div class="form-section">
        <label for="pack-title">
          {$t('Pack Title')}
          <input
            id="pack-title"
            type="text"
            bind:value={packTitle}
            placeholder={$t('Enter a name for this dubbing pack')}
            maxlength="100"
            disabled={isProcessing}
          />
        </label>
      </div>

      <div class="actions">
        <button class="secondary-button" on:click={cancel} disabled={isProcessing}>
          {$t('Cancel')}
        </button>
        <button class="primary-button" on:click={createPack} disabled={isProcessing}>
          {#if isProcessing}
            <div class="spinner-small"></div>
            {$t('Creating...')}
          {:else}
            {$t('Continue')}
          {/if}
        </button>
      </div>
    {/if}
  </div>
</div>

<style>
  .container {
    max-width: 800px;
    margin: 0 auto;
    padding: 2rem 1rem;
  }

  header {
    margin-bottom: 2rem;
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

  .back-button:hover {
    opacity: 0.7;
  }

  h1 {
    font-size: 2rem;
    font-weight: 600;
    color: var(--md-sys-color-on-surface);
    margin: 0 0 0.5rem 0;
  }

  .subtitle {
    font-size: 1rem;
    color: var(--md-sys-color-on-surface-variant);
    margin: 0;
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

  .upload-section {
    background: var(--md-sys-color-surface-container-low);
    border-radius: 16px;
    padding: 2rem;
  }

  .drop-zone {
    display: grid;
    justify-items: center;
    gap: .75rem;
    padding: 1.5rem .5rem;
  }
  .drop-zone p { font-size: .85rem; color: var(--md-sys-color-on-surface-variant); }
  .browse-button {
    min-height: 52px;
    padding: .75rem 2rem;
    border: 0;
    border-radius: 28px;
    background: var(--md-sys-color-primary);
    color: var(--md-sys-color-on-primary);
    font: inherit;
    font-weight: 600;
    cursor: pointer;
  }
  .drop-zone.active .browse-button { background: var(--md-sys-color-on-primary-container); }

  .video-preview {
    margin-bottom: 2rem;
  }

  .preview-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 1rem;
  }

  .preview-header h3 {
    font-size: 1.125rem;
    font-weight: 500;
    color: var(--md-sys-color-on-surface);
    margin: 0;
  }

  .icon-button {
    width: 36px;
    height: 36px;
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


  .video-info {
    display: flex;
    flex-direction: column;
    gap: 0.5rem;
    padding: 1rem;
    background: var(--md-sys-color-surface-container);
    border-radius: 8px;
  }

  .info-row {
    display: flex;
    justify-content: space-between;
    font-size: 0.9rem;
  }

  .info-row .label {
    color: var(--md-sys-color-on-surface-variant);
    font-weight: 500;
  }

  .info-row .value {
    color: var(--md-sys-color-on-surface);
  }

  .form-section {
    margin-bottom: 2rem;
  }

  label {
    display: block;
    font-size: 0.95rem;
    font-weight: 500;
    color: var(--md-sys-color-on-surface);
    margin-bottom: 0.5rem;
  }

  input[type="text"] {
    width: 100%;
    padding: 0.875rem 1rem;
    background: var(--md-sys-color-surface);
    border: 1px solid var(--md-sys-color-outline);
    border-radius: 8px;
    font-size: 1rem;
    color: var(--md-sys-color-on-surface);
    transition: all 0.2s ease;
  }

  input[type="text"]:focus {
    outline: none;
    border-color: var(--md-sys-color-primary);
    box-shadow: 0 0 0 1px var(--md-sys-color-primary);
  }

  input[type="text"]:disabled {
    opacity: 0.6;
    cursor: not-allowed;
  }

  .actions {
    display: flex;
    gap: 1rem;
    justify-content: flex-end;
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

  @media (max-width: 768px) {
    .container {
      padding: 1rem;
    }

    h1 {
      font-size: 1.5rem;
    }

    .upload-section {
      padding: 1rem;
    }



    .actions {
      flex-direction: column-reverse;
    }

    .primary-button,
    .secondary-button {
      width: 100%;
      justify-content: center;
    }
  }
</style>
