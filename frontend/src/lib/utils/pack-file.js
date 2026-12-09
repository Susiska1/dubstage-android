import { db } from '$lib/db';

// DSPK v1: signature, little-endian JSON byte count, UTF-8 manifest, raw media in manifest order.
const signature = 'DSPK0001';
const headerSize = 12;
const maxManifest = 16 * 1024 * 1024;
const invalid = () => new Error('Invalid or incomplete pack file.');

export async function exportPackFile(id) {
  const {pack, video, clips, recordings, tracks} = await db.packContents(id);
  if (!pack || !video?.blob) throw new Error('Pack or video missing.');
  const payload = [];
  function media({blob, ...record}) {
    if (!(blob instanceof Blob) || !blob.size) throw invalid();
    payload.push(blob);
    return {...record, size: blob.size, mimeType: blob.type};
  }
  const manifest = {pack, video: media(video), clips, recordings: recordings.map(media), tracks: tracks.map(media)};
  const json = new TextEncoder().encode(JSON.stringify(manifest));
  if (json.length > maxManifest) throw new Error('Pack metadata too large.');
  const header = new Uint8Array(headerSize);
  header.set(new TextEncoder().encode(signature));
  new DataView(header.buffer).setUint32(8, json.length, true);
  return new Blob([header, json, ...payload], {type: 'application/octet-stream'});
}

export async function importPackFile(file) {
  const header = await file.slice(0, headerSize).arrayBuffer();
  if (header.byteLength !== headerSize || new TextDecoder().decode(header.slice(0, 8)) !== signature) throw invalid();
  const length = new DataView(header).getUint32(8, true);
  let offset = headerSize + length;
  if (length > maxManifest || offset > file.size) throw invalid();
  let data;
  try { data = JSON.parse(await file.slice(headerSize, offset).text()); } catch { throw invalid(); }
  if (!data?.pack || typeof data.pack.title !== 'string' || !data.pack.title.trim() || !Number.isFinite(data.pack.createdAt) || !data.video ||
      ![data.clips, data.recordings, data.tracks].every(Array.isArray)) throw invalid();
  const packId = crypto.randomUUID(), ids = new Map();
  const clips = data.clips.map(clip => {
    if (!clip || typeof clip.id !== 'string' || ids.has(clip.id) || !Number.isInteger(clip.order) ||
        !Number.isFinite(clip.startTime) || !Number.isFinite(clip.endTime) || clip.startTime < 0 || clip.endTime <= clip.startTime) throw invalid();
    const id = crypto.randomUUID(); ids.set(clip.id, id);
    return {...clip, id, packId};
  });
  function media(record) {
    if (!Number.isSafeInteger(record?.size) || record.size <= 0 || record.size > file.size - offset || typeof record.mimeType !== 'string') throw invalid();
    const blob = file.slice(offset, offset + record.size, record.mimeType);
    offset += record.size;
    return {...record, blob, packId};
  }
  const video = {...media(data.video), id: packId};
  function child(record) {
    const clipId = ids.get(record?.clipId);
    if (!clipId) throw invalid();
    return {...media(record), clipId};
  }
  const recordings = data.recordings.map(r => ({...child(r), id: crypto.randomUUID()}));
  const tracks = data.tracks.map(record => {
    if (!['vocals', 'instrumental'].includes(record?.type)) throw invalid();
    const track = child(record);
    return {...track, id: `track-${track.type}-${track.clipId}`};
  });
  if (offset !== file.size) throw invalid();
  const thumbnailUrl = typeof data.pack.thumbnailUrl === 'string' && data.pack.thumbnailUrl.startsWith('data:image/') ? data.pack.thumbnailUrl : null;
  const pack = {...data.pack, id: packId, thumbnailUrl, lineCount: clips.length,
    duration: Math.round(clips.reduce((total, clip) => total + clip.endTime - clip.startTime, 0)), updatedAt: Date.now()};
  return db.insertPackContents({pack, video, clips, recordings, tracks});
}

function documentPicker(save, filename = '') {
  return new Promise((resolve, reject) => {
    window.dubStagePackDocument = (token, error) => {
      delete window.dubStagePackDocument;
      if (error) reject(new Error(error)); else resolve(token);
    };
    window.DubStagePackFiles.pick(save, filename);
  });
}

export async function chooseArchive() {
  const token = await documentPicker(false);
  if (!token) return null;
  try {
    const response = await fetch(`/pack-document/${token}`);
    if (!response.ok) throw invalid();
    return await response.blob();
  } finally { window.DubStagePackFiles.finish(token); }
}

export function saveArchive(blob, title) {
  return saveDocument(blob, title, 'dubpack');
}

export async function saveDocument(blob, title, extension) {
  const filename = (title.replace(/[\\/:*?"<>|]/g, '_').slice(0, 100) || 'DubStage') + '.' + extension;
  const bridge = window.DubStagePackFiles;
  if (!bridge) {
    const link = document.createElement('a');
    link.download = filename; link.href = URL.createObjectURL(blob); link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 60000);
    return true;
  }
  const token = await documentPicker(true, filename);
  if (!token) return false;
  let complete;
  try {
    for (let offset = 0; offset < blob.size; offset += 49152) {
      const part = new Uint8Array(await blob.slice(offset, offset + 49152).arrayBuffer());
      if (!bridge.write(token, btoa(String.fromCharCode(...part)))) throw new Error('Could not save file.');
    }
  } finally { complete = bridge.finish(token); }
  if (!complete) throw new Error('Could not save file.');
  return true;
}
