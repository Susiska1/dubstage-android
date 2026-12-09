<script>
  import { palette, t } from '$lib/i18n';
  import PlaybackSlider from '$lib/components/PlaybackSlider.svelte';
  import NativeVideo from '$lib/components/NativeVideo.svelte';
  import { onMount } from 'svelte';
  import { separateVocals } from '$lib/utils/pack-manager';
  import { settings } from '$lib/stores/app';
  import { db } from '$lib/db';

  export let clip, videoUrl, take, saved, busy = false;
  let video, backing, canvas, backingUrl, voice, id, timer, pulse, permission;
  let ready = false, disposed = false, phase = 'loading', error = '', started = 0, position = 0;
  $: busy = !['idle', 'preview', 'review', 'paused'].includes(phase);

  onMount(() => {
    id = window.dubStageVoiceSequence = (window.dubStageVoiceSequence || 0) + 1;
    voice = window.DubStageVoice;
    voice.attach(id);
    window.dubStageVoiceEvent = (owner, event) => {
      if (owner !== id || disposed) return;
      if (event === 'granted' || event === 'denied') { permission?.(event === 'granted'); return; }
      if (event === 'playing') { phase = 'review'; return; }
      if (event === 'ended' || event === 'reviewError') {
        if (event === 'reviewError') error = 'Android could not play this take.';
        clearInterval(pulse);
        phase = 'idle';
      } else {
        error = 'Recording interrupted. Please record the take again.';
        cancel();
      }
    };
    db.getTrack(clip.id, 'instrumental').then(track => {
      if (!disposed && track?.blob) backingUrl = URL.createObjectURL(track.blob);
    }).catch(() => error = 'Backing track unavailable.').finally(() => { if (!disposed) phase = 'idle'; });
    return () => {
      disposed = true;
      permission?.(false);
      stopMedia();
      voice.close(id);
      delete window.dubStageVoiceEvent;
      if (backingUrl) URL.revokeObjectURL(backingUrl);
    };
  });

  function stopMedia() {
    clearTimeout(timer);
    clearInterval(pulse);
    video?.pause();
    backing?.pause();
  }
  function cancel() {
    stopMedia();
    voice.discard(id);
    voice.stopReview(id);
    phase = 'idle';
  }

  async function finish() {
    if (!['preview', 'recording'].includes(phase)) return;
    const record = phase === 'recording';
    stopMedia();
    if (!record) { phase = 'idle'; return; }
    phase = 'saving';
    const duration = (performance.now() - started) / 1000;
    try {
      const size = voice.finish(id);
      if (!size) throw new Error('The take was too short or the microphone was interrupted.');
      const chunks = [];
      for (let offset = 0; offset < size;) {
        const data = atob(voice.read(id, offset));
        if (!data.length) throw new Error('Incomplete recording.');
        chunks.push(Uint8Array.from(data, c => c.charCodeAt(0)));
        offset += data.length;
      }
      const blob = new Blob(chunks, {type: 'audio/mp4'});
      const result = await db.saveRecording({id: take?.id ?? `take-${clip.id}`, clipId: clip.id,
        packId: clip.packId, duration, blob});
      if (!disposed) saved(result);
    } catch (err) { error = err.message; }
    finally { voice.discard(id); phase = 'idle'; }
  }

  function drawLevel() {
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    const height = Math.max(1, voice.amplitude(id) / 32768 * canvas.height);
    ctx.drawImage(canvas, -4, 0);
    ctx.clearRect(canvas.width - 4, 0, 4, canvas.height);
    ctx.fillStyle = $palette.primary;
    ctx.fillRect(canvas.width - 4, (canvas.height - height) / 2, 3, height);
  }

  async function start(record, silent = false) {
    if (phase !== 'idle') return;
    phase = 'starting';
    error = '';
    try {
      if (!(clip.startTime >= 0 && clip.endTime > clip.startTime && clip.startTime < video.duration)) {
        throw new Error('This clip has an invalid time range.');
      }
      if (record) {
        const allowed = await new Promise(resolve => { permission = resolve; voice.requestMic(id); });
        permission = null;
        if (disposed) return;
        if (!allowed) throw new Error('Allow microphone access in Android to record a take.');
        if (!voice.prepare(id)) throw new Error('Android could not open the microphone.');
      }
      video.currentTime = clip.startTime;
      video.muted = record || silent;
      if (backing) backing.currentTime = 0;
      await Promise.all([video.play(), record && backing?.play()]);
      if (disposed || phase !== 'starting') return;
      if (record) {
        if (!voice.start(id)) throw new Error('Android could not start recording.');
        started = performance.now();
        canvas.getContext('2d').clearRect(0, 0, canvas.width, canvas.height);
        pulse = setInterval(drawLevel, 80);
      }
      phase = record ? 'recording' : 'preview';
      timer = setTimeout(finish, Math.max(0, clip.endTime - video.currentTime) * 1000);
    } catch (err) { if (!disposed) { cancel(); error = err.message; } }
  }

  async function reviewTake() {
    if (phase === 'review' || phase === 'paused') {
      const pause = phase === 'review';
      voice.pauseReview(id, pause);
      phase = pause ? 'paused' : 'review';
      return;
    }
    phase = 'opening';
    error = '';
    position = 0;
    try {
      if (!voice.beginReview(id)) throw new Error('Could not open the take.');
      for (let offset = 0; offset < take.blob.size; offset += 49152) {
        const bytes = new Uint8Array(await take.blob.slice(offset, offset + 49152).arrayBuffer());
        if (disposed || phase !== 'opening') return;
        if (!voice.append(id, btoa(String.fromCharCode(...bytes)))) throw new Error('Could not load the take.');
      }
      if (!voice.playReview(id)) throw new Error('Android could not play this take.');
      pulse = setInterval(() => position = voice.position(id) / 1000, 150);
    } catch (err) { if (!disposed) { cancel(); error = err.message; } }
  }
  async function separate() {
    phase = 'separating'; error = '';
    try {
      const tracks = await separateVocals(clip.packId, clip.id, $settings.separationModel, $settings.separationMode);
      if (!disposed) {
        if (backingUrl) URL.revokeObjectURL(backingUrl);
        backingUrl = URL.createObjectURL(tracks.instrumental);
      }
    } catch (err) { if (!disposed) error = err.message; }
    finally { if (!disposed) phase = 'idle'; }
  }
