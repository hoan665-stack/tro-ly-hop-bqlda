// Lưu mọi thứ ngay trên máy (IndexedDB): cuộc họp, đoạn ghi âm, biên bản, cài đặt.
const DB_NAME = 'tro-ly-hop', DB_VER = 1;
let dbp;
function open() {
  if (dbp) return dbp;
  dbp = new Promise((res, rej) => {
    const r = indexedDB.open(DB_NAME, DB_VER);
    r.onupgradeneeded = () => {
      const d = r.result;
      if (!d.objectStoreNames.contains('meetings')) d.createObjectStore('meetings', { keyPath: 'id' });
      if (!d.objectStoreNames.contains('chunks')) { const s = d.createObjectStore('chunks', { keyPath: ['mid', 'seq'] }); s.createIndex('mid', 'mid'); }
      if (!d.objectStoreNames.contains('minutes')) d.createObjectStore('minutes', { keyPath: 'id' });
      if (!d.objectStoreNames.contains('kv')) d.createObjectStore('kv');
    };
    r.onsuccess = () => res(r.result);
    r.onerror = () => rej(r.error);
  });
  return dbp;
}
function req(r) { return new Promise((res, rej) => { r.onsuccess = () => res(r.result); r.onerror = () => rej(r.error); }); }
async function store(name, mode = 'readonly') { return (await open()).transaction(name, mode).objectStore(name); }

export const db = {
  async allMeetings() { return (await req((await store('meetings')).getAll())).sort((a, b) => b.createdAt - a.createdAt); },
  async getMeeting(id) { return req((await store('meetings')).get(id)); },
  async putMeeting(m) { return req((await store('meetings', 'readwrite')).put(m)); },
  async putChunk(mid, seq, blob) { return req((await store('chunks', 'readwrite')).put({ mid, seq, blob })); },
  async audioBlob(mid, type = 'audio/mpeg') {
    const all = await req((await store('chunks')).index('mid').getAll(mid));
    if (!all.length) return null;
    all.sort((a, b) => a.seq - b.seq);
    return new Blob(all.map(c => c.blob), { type: all[0].blob.type || type });
  },
  async audioSize(mid) {
    const all = await req((await store('chunks')).index('mid').getAll(mid));
    return all.reduce((s, c) => s + c.blob.size, 0);
  },
  async deleteAudio(mid) {
    const s = await store('chunks', 'readwrite');
    const keys = await req(s.index('mid').getAllKeys(mid));
    await Promise.all(keys.map(k => req(s.delete(k))));
  },
  async getMinutes(id) { return req((await store('minutes')).get(id)); },
  async putMinutes(m) { return req((await store('minutes', 'readwrite')).put(m)); },
  async deleteMeeting(id) {
    await this.deleteAudio(id);
    await req((await store('minutes', 'readwrite')).delete(id));
    await req((await store('meetings', 'readwrite')).delete(id));
  },
  async kvGet(k) { return req((await store('kv')).get(k)); },
  async kvSet(k, v) { return req((await store('kv', 'readwrite')).put(v, k)); },
};

// Xin trình duyệt giữ dữ liệu lâu dài (Safari có thể tự xóa dữ liệu web lâu không dùng)
export async function persist() { try { if (navigator.storage?.persist) return await navigator.storage.persist(); } catch { } return false; }
