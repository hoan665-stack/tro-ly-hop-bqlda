// Cài đặt của đơn vị. Khóa Gemini được mã hóa bằng một khóa AES không lấy ra được, giữ trong trình duyệt.
import { db } from './db.js';

export const LOAI_HOP_MAC_DINH = 'Họp giao ban\nHọp chuyên đề\nHọp xử lý công việc\nHội nghị\nHọp hội đồng\nHọp khác';
export const TU_DIEN_MAC_DINH = 'Ủy ban nhân dân\nHội đồng nhân dân\nnghị quyết\nquyết định\ntờ trình\ncông văn\nkế hoạch\nbáo cáo\nđề án\nngân sách\ngiải ngân\nthủ tục hành chính\ncải cách hành chính\nchuyển đổi số';
const MAC_DINH = {
  coQuanChuQuan: '', tenBan: '', kyHieu: 'BB', diaDiem: '', chuTri: '', chuTriChucVu: '', thuKy: '', thuKyChucVu: '',
  noiNhan: 'Các thành phần dự họp;\nLưu: VT, Hồ sơ.', thanhPhan: '', loaiHop: LOAI_HOP_MAC_DINH, tuDien: TU_DIEN_MAC_DINH,
  model: 'gemini-flash-latest', khongGuiRaNgoai: false, chuTrucTiep: true,
};

let cache = null;
export async function load() {
  if (!cache) cache = { ...MAC_DINH, ...((await db.kvGet('settings')) || {}) };
  return cache;
}
export async function save(patch) { cache = { ...(await load()), ...patch }; await db.kvSet('settings', cache); return cache; }
export function loaiHopList(s) { const l = (s.loaiHop || '').split('\n').map(x => x.trim()).filter(Boolean); return l.length ? l : LOAI_HOP_MAC_DINH.split('\n'); }
export function tuDien(s) { return (s.tuDien || '').split('\n').map(x => x.trim()).filter(Boolean).join(', '); }

async function aesKey() {
  let k = await db.kvGet('aes');
  if (!k) { k = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']); await db.kvSet('aes', k); }
  return k;
}
export async function setApiKey(v) {
  v = (v || '').trim();
  if (!v) { await db.kvSet('apikey', null); return; }
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const data = await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, await aesKey(), new TextEncoder().encode(v));
  await db.kvSet('apikey', { iv, data });
}
export async function getApiKey() {
  const e = await db.kvGet('apikey');
  if (!e) return '';
  try { return new TextDecoder().decode(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: e.iv }, await aesKey(), e.data)); } catch { return ''; }
}
export async function hasApiKey() { return !!(await db.kvGet('apikey')); }
