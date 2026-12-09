<script context="module">
  let sequence = 0;
</script>

<script>
  import { palette, t } from '$lib/i18n';
  import { onMount, createEventDispatcher } from 'svelte';

  export let src;
  export let controls = false;
  export let handle = null;
  const dispatch = createEventDispatcher();
  let status = 'Loading video…';

  onMount(() => {
    const id = ++sequence;
    const bridge = window.DubStageVideo;
    let position = 0, resolvePlay, rejectPlay, disposed = false;
    const abort = new AbortController();
    handle = {
      duration: 0, muted: false,
      get currentTime() { return position; },
      set currentTime(seconds) { position = seconds; bridge.seek(id, Math.round(seconds * 1000)); },
      play() {
        return new Promise((resolve, reject) => {
          resolvePlay = resolve;
          rejectPlay = reject;
          bridge.play(id, this.muted);
        });
      },
      pause() { bridge.pause(id); }
    };
    function fail() {
      status = 'Android could not open this video.';
      rejectPlay?.(new Error(status));
      dispatch('error');
    }
    function receive(owner, event, ms) {
      if (owner !== id || disposed) return;
      if (event === 'error') { fail(); return; }
      if (event === 'ready') {
        status = '';
        handle.duration = ms / 1000;
        dispatch('loadedmetadata');
        return;
      }
      if (event === 'play') {
        // Android can still report the previous position just after a seek.
        resolvePlay?.();
      } else {
        position = ms / 1000;
        dispatch('timeupdate');
      }
      if (event !== 'time') dispatch(event);
    }
    window.dubStageVideoEvent = receive;
    async function load() {
      if (!bridge.begin(id, src)) {
        const blob = await (await fetch(src, {signal: abort.signal})).blob();
        for (let offset = 0; offset < blob.size; offset += 192 * 1024) {
          const chunk = blob.slice(offset, offset + 192 * 1024);
          const encoded = await new Promise((resolve, reject) => {
            const reader = new FileReader();
            reader.onload = () => resolve(reader.result.split(',')[1]);
            reader.onerror = () => reject(reader.error);
            reader.readAsDataURL(chunk);
          });
          if (disposed) return;
          if (!bridge.append(id, encoded)) throw new Error('Video cache unavailable');
        }
      }
      if (!disposed) bridge.open(id, src, controls, 0xff000000 | parseInt($palette.primary.slice(1), 16), $t('Video position'));
    }
    load().catch(() => { if (!disposed) fail(); });
    return () => {
      disposed = true;
      abort.abort();
      rejectPlay?.(new Error('Player closed'));
      bridge?.close(id);
      if (window.dubStageVideoEvent === receive) delete window.dubStageVideoEvent;
    };
  });
</script>

{#if status}<p role="status">{$t(status)}</p>{/if}
