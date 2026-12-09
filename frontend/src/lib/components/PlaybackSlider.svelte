<script>
  import { onDestroy } from 'svelte';

  export let position, duration, playing, label, seek;
  export let clips = [];

  let shown = 0, dragging = false, pending = null;
  let frame, lastSample = 0;

  function follow(seconds, running) {
    cancelAnimationFrame(frame);
    const now = performance.now();
    const interval = Math.min(now - lastSample, 200);
    lastSample = now;
    if (dragging) return;
    if (pending && Math.abs(seconds - pending.target) > .35 && now < pending.until) return;
    pending = null;
    const start = shown, distance = seconds - start;
    if (!running || distance <= 0 || distance > .5 || interval < 1) {
      shown = seconds;
      return;
    }
    // Interpolate between confirmed positions so stalls never advance the thumb.
    function draw(time) {
      const fraction = Math.min(1, (time - now) / interval);
      shown = start + distance * fraction;
      if (fraction < 1) frame = requestAnimationFrame(draw);
    }
    frame = requestAnimationFrame(draw);
  }
  $: follow(position, playing);
  onDestroy(() => cancelAnimationFrame(frame));

  function preview(event) {
    cancelAnimationFrame(frame);
    dragging = true;
    shown = event.currentTarget.valueAsNumber;
  }
  function commit(event) {
    const target = event.currentTarget.valueAsNumber;
    dragging = false;
    shown = target;
    pending = {target, until: performance.now() + 800};
    seek(target);
  }
  function cancelDrag() {
    dragging = false;
    shown = position;
  }

  function stepWithKeyboard(event) {
    if (!['ArrowLeft', 'ArrowRight', 'ArrowDown', 'ArrowUp'].includes(event.key)) return;
    event.preventDefault();
    const forward = event.key === 'ArrowRight' || event.key === 'ArrowUp';
    const step = event.shiftKey ? 5 : .1;
    event.currentTarget.valueAsNumber = Math.max(0, Math.min(duration, shown + (forward ? step : -step)));
    commit(event);
  }
</script>

<div class="scrubber">
  <div class="rail" aria-hidden="true">
    {#if duration > 0}
      {#each clips as clip}
        <i style:left={`${100 * clip.startTime / duration}%`} style:width={`${100 * (clip.endTime - clip.startTime) / duration}%`}></i>
      {/each}
    {/if}
    <div class="fill" style:transform={`scaleX(${duration > 0 ? Math.min(1, Math.max(0, shown / duration)) : 0})`}></div>
  </div>
  <input type="range" min="0" max={duration || 0} step="0.001" value={shown} disabled={!(duration > 0)}
    aria-label={label} aria-valuetext={`${Math.floor(shown / 60)}:${String(Math.floor(shown % 60)).padStart(2, '0')}`}
    on:input={preview} on:change={commit} on:pointercancel={cancelDrag} on:keydown={stepWithKeyboard} />
</div>

<style>
  .scrubber { position: relative; flex: 1 1 7rem; min-width: 0; height: 44px; }
  .rail { position: absolute; inset: 50% 7px auto; height: 5px; transform: translateY(-50%); overflow: hidden; border-radius: 5px; background: var(--md-sys-color-surface-container-highest); }
  .fill, i { position: absolute; height: 100%; background: var(--md-sys-color-primary); }
  .fill { inset: 0; transform-origin: left; }
  i { opacity: .4; }
  input { appearance: none; -webkit-appearance: none; position: relative; width: 100%; height: 100%; margin: 0; padding: 0; border: 0; border-radius: 0; box-shadow: none; background: transparent; cursor: pointer; }
  input::-webkit-slider-runnable-track { height: 5px; background: transparent; }
  input::-webkit-slider-thumb { -webkit-appearance: none; width: 14px; height: 20px; margin-top: -7.5px; border: 0; border-radius: 7px; background: var(--md-sys-color-primary); }
  input::-moz-range-track { height: 5px; background: transparent; }
  input::-moz-range-thumb { width: 14px; height: 20px; border: 0; border-radius: 7px; background: var(--md-sys-color-primary); }
  input:not(:focus-visible) { outline: none; }
</style>
