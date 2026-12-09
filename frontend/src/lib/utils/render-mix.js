import { db } from '$lib/db';
import { dubbedRanges, scheduleOriginal } from './mix-timeline';

export async function renderMix(blob, url, clips, takes, voiceLevel, originalLevel, outside, signal) {
  try {
    const { fastMix } = await import('./fast-mix');
    return await fastMix(blob, clips, takes, voiceLevel, originalLevel, outside, signal);
  } catch (err) {
    signal.throwIfAborted();
    console.warn('Using playback-based MP4 export', err);
  }
  const canvas = document.createElement('canvas');
  if (!canvas.captureStream || !window.MediaRecorder || !window.AudioContext) {
    throw new Error('This browser does not support local video export.');
  }
  const mimeType = 'video/mp4;codecs=avc1,mp4a.40.2';
  if (!MediaRecorder.isTypeSupported(mimeType)) throw new Error('No supported video encoder is available.');

  const audio = new AudioContext();
  const video = document.createElement('video');
  video.playsInline = true;
  const output = audio.createMediaStreamDestination();
  let stream, recorder, frame;
  try {
    await audio.resume();
    signal.throwIfAborted();
    await new Promise((resolve, reject) => {
      const abort = () => reject(signal.reason);
      signal.addEventListener('abort', abort, { once: true });
      video.onloadeddata = () => { signal.removeEventListener('abort', abort); resolve(); };
      video.onerror = () => { signal.removeEventListener('abort', abort); reject(new Error('Cannot read the source video.')); };
      video.src = url;
      video.load();
    });
    const backing = audio.createGain();
    backing.gain.value = 0;
    audio.createMediaElementSource(video).connect(backing).connect(output);
    const voice = audio.createGain();
    voice.gain.value = voiceLevel;
    voice.connect(output);
    const segments = [];
    for (const clip of clips) {
      const take = takes[clip.id];
      if (!take) continue;
      signal.throwIfAborted();
      const buffer = await audio.decodeAudioData(await take.blob.arrayBuffer());
      const track = await db.getTrack(clip.id, 'instrumental');
      const instrumental = track?.blob ? await audio.decodeAudioData(await track.blob.arrayBuffer()) : null;
      segments.push({ instrumental, start: clip.startTime, end: clip.endTime, buffer });
    }
    signal.throwIfAborted();
    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    const picture = canvas.getContext('2d');
    picture.drawImage(video, 0, 0);
    stream = canvas.captureStream(30);
    stream.addTrack(output.stream.getAudioTracks()[0]);
    recorder = new MediaRecorder(stream, { mimeType });
    const chunks = [];
    return await new Promise((resolve, reject) => {
      signal.addEventListener('abort', () => reject(signal.reason), { once: true });
      recorder.ondataavailable = event => { if (event.data.size) chunks.push(event.data); };
      recorder.onerror = () => reject(new Error('The video encoder failed.'));
      recorder.onstop = () => chunks.length ? resolve(new Blob(chunks, { type: recorder.mimeType })) : reject(new Error('The encoder produced no video.'));
      video.onerror = () => reject(new Error('Video playback failed during rendering.'));
      video.onended = () => recorder.stop();
      function draw() {
        picture.drawImage(video, 0, 0);
        frame = requestAnimationFrame(draw);
      }
      video.onplaying = () => {
        if (recorder.state !== 'inactive') return;
        try { recorder.start(1000); }
        catch (err) { reject(err); return; }
        const mediaStart = video.currentTime;
        const clockStart = audio.currentTime;
        scheduleOriginal(backing.gain, dubbedRanges(clips, takes), outside, mediaStart, clockStart);
        const musicLevel = audio.createGain();
        musicLevel.gain.value = originalLevel;
        musicLevel.connect(output);
        for (const segment of segments) {
          const offset = Math.max(0, mediaStart - segment.start);
          const duration = segment.end - segment.start - offset;
          if (duration <= 0) continue;
          const when = clockStart + Math.max(0, segment.start - mediaStart);
          for (const [buffer, gain] of [[segment.buffer, voice], [segment.instrumental, musicLevel]]) {
            if (!buffer) continue;
            const source = audio.createBufferSource();
            source.buffer = buffer;
            source.connect(gain);
            source.start(when, offset, duration);
          }
        }
        draw();
      };
      video.play().catch(reject);
    });
  } finally {
    cancelAnimationFrame(frame);
    if (recorder?.state === 'recording') recorder.stop();
    for (const track of stream?.getTracks() ?? []) track.stop();
    output.stream.getTracks().forEach(track => track.stop());
    video.onplaying = video.onended = video.onerror = video.onloadeddata = null;
    video.pause();
    video.removeAttribute('src');
    video.load();
    await audio.close();
  }
}
