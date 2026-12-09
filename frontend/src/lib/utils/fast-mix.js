import { ALL_FORMATS, AudioBufferSink, AudioBufferSource, BlobSource, BufferTarget, EncodedPacketSink,
  EncodedVideoPacketSource, Input, Mp4OutputFormat, Output } from 'mediabunny';
import { db } from '$lib/db';
import { dubbedRanges, scheduleOriginal } from './mix-timeline';

const rate = 48000;

// Render bounded blocks so the decoded soundtrack never occupies the length of the movie.
async function mixAudio(input, writer, duration, clips, takes, voice, music, outside, signal) {
  const track = outside && await input.getPrimaryAudioTrack();
  const original = track ? new AudioBufferSink(track).buffers() : null;
  const ranges = dubbedRanges(clips, takes);
  const active = new Map();
  const length = Math.ceil(duration * rate);
  let packet = await original?.next();
  try {
    for (let frame = 0; frame < length; frame += 4 * rate) {
      signal.throwIfAborted();
      const count = Math.min(4 * rate, length - frame);
      const start = frame / rate, end = (frame + count) / rate;
      const audio = new OfflineAudioContext(2, count, rate);
      function play(buffer, when, until, destination) {
        const offset = Math.max(0, start - when);
        const seconds = Math.min(buffer.duration - offset, until - Math.max(start, when));
        if (seconds <= 0) return;
        const source = audio.createBufferSource();
        source.buffer = buffer;
        source.connect(destination);
        source.start(Math.max(0, when - start), offset, seconds);
      }
      const gain = level => {
        const node = audio.createGain();
        node.gain.value = level;
        node.connect(audio.destination);
        return node;
      };
      const backing = gain(0), dialogue = gain(voice), stems = gain(music);
      scheduleOriginal(backing.gain, ranges, outside, start);
      while (packet && !packet.done && packet.value.timestamp < end) {
        const {buffer, timestamp, duration} = packet.value;
        play(buffer, timestamp, Math.min(end, timestamp + duration), backing);
        if (timestamp + duration > end) break;
        signal.throwIfAborted();
        packet = await original.next();
      }
      for (const clip of clips) {
        if (!takes[clip.id] || clip.startTime >= end || clip.endTime <= start) continue;
        if (!active.has(clip.id)) {
          const stem = music && await db.getTrack(clip.id, 'instrumental');
          const decode = async blob => blob && await audio.decodeAudioData(await blob.arrayBuffer());
          active.set(clip.id, await Promise.all([decode(takes[clip.id].blob), decode(stem?.blob)]));
        }
        const [take, stem] = active.get(clip.id);
        play(take, clip.startTime, clip.endTime, dialogue);
        if (stem) play(stem, clip.startTime, clip.endTime, stems);
        if (clip.endTime <= end) active.delete(clip.id);
      }
      await writer.add(await audio.startRendering());
    }
  } finally { await original?.return(); }
}

export async function fastMix(blob, clips, takes, voice, music, outside, signal) {
  const input = new Input({ formats: ALL_FORMATS, source: new BlobSource(blob) });
  const output = new Output({ format: new Mp4OutputFormat(), target: new BufferTarget() });
  const job = new AbortController();
  const abort = () => job.abort();
  signal.throwIfAborted();
  signal.addEventListener('abort', abort);
  try {
    const track = await input.getPrimaryVideoTrack();
    const codec = await track?.getCodec();
    if (!output.format.getSupportedVideoCodecs().includes(codec)) throw new Error('Video requires transcoding.');
    const video = new EncodedVideoPacketSource(codec);
    output.addVideoTrack(video, {rotation: await track.getRotation()});
    const audio = new AudioBufferSource({codec: 'aac', bitrate: 160000});
    output.addAudioTrack(audio);
    const duration = await input.computeDuration();
    if (!Number.isFinite(duration) || duration <= 0) throw new Error('Invalid video duration.');
    async function copyVideo() {
      let metadata = {decoderConfig: await track.getDecoderConfig()};
      for await (const packet of new EncodedPacketSink(track).packets()) {
        job.signal.throwIfAborted();
        await video.add(packet, metadata);
        metadata = undefined;
      }
      video.close();
    }
    await output.start();
    await Promise.all([copyVideo(), mixAudio(input, audio, duration, clips, takes, voice, music, outside, job.signal).then(() => audio.close())]);
    await output.finalize();
    signal.throwIfAborted();
    return new Blob([output.target.buffer], {type: 'video/mp4'});
  } finally {
    signal.removeEventListener('abort', abort);
    job.abort();
    if (output.state === 'started') await output.cancel();
    input.dispose();
  }
}
