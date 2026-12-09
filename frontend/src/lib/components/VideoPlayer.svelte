<script>
  /**
   * VideoPlayer Component
   * Synchronized video playback with line-by-line dubbing
   */
  import { onMount } from 'svelte';

  export let videoUrl = null;
  export let currentTime = 0;
  export let onTimeUpdate = null;
  export let onEnded = null;

  let videoElement;
  let isPlaying = false;

  onMount(() => {
    if (videoElement && onTimeUpdate) {
      videoElement.addEventListener('timeupdate', () => {
        currentTime = videoElement.currentTime;
        onTimeUpdate(currentTime);
      });
    }

    if (videoElement && onEnded) {
      videoElement.addEventListener('ended', onEnded);
    }
  });

  export function play() {
    if (videoElement) {
      videoElement.play();
      isPlaying = true;
    }
  }

  export function pause() {
    if (videoElement) {
      videoElement.pause();
      isPlaying = false;
    }
  }

  export function seek(time) {
    if (videoElement) {
      videoElement.currentTime = time;
    }
  }

  export function getCurrentTime() {
    return videoElement?.currentTime || 0;
  }

  export function getDuration() {
    return videoElement?.duration || 0;
  }
</script>

<div class="video-container">
  {#if videoUrl}
    <video
      bind:this={videoElement}
      src={videoUrl}
      class="video-player"
      playsinline
      preload="auto"
    >
      <track kind="captions" />
    </video>
  {:else}
    <div class="video-placeholder">
      <span class="material-icons">video_library</span>
      <p>No video loaded</p>
    </div>
  {/if}
</div>

<style>
  .video-container {
    width: 100%;
    aspect-ratio: 16 / 9;
    background: var(--md-sys-color-surface-container-highest);
    border-radius: 16px;
    overflow: hidden;
    display: flex;
    align-items: center;
    justify-content: center;
  }

  .video-player {
    width: 100%;
    height: 100%;
    object-fit: contain;
  }

  .video-placeholder {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 1rem;
    color: var(--md-sys-color-on-surface-variant);
  }

  .video-placeholder .material-icons {
    font-size: 64px;
    opacity: 0.6;
  }
</style>
