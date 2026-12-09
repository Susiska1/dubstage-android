/**
 * IndexedDB wrapper for DubStage
 * Stores packs, videos, recordings, and separated audio tracks
 */

const DB_NAME = 'dubstage';
const DB_VERSION = 1;

class DubStageDB {
  constructor() {
    this.db = null;
    this.initPromise = null;
  }

  /**
   * Initialize the database
   */
  async init() {
    if (this.db) return this.db;
    if (this.initPromise) return this.initPromise;

    this.initPromise = new Promise((resolve, reject) => {
      const request = indexedDB.open(DB_NAME, DB_VERSION);

      request.onerror = () => {
        reject(new Error('Failed to open database'));
      };

      request.onsuccess = () => {
        this.db = request.result;
        resolve(this.db);
      };

      request.onupgradeneeded = (event) => {
        const db = event.target.result;

        // Packs store
        if (!db.objectStoreNames.contains('packs')) {
          const packStore = db.createObjectStore('packs', { keyPath: 'id' });
          packStore.createIndex('createdAt', 'createdAt', { unique: false });
          packStore.createIndex('title', 'title', { unique: false });
        }

        // Videos store
        if (!db.objectStoreNames.contains('videos')) {
          const videoStore = db.createObjectStore('videos', { keyPath: 'id' });
          videoStore.createIndex('packId', 'packId', { unique: false });
        }

        // Clips/Lines store
        if (!db.objectStoreNames.contains('clips')) {
          const clipStore = db.createObjectStore('clips', { keyPath: 'id' });
          clipStore.createIndex('packId', 'packId', { unique: false });
          clipStore.createIndex('order', 'order', { unique: false });
        }

        // Recordings store
        if (!db.objectStoreNames.contains('recordings')) {
          const recordingStore = db.createObjectStore('recordings', { keyPath: 'id' });
          recordingStore.createIndex('clipId', 'clipId', { unique: false });
          recordingStore.createIndex('packId', 'packId', { unique: false });
          recordingStore.createIndex('createdAt', 'createdAt', { unique: false });
        }

        // Separated audio tracks store (vocals, instrumental)
        if (!db.objectStoreNames.contains('tracks')) {
          const trackStore = db.createObjectStore('tracks', { keyPath: 'id' });
          trackStore.createIndex('clipId', 'clipId', { unique: false });
          trackStore.createIndex('type', 'type', { unique: false });
        }
      };
    });

    return this.initPromise;
  }

