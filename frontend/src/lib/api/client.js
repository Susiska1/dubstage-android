const pending = new Map();
function nativeRequest(method, base, id = '', model = '') {
  const token = crypto.randomUUID();
  window.dubStageDemucsResult = (key, error, json) => {
    const request = pending.get(key);
    if (!request) return;
    pending.delete(key);
    if (error) request.reject(new Error(error));
    else {
      try { request.resolve(JSON.parse(json)); } catch (err) { request.reject(err); }
    }
  };
  return new Promise((resolve, reject) => {
    pending.set(token, { resolve, reject });
    window.DubStageDemucs.request(token, method, base, id, model);
  });
}

async function checked(response) {
  if (!response.ok) {
    const detail = (await response.json().catch(() => ({}))).detail;
    throw new Error(detail || `Demucs HTTP ${response.status}`);
  }
  return response;
}

export function serverAddress(value) {
  const url = new URL(value.trim());
  if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password || url.search || url.hash) throw new Error('Enter an HTTP or HTTPS server address.');
  return url.href.replace(/\/+$/, '');
}

export class ApiClient {
  constructor(baseUrl = 'http://localhost:8000') { this.baseUrl = baseUrl; }
  setBaseUrl(url) { this.baseUrl = url; }
  async json(path) {
    const base = serverAddress(this.baseUrl);
    if (window.DubStageDemucs) return nativeRequest(path, base);
    const response = await checked(await fetch(`${base}/api/${path}`, {signal: AbortSignal.timeout(10000)}));
    return response.json();
  }
  async checkHealth() {
    try { return (await this.json('health')).demucs_available === true; }
    catch { return false; }
  }
  async getModels() { return (await this.json('models')).models; }
  async separateAudio(blob, model = 'htdemucs', mode = 'server') {
    const base = mode === 'local' ? '' : serverAddress(this.baseUrl);
    const bridge = window.DubStageDemucs;
    let id;
    try {
      let urls;
      if (bridge) {
        if (mode === 'local' && bridge.pluginStatus() !== 'ready') throw new Error('Open Settings to install the plugin and download the model.');
        id = bridge.begin();
        if (!id) throw new Error('Cannot create temporary audio file.');
        for (let offset = 0; offset < blob.size; offset += 49152) {
          const bytes = new Uint8Array(await blob.slice(offset, offset + 49152).arrayBuffer());
          if (!bridge.append(id, btoa(String.fromCharCode(...bytes)))) throw new Error('Cannot write temporary audio file.');
        }
        await nativeRequest(mode === 'local' ? 'local' : 'remote', base, id, model);
        urls = Object.fromEntries(['vocals','instrumental'].map(name => [name, `/demucs-result/${id}/${name}`]));
      } else {
        if (mode === 'local') throw new Error('The local plugin requires the Android app.');
        const form = new FormData();
        form.append('file', blob, 'clip.wav'); form.append('model', model); form.append('output_format', 'wav');
        const response = await checked(await fetch(`${base}/api/separate`, {method: 'POST', body: form}));
        urls = (await response.json()).stems;
      }
      const tracks = {};
      for (const name of ['vocals','instrumental']) {
        if (!urls?.[name]) throw new Error('Missing audio stem.');
        const url = new URL(urls[name], bridge ? location.origin : base + '/');
        if (url.origin !== (bridge ? location.origin : new URL(base).origin)) throw new Error('Invalid stem URL.');
        const response = await checked(await fetch(url));
        const audio = await response.blob();
        if (audio.size <= 44 || await audio.slice(0,4).text() !== 'RIFF') throw new Error('Invalid WAV stem.');
        tracks[name] = audio;
      }
      return tracks;
    } finally { if (id) bridge.release(id); }
  }
}
export const apiClient = new ApiClient();
