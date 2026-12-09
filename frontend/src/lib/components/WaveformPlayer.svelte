<script>
  /**
   * WaveformPlayer Component
   * Displays audio waveform with playback and recording visualization
   */
  import { onMount, onDestroy } from 'svelte';
  import WaveSurfer from 'wavesurfer.js';

  export let audioUrl = null;
  export let peaks = null;
  export let height = 128;
  export let waveColor = '#4CAF50';
  export let progressColor = '#1976D2';
  export let cursorColor = '#FF5722';

  let container;
  let wavesurfer;
  let ready = false;

  onMount(() => {
    if (!audioUrl && !peaks) return;

    wavesurfer = WaveSurfer.create({
      container,
      height,
      waveColor,
      progressColor,
      cursorColor,
      cursorWidth: 2,
      barWidth: 2,
      barGap: 1,
      barRadius: 2,
      responsive: true,
      normalize: true,
      backend: 'WebAudio'
    });

    if (audioUrl) {
      wavesurfer.load(audioUrl);
    } else if (peaks) {
      wavesurfer.load(peaks);
    }

    wavesurfer.on('ready', () => {
      ready = true;
    });

    return () => {
      if (wavesurfer) {
        wavesurfer.destroy();
      }
    };
  });

  export function play() {
    if (wavesurfer && ready) {
      wavesurfer.play();
    }
  }

  export function pause() {
    if (wavesurfer && ready) {
      wavesurfer.pause();
    }
  }

  export function stop() {
    if (wavesurfer && ready) {
      wavesurfer.stop();
    }
  }

  export function seekTo(progress) {
    if (wavesurfer && ready) {
      wavesurfer.seekTo(progress);
    }
  }

  export function getCurrentTime() {
    return wavesurfer?.getCurrentTime() || 0;
  }

  export function getDuration() {
    return wavesurfer?.getDuration() || 0;
  }
</script>

<div class="waveform-container">
  <div bind:this={container} class="waveform"></div>
</div>

<style>
  .waveform-container {
    width: 100%;
    padding: 1rem;
    background: var(--md-sys-color-surface-container);
    border-radius: 12px;
  }

  .waveform {
    width: 100%;
  }
</style>