</script>

<section>
  <NativeVideo src={videoUrl} bind:handle={video}
    on:loadedmetadata={() => { video.currentTime = clip.startTime; ready = true; }}
    on:error={() => { ready = false; if (voice) cancel(); }} on:suspend={finish} on:ended={finish} />
  <button class="session-button" disabled={phase !== 'idle'} on:click={separate}>{phase === 'separating' ? $t('Separating…') : $settings.separationMode === 'local' ? $t('Separate on phone') : $t('Separate on server')}</button>
  {#if backingUrl}<audio bind:this={backing} src={backingUrl}></audio>{/if}
  <p>{clip.startTime?.toFixed(2) ?? '—'}–{clip.endTime?.toFixed(2) ?? '—'} {$t('s')} · {clip.speakerName || $t('Dialogue')}</p>
  <strong>{clip.translatedText || clip.originalText || $t('No dialogue text')}</strong>
  {#if clip.translatedText && clip.originalText}<p>{clip.originalText}</p>{/if}
  <p>{backingUrl ? $t('Use headphones to record with the backing track.') : $t('Preview the original audio. The video is muted while recording.')}</p>
  <div class="actions">
    <button class="session-button" disabled={!ready || phase !== 'idle'} on:click={() => start(false)}>
      <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M7 4.8a1 1 0 0 1 1.5-.86l12 7.2a1 1 0 0 1 0 1.72l-12 7.2A1 1 0 0 1 7 19.2Z"/></svg>
       {$t('Preview clip')}
     </button>
     <button class="session-button" disabled={!ready || phase !== 'idle'} on:click={() => start(false, true)}>
       <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 9h4l5-5v16l-5-5H3zm12.4-.8 2.6 2.6 2.6-2.6 1.4 1.4-2.6 2.6 2.6 2.6-1.4 1.4-2.6-2.6-2.6 2.6-1.4-1.4 2.6-2.6L14 9.6z"/></svg>
       {$t('Play silently')}
     </button>
    <button class="session-button primary" disabled={!ready || phase !== 'idle'} on:click={() => start(true)}>
      <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="9" y="2" width="6" height="12" rx="3"/><path d="M5 11h2a5 5 0 0 0 10 0h2a7 7 0 0 1-6 6.93V21h-2v-3.07A7 7 0 0 1 5 11Z"/></svg>
      {take ? $t('Re-record') : $t('Record')}
    </button>
    <button class="session-button stop" disabled={phase !== 'recording' && phase !== 'preview'} on:click={finish}>
      <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="5" y="5" width="14" height="14" rx="3"/></svg>
      {$t('Stop')}
    </button>
  </div>
  <canvas bind:this={canvas} width="600" height="64" hidden={phase !== 'recording'} aria-label={$t('Live microphone waveform')}></canvas>
  <p role="status">{phase === 'starting' ? $t('Starting…') : phase === 'saving' ? $t('Saving take…') : phase === 'recording' ? $t('Recording…') : ''}</p>
  {#if error}<p role="alert">{$t(error)}</p>{/if}
  {#if take?.blob && ['idle', 'opening', 'review', 'paused'].includes(phase)}
    <div class="actions">
      <button class="session-button" disabled={phase === 'opening'} on:click={reviewTake}>
        <svg viewBox="0 0 24 24" aria-hidden="true">
          {#if phase === 'review'}<path d="M6 5h4v14H6zm8 0h4v14h-4z"/>
          {:else}<path d="M7 4v16l13-8z"/>{/if}
        </svg>
        {phase === 'review' ? $t('Pause take') : phase === 'paused' ? $t('Resume take') : $t('Play saved take')}
      </button>
      {#if phase === 'review' || phase === 'paused'}
        <PlaybackSlider {position} duration={take.duration} playing={phase === 'review'} label={$t('Take position')}
          seek={seconds => { position = seconds; voice.seek(id, Math.round(seconds * 1000)); }} />
        <button class="session-button stop" on:click={cancel}>{$t('Stop take')}</button>
      {/if}
    </div>
  {/if}
</section>

<style>
  section { max-width: 48rem; display: grid; grid-template-columns: minmax(0, 1fr); gap: .65rem; padding: 1rem; background: var(--md-sys-color-surface-container); border-radius: 24px; }
  canvas, audio { width: 100%; }
  .actions { display: flex; flex-wrap: wrap; align-items: center; gap: .5rem; }
  [role="alert"] { color: var(--md-sys-color-error); }
</style>
