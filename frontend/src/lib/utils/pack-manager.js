/**
 * Pack manager utilities
 * High-level operations for managing dubbing packs
 */
import { db } from '$lib/db';
import { apiClient } from '$lib/api/client';

/**
 * Create a new pack from a video file
 */
export async function createPackFromVideo(videoFile, title, metadata = {}) {
  // Create pack record
  const pack = await db.createPack({
    title: title || videoFile.name.replace(/\.[^/.]+$/, ''),
    thumbnailUrl: null
  });

  // Save video to IndexedDB
  await db.saveVideo(pack.id, videoFile, {
    fileName: videoFile.name,
    ...metadata
  });

  return pack;
}

/**
 * Generate thumbnail from video
 */
export async function generateThumbnail(videoBlob, timeInSeconds = 1) {
  return new Promise((resolve, reject) => {
    const video = document.createElement('video');
    const canvas = document.createElement('canvas');
    const ctx = canvas.getContext('2d');

    video.addEventListener('loadedmetadata', () => {
      canvas.width = video.videoWidth;
      canvas.height = video.videoHeight;
      video.currentTime = timeInSeconds;
    });

    video.addEventListener('seeked', () => {
      ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
      canvas.toBlob((blob) => {
        URL.revokeObjectURL(video.src);
        resolve(URL.createObjectURL(blob));
      }, 'image/jpeg', 0.8);
    });

    video.addEventListener('error', (e) => {
      URL.revokeObjectURL(video.src);
      reject(e);
    });

    video.src = URL.createObjectURL(videoBlob);
  });
}

/**
 * Update pack thumbnail
 */
export async function updatePackThumbnail(packId, thumbnailUrl) {
  return db.updatePack(packId, { thumbnailUrl });
}

/**
 * Process video for dubbing (extract clips/lines)
 */
export function processVideoForDubbing(packId, clips, expectedVersion) {
  return db.savePackClips(packId, clips, expectedVersion);
}

/**
 * Separate vocals from a clip using the backend API
 */
export async function separateVocals(packId, clipId, model = 'htdemucs', mode = 'server') {
  const clip = await db.getClip(clipId);
  const video = await db.getVideo(packId);
  if (!clip || clip.packId !== packId || !video?.blob) throw new Error('Clip or video missing.');
  // decodeAudioData resamples to the context rate. Render just the selected range in stereo.
  const context = new OfflineAudioContext(2, 1, 44100);
  const decoded = await context.decodeAudioData(await video.blob.arrayBuffer());
  const start = Math.round(clip.startTime * 44100);
  const end = Math.min(decoded.length, Math.round(clip.endTime * 44100));
  if (!(start >= 0 && end > start)) throw new Error('This clip has an invalid time range.');
  const segment = new OfflineAudioContext(2, end - start, 44100);
  const source = segment.createBufferSource();
  source.buffer = decoded;
  source.connect(segment.destination);
  source.start(0, start / 44100);
  const audio = audioBufferToBlob(await segment.startRendering());
  const tracks = await apiClient.separateAudio(audio, model, mode);
  await db.saveSeparatedTracks(clip, tracks);
  return tracks;
}

/**
 * Convert AudioBuffer to Blob
 */
function audioBufferToBlob(audioBuffer) {
  const length = audioBuffer.length * audioBuffer.numberOfChannels * 2;
  const buffer = new ArrayBuffer(44 + length);
  const view = new DataView(buffer);
  const channels = audioBuffer.numberOfChannels;
  const sampleRate = audioBuffer.sampleRate;

  // Write WAV header
  writeString(view, 0, 'RIFF');
  view.setUint32(4, 36 + length, true);
  writeString(view, 8, 'WAVE');
  writeString(view, 12, 'fmt ');
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, channels, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, sampleRate * channels * 2, true);
  view.setUint16(32, channels * 2, true);
  view.setUint16(34, 16, true);
  writeString(view, 36, 'data');
  view.setUint32(40, length, true);

  // Write audio data
  const offset = 44;
  const channelData = [];
  for (let i = 0; i < channels; i++) {
    channelData.push(audioBuffer.getChannelData(i));
  }

  let pos = 0;
  for (let i = 0; i < audioBuffer.length; i++) {
    for (let channel = 0; channel < channels; channel++) {
      const sample = Math.max(-1, Math.min(1, channelData[channel][i]));
      view.setInt16(offset + pos, sample < 0 ? sample * 0x8000 : sample * 0x7FFF, true);
      pos += 2;
    }
  }

  return new Blob([buffer], { type: 'audio/wav' });
}

function writeString(view, offset, string) {
  for (let i = 0; i < string.length; i++) {
    view.setUint8(offset + i, string.charCodeAt(i));
  }
}

/**
 * Delete a pack and all associated data
 */
export async function deletePack(packId) {
  return db.deletePack(packId);
}

/**
 * Export pack for sharing
 */
export async function exportPack(packId) {
  const pack = await db.getPack(packId);
  const clips = await db.getClipsByPack(packId);
  const recordings = await db.getRecordingsByPack(packId);

  // Convert blobs to base64 for JSON export
  const recordingsData = await Promise.all(
    recordings.map(async (rec) => ({
      ...rec,
      blob: await blobToBase64(rec.blob)
    }))
  );

  return {
    pack,
    clips,
    recordings: recordingsData
  };
}

async function blobToBase64(blob) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onloadend = () => resolve(reader.result);
    reader.onerror = reject;
    reader.readAsDataURL(blob);
  });
}
