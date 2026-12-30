// Tách thông tin biên bản ngay trên máy (chế độ Không gửi ra ngoài): đầu buổi giới thiệu thành phần và chủ trì, cuối buổi chủ trì kết luận.
const GIOI_THIEU = ['thành phần', 'tham dự', 'giới thiệu', 'chủ trì', 'đại biểu', 'đại diện', 'thư ký', 'có mặt'];
const GIAO_VIEC = ['giao', 'đề nghị', 'yêu cầu', 'thống nhất', 'hoàn thành', 'chịu trách nhiệm', 'khẩn trương', 'trước ngày', 'chậm nhất', 'báo cáo', 'tham mưu', 'phối hợp'];
const DONG_TU = 'chủ trì|thực hiện|khẩn trương|hoàn thành|tham mưu|rà soát|báo cáo|phối hợp|lập|kiểm tra|có trách nhiệm|chuẩn bị|tổng hợp|làm việc|gửi|trình';
const CHUC_DANH = new Set(['phó', 'chủ', 'giám', 'trưởng', 'bí', 'thứ', 'tổng', 'chánh', 'kế', 'ủy', 'uỷ', 'đại', 'thường', 'vụ', 'cục', 'sở', 'phòng', 'ban', 'người']);
const has = (t, k) => t.toLowerCase().includes(k);
const hoa = s => s.trim().split(/\s+/).filter((w, i, a) => true).reduce((acc, w) => { if (acc.stop || CHUC_DANH.has(w.toLowerCase())) { acc.stop = true; return acc; } acc.w.push(w.charAt(0).toUpperCase() + w.slice(1)); return acc; }, { w: [], stop: false }).w.join(' ');

function chuTri(t) {
  for (const re of [/(?:đồng chí|ông|bà)\s+((?:[\p{L}]+\s+){1,3}[\p{L}]+)[^.]{0,60}?chủ trì/iu, /chủ trì(?: cuộc họp| hội nghị)?\s*(?:là|:)?\s*(?:đồng chí|ông|bà)\s+((?:[\p{L}]+\s+){1,3}[\p{L}]+)/iu]) {
    const m = re.exec(t); if (m) { const n = hoa(m[1]); if (n.includes(' ')) return n; }
  }
  return null;
}
function thucHien(t) {
  const m = new RegExp(`(?:giao(?: cho)?|đề nghị|yêu cầu)\\s+([^,.;:]{2,60}?)(?=\\s+(?:${DONG_TU})(?=\\s|$|[,.;:])|[,.;:]|$)`, 'iu').exec(t);
  if (!m) return null; const s = m[1].trim().split(/\s+/).slice(0, 8).join(' '); return s.length >= 2 ? s.charAt(0).toUpperCase() + s.slice(1) : null;
}
function phoiHop(t) { const m = new RegExp(`phối hợp(?: với)?\\s+([^,.;:]{2,60}?)(?=\\s+(?:${DONG_TU}|trước|chậm nhất|trong)(?=\\s|$|[,.;:])|[,.;:]|$)`, 'iu').exec(t); return m ? m[1].trim().split(/\s+/).slice(0, 8).join(' ') : null; }
function han(t, hop) {
  const m = /(?:trước|chậm nhất|hạn|trong)\s*(?:ngày)?\s*(\d{1,2})\s*(?:\/|-|tháng)\s*(\d{1,2})(?:\s*(?:\/|-|năm)\s*(\d{4}))?/iu.exec(t);
  if (!m) return null; const d = +m[1], mo = +m[2]; if (d < 1 || d > 31 || mo < 1 || mo > 12) return null;
  let y = m[3] ? +m[3] : hop.getFullYear(); if (!m[3] && mo < hop.getMonth() + 1) y++;
  return `${y}-${String(mo).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
}

export function extract(m) {
  const segs = m.segments || [];
  const dur = Math.max(m.durationSec || 0, segs.length ? segs[segs.length - 1].end : 0);
  const out = {};
  const dauBuoi = Math.max(300, dur * 0.15);
  const gt = segs.filter(s => s.start <= dauBuoi && GIOI_THIEU.some(k => has(s.text, k)));
  out.thanh_phan = gt.map(s => ({ don_vi: s.text.trim().replace(/\.+$/, ''), nguoi: [] }));
  const ct = chuTri(gt.map(s => s.text).join(' ')); if (ct) out.chu_tri = { ten: ct, chuc_vu: '' };
  let iKl = -1; segs.forEach((s, i) => { if (s.start >= dur * 0.5 && has(s.text, 'kết luận')) iKl = i; });
  const cuoi = iKl >= 0 ? segs.slice(iKl) : segs.filter(s => s.start >= dur * 0.75);
  const chon = new Map();
  cuoi.filter(s => GIAO_VIEC.some(k => has(s.text, k))).forEach(s => chon.set(s.text.trim(), s));
  segs.filter(s => s.mark === 'KET_LUAN' || s.mark === 'GIAO_VIEC').forEach(s => chon.set(s.text.trim(), s));
  const hop = new Date(m.createdAt);
  out.ket_luan = [...chon.values()].sort((a, b) => a.start - b.start).map(s => {
    const t = s.text.trim().replace(/\.+$/, '');
    return { noi_dung: t, thuc_hien: thucHien(t) || '?', phoi_hop: phoiHop(t) || '', han: han(t, hop) || '?', ho_so: '' };
  });
  out.thao_luan = segs.filter(s => s.mark === 'GHI_CHU').map(s => ({ van_de: s.text.trim(), y_kien: [] }));
  out.canh_bao = [];
  if (!gt.length) out.canh_bao.push('Không tìm thấy phần giới thiệu thành phần ở đầu buổi họp, thư ký điền tay.');
  if (!chon.size) out.canh_bao.push('Không tìm thấy phần kết luận của chủ trì, thư ký điền tay hoặc đánh dấu Kết luận khi họp.');
  return out;
}
