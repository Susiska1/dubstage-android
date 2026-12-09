// Merge only the mute intervals. Each take and stem keeps its exact clip timing.
export function dubbedRanges(clips, takes) {
  const ranges = [];
  for (const clip of clips.filter(clip => takes[clip.id]).sort((a, b) => a.startTime - b.startTime)) {
    const previous = ranges.at(-1);
    if (previous && clip.startTime <= previous.end + 0.020) previous.end = Math.max(previous.end, clip.endTime);
    else ranges.push({ start: clip.startTime, end: clip.endTime });
  }
  return ranges;
}

export function scheduleOriginal(gain, ranges, enabled, mediaStart = 0, clockStart = 0) {
  gain.setValueAtTime(enabled ? 1 : 0, clockStart);
  if (!enabled) return;
  for (const {start, end} of ranges) {
    if (end <= mediaStart) continue;
    gain.setValueAtTime(0, clockStart + Math.max(0, start - mediaStart));
    gain.setValueAtTime(1, clockStart + end - mediaStart);
  }
}