  /**
   * Generic get operation
   */
  async get(storeName, id) {
    await this.init();
    return new Promise((resolve, reject) => {
      const transaction = this.db.transaction([storeName], 'readonly');
      const store = transaction.objectStore(storeName);
      const request = store.get(id);

      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
  }

  /**
   * Generic getAll operation
   */
  async getAll(storeName, indexName = null, query = null) {
    await this.init();
    return new Promise((resolve, reject) => {
      const transaction = this.db.transaction([storeName], 'readonly');
      const store = transaction.objectStore(storeName);
      const source = indexName ? store.index(indexName) : store;
      const request = query ? source.getAll(query) : source.getAll();

      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
  }

  /**
   * Generic put operation
   */
  async put(storeName, data) {
    await this.init();
    return new Promise((resolve, reject) => {
      const transaction = this.db.transaction([storeName], 'readwrite');
      const store = transaction.objectStore(storeName);
      const request = store.put(data);

      transaction.oncomplete = () => resolve(request.result);
      transaction.onabort = () => reject(transaction.error || new Error('Save aborted'));
    });
  }

  /**
   * Generic delete operation
   */
  async delete(storeName, id) {
    await this.init();
    return new Promise((resolve, reject) => {
      const transaction = this.db.transaction([storeName], 'readwrite');
      const store = transaction.objectStore(storeName);
      const request = store.delete(id);

      request.onsuccess = () => resolve();
      request.onerror = () => reject(request.error);
    });
  }

  // Pack operations
  async createPack(pack) {
    const packData = {
      id: `pack-${Date.now()}-${Math.random().toString(36).substr(2, 9)}`,
      title: pack.title,
      thumbnailUrl: pack.thumbnailUrl || null,
      createdAt: Date.now(),
      updatedAt: Date.now(),
      lineCount: 0,
      duration: 0,
    };
    await this.put('packs', packData);
    return packData;
  }

  async getPack(id) {
    return this.get('packs', id);
  }

  async getAllPacks() {
    const packs = await this.getAll('packs', 'createdAt');
    return packs.sort((a, b) => b.createdAt - a.createdAt);
  }

  async updatePack(id, updates) {
    const pack = await this.getPack(id);
    if (!pack) throw new Error('Pack not found');

    const updated = {
      ...pack,
      ...updates,
      updatedAt: Date.now()
    };
    await this.put('packs', updated);
    return updated;
  }

  async packContents(id, remove = false) {
    await this.init();
    return new Promise((resolve, reject) => {
      const tx = this.db.transaction(['packs', 'videos', 'clips', 'recordings', 'tracks'], remove ? 'readwrite' : 'readonly');
      const contents = { tracks: [] };
      tx.onabort = () => reject(tx.error || new Error('Pack operation interrupted.'));
      tx.oncomplete = () => resolve(contents);
      for (const [store, field] of [['packs', 'pack'], ['videos', 'video']]) {
        const table = tx.objectStore(store);
        table.get(id).onsuccess = e => { contents[field] = e.target.result; };
        if (remove) table.delete(id);
      }
      for (const store of ['recordings', 'clips']) {
        const table = tx.objectStore(store);
        table.index('packId').getAll(id).onsuccess = ({target}) => {
          contents[store] = target.result;
          for (const item of target.result) {
            if (remove) table.delete(item.id);
            if (store !== 'clips') continue;
            const tracks = tx.objectStore('tracks');
            tracks.index('clipId').getAll(item.id).onsuccess = ({target}) => {
              for (const track of target.result) {
                contents.tracks.push(track);
                if (remove) tracks.delete(track.id);
              }
            };
          }
        };
      }
    });
  }

  async deletePack(id) {
    await this.packContents(id, true);
  }

  async insertPackContents({pack, video, clips, recordings, tracks}) {
    await this.init();
    return new Promise((resolve, reject) => {
      const tx = this.db.transaction(['packs', 'videos', 'clips', 'recordings', 'tracks'], 'readwrite');
      tx.oncomplete = () => resolve(pack);
      tx.onabort = () => reject(tx.error || new Error('Import interrupted.'));
      try {
        for (const [store, rows] of Object.entries({packs: [pack], videos: [video], clips, recordings, tracks})) {
          for (const row of rows) tx.objectStore(store).add(row);
        }
      } catch (err) { tx.abort(); reject(err); }
    });
  }

  // Video operations
  async saveVideo(packId, videoBlob, metadata = {}) {
    const videoData = {
      id: packId,
      packId,
      blob: videoBlob,
      type: videoBlob.type,
      size: videoBlob.size,
      metadata,
      createdAt: Date.now()
    };
    await this.put('videos', videoData);
    return videoData;
  }

  async getVideo(packId) {
    return this.get('videos', packId);
  }

  // Clip operations
  async createClip(clip) {
    const clipData = {
      id: `clip-${Date.now()}-${Math.random().toString(36).substr(2, 9)}`,
      packId: clip.packId,
      order: clip.order,
      startTime: clip.startTime,
      endTime: clip.endTime,
      originalText: clip.originalText || '',
      translatedText: clip.translatedText || '',
      speakerName: clip.speakerName || '',
      createdAt: Date.now()
    };
    await this.put('clips', clipData);
    return clipData;
  }

  async savePackClips(packId, clips, expectedVersion) {
    await this.init();
    return new Promise((resolve, reject) => {
      const tx = this.db.transaction(['packs', 'clips', 'recordings', 'tracks'], 'readwrite');
      const packs = tx.objectStore('packs');
      const store = tx.objectStore('clips');
      const saved = clips.map((clip, order) => ({...clip, order, packId,
        id: clip.id || crypto.randomUUID(), createdAt: clip.createdAt || Date.now()}));
      let failure;
      tx.oncomplete = () => resolve(saved);
      tx.onabort = () => reject(failure || tx.error || new Error('Could not save clips.'));
      packs.get(packId).onsuccess = ({target}) => {
        const pack = target.result;
        if (!pack || (expectedVersion != null && pack.updatedAt !== expectedVersion)) {
          failure = new Error('This pack changed. Reopen it before editing.');
          tx.abort();
          return;
        }
        const kept = new Set(saved.map(clip => clip.id));
        store.index('packId').getAllKeys(packId).onsuccess = ({target}) => {
          for (const id of target.result) {
            if (kept.has(id)) continue;
            store.delete(id);
            for (const name of ['recordings', 'tracks']) {
              const children = tx.objectStore(name);
              children.index('clipId').getAllKeys(id).onsuccess = ({target}) => {
                for (const key of target.result) children.delete(key);
              };
            }
          }
          for (const clip of saved) store.put(clip);
          const duration = saved.reduce((sum, clip) => sum + clip.endTime - clip.startTime, 0);
          packs.put({...pack, duration: Math.round(duration), lineCount: saved.length,
            updatedAt: Math.max(Date.now(), pack.updatedAt + 1)});
        };
      };
    });
  }

  async getClip(id) {
    return this.get('clips', id);
  }

  async getClipsByPack(packId) {
    const clips = await this.getAll('clips', 'packId', packId);
    return clips.sort((a, b) => a.order - b.order);
  }

  async updateClip(id, updates) {
    const clip = await this.getClip(id);
    if (!clip) throw new Error('Clip not found');

    const updated = { ...clip, ...updates };
    await this.put('clips', updated);
    return updated;
  }

  async deleteClip(id) {
    const recordings = await this.getAll('recordings', 'clipId', id);
    for (const recording of recordings) {
      await this.delete('recordings', recording.id);
    }

    const tracks = await this.getAll('tracks', 'clipId', id);
    for (const track of tracks) {
      await this.delete('tracks', track.id);
    }

    await this.delete('clips', id);
  }

  // Recording operations
  async saveRecording(recording) {
    const recordingData = {
      id: recording.id ?? `rec-${Date.now()}-${Math.random().toString(36).substr(2, 9)}`,
      clipId: recording.clipId,
      packId: recording.packId,
      blob: recording.blob,
      type: recording.blob.type,
      size: recording.blob.size,
      duration: recording.duration,
      createdAt: Date.now()
    };
    await this.put('recordings', recordingData);
    return recordingData;
  }

  async getRecording(id) {
    return this.get('recordings', id);
  }

  async getRecordingsByClip(clipId) {
    return this.getAll('recordings', 'clipId', clipId);
  }

  async getRecordingsByPack(packId) {
    return this.getAll('recordings', 'packId', packId);
  }

  async deleteRecording(id) {
    await this.delete('recordings', id);
  }

  // Separated track operations
  async saveSeparatedTracks(clip, tracks) {
    await this.init();
    return new Promise((resolve, reject) => {
      const tx = this.db.transaction(['clips', 'tracks'], 'readwrite');
      tx.oncomplete = resolve;
      tx.onabort = () => reject(tx.error || new Error('Clip changed during separation.'));
      tx.objectStore('clips').get(clip.id).onsuccess = ({target}) => {
        const current = target.result;
        if (!current || current.packId !== clip.packId || current.startTime !== clip.startTime || current.endTime !== clip.endTime) {
          tx.abort(); return;
        }
        for (const [type, blob] of Object.entries(tracks)) {
          tx.objectStore('tracks').put({id: `track-${type}-${clip.id}`, clipId: clip.id, type, blob,
            startTime: clip.startTime, endTime: clip.endTime, mimeType: blob.type, size: blob.size, createdAt: Date.now()});
        }
      };
    });
  }

  async saveTrack(track) {
    const trackData = {
      id: `track-${track.type}-${track.clipId}`,
      clipId: track.clipId,
      type: track.type, // 'vocals' or 'instrumental'
      blob: track.blob,
      mimeType: track.blob.type,
      size: track.blob.size,
      createdAt: Date.now()
    };
    await this.put('tracks', trackData);
    return trackData;
  }

  async getTrack(clipId, type) {
    const track = await this.get('tracks', `track-${type}-${clipId}`);
    if (!track || track.startTime == null) return track;
    const clip = await this.getClip(clipId);
    return clip && clip.startTime === track.startTime && clip.endTime === track.endTime ? track : null;
  }

  async getTracksByClip(clipId) {
    return this.getAll('tracks', 'clipId', clipId);
  }

  async deleteTrack(id) {
    await this.delete('tracks', id);
  }
}

// Export singleton instance
export const db = new DubStageDB();
