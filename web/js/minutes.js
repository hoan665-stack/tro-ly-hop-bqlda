// Biên bản họp theo Mẫu 1.9 Phụ lục III NĐ 30/2020/NĐ-CP. Chỗ còn thiếu ghi "[cần bổ sung]", hiện màu đỏ.
export const THIEU = '[cần bổ sung]';
// Loại đoạn: de_muc (đậm), muc_nho (đậm), doan, gach, bang (bảng phân công dựng từ kết luận)

const pad = n => String(n).padStart(2, '0');
const v = s => { s = (s ?? '').toString().trim(); return s && s !== '?' ? s : THIEU; };
const strs = a => (Array.isArray(a) ? a : []).map(x => (x ?? '').toString()).filter(x => x.trim());
export function ngayVN(iso) { const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso || ''); return m ? `${m[3]}/${m[2]}/${m[1]}` : v(iso); }
export function fmt(sec) { const t = Math.max(0, Math.floor(sec || 0)); const h = Math.floor(t / 3600), m = Math.floor(t % 3600 / 60), s = t % 60; return h ? `${h}:${pad(m)}:${pad(s)}` : `${pad(m)}:${pad(s)}`; }
export function speakerName(m, label) { return (m.speakers?.[label] || '').trim() || label; }

export function thanhPhanThuongLe(s) { return (s.thanhPhan || '').split('\n').map(x => x.trim().replace(/^[-•]\s*/, '').replace(/\.+$/, '')).filter(Boolean); }

const DANH_XUNG = /^(ông|bà|đồng chí|đ\/c|anh|chị)\s+/i;
const tenKhoa = t => { const x = (t || '').trim().replace(DANH_XUNG, '').toLowerCase(); return x === '?' ? '' : x; };
// "Ông Nguyễn Văn A, Phó Giám đốc." Không rõ ông hay bà thì ghi "Ông/Bà" để thư ký sửa.
function nguoiDong(ten, cv, dx) {
  let t = v(ten), tien = 'Ông/Bà';
  const m = DANH_XUNG.exec(t);
  if (m) { const w = m[1].toLowerCase(); tien = (w === 'ông' || w === 'anh') ? 'Ông' : (w === 'bà' || w === 'chị') ? 'Bà' : 'Đồng chí'; t = t.slice(m[0].length).trim(); }
  else { const d = (dx || '').trim().toLowerCase(); if (d === 'ông') tien = 'Ông'; else if (d === 'bà') tien = 'Bà'; else if (d === 'đồng chí') tien = 'Đồng chí'; }
  return `${tien} ${t}, ${v(cv).replace(/\.+$/, '')}.`;
}
const daiDien = u => 'Đại diện ' + v((u || '').trim().replace(/[.:;]+$/, '').replace(/^đại diện\s+/i, ''));
// Dòng Cài đặt "Đơn vị: Tên, chức vụ; Tên, chức vụ".
function thuongLe(x) {
  const i = x.indexOf(':');
  const nguoi = i < 0 ? [] : x.slice(i + 1).split(';').map(p => p.trim().replace(/\.+$/, '')).filter(Boolean).map(p => { const j = p.indexOf(','); return j < 0 ? { ten: p, chuc_vu: '' } : { ten: p.slice(0, j).trim(), chuc_vu: p.slice(j + 1).trim() }; });
  return { don_vi: (i < 0 ? x : x.slice(0, i)).trim(), nguoi };
}

export function conclusions(a) {
  return (Array.isArray(a) ? a : []).map(k => ({ noiDung: k.noi_dung || '', thucHien: k.thuc_hien || '', phoiHop: k.phoi_hop || '', han: k.han || '', hoSo: k.ho_so || '' }));
}

export function build(meeting, ai, s) {
  const ketThuc = new Date(meeting.createdAt + (meeting.durationSec || 0) * 1000);
  const batDau = new Date(meeting.createdAt);
  const gio = d => `${pad(d.getHours())} giờ ${pad(d.getMinutes())}`;
  const ngayDai = d => `${pad(d.getDate())} tháng ${pad(d.getMonth() + 1)} năm ${d.getFullYear()}`;
  const b = [];
  const add = (k, t) => { if ((t || '').trim()) b.push({ k, t }); };
  const chuTri = ai.chu_tri || {}, thuKy = ai.thu_ky || {};
  const ok = x => x && x.trim() && x.trim() !== '?';
  const chuTriTen = ok(chuTri.ten) ? chuTri.ten : s.chuTri, chuTriCv = ok(chuTri.chuc_vu) ? chuTri.chuc_vu : s.chuTriChucVu;
  const thuKyTen = ok(thuKy.ten) ? thuKy.ten : s.thuKy, thuKyCv = ok(thuKy.chuc_vu) ? thuKy.chuc_vu : s.thuKyChucVu;

  add('doan', `Thời gian bắt đầu: ${gio(batDau)}, ngày ${pad(batDau.getDate())}/${pad(batDau.getMonth() + 1)}/${batDau.getFullYear()}.`);
  add('doan', `Địa điểm: ${v(ai.dia_diem || s.diaDiem)}.`);
  add('de_muc', 'I. THÀNH PHẦN THAM DỰ');
  const tp = (Array.isArray(ai.thanh_phan) ? ai.thanh_phan : []).slice();
  // Thành phần thường lệ trong Cài đặt: thêm những người, đơn vị chưa được giới thiệu trong cuộc họp
  const daCo = tp.map(d => [d.don_vi, ...(d.nguoi || []).map(n => n.ten)].join(' ').toLowerCase()).join(' | ');
  thanhPhanThuongLe(s).forEach(x => { const key = x.split(/[:,]/)[0].trim().toLowerCase(); if (key && !daCo.includes(key)) tp.push(thuongLe(x)); });
  let stt = 1;
  add('doan', `${stt++}. Chủ trì (chủ tọa): ` + nguoiDong(chuTriTen, chuTriCv, chuTri.danh_xung));
  const boQua = [tenKhoa(chuTriTen), tenKhoa(thuKyTen)].filter(Boolean);
  if (!tp.length) add('doan', `${stt++}. Đại diện các đơn vị: ${THIEU}`);
  tp.forEach(d => {
    const ds = d.nguoi || [];
    const con = ds.filter(n => !boQua.includes(tenKhoa(n.ten)));
    if (ds.length && !con.length) return;
    add('doan', `${stt++}. ${daiDien(d.don_vi)}:`);
    if (!con.length) add('gach', '- ' + nguoiDong('', '', ''));
    con.forEach(n => add('gach', '- ' + nguoiDong(n.ten, n.chuc_vu, n.danh_xung)));
  });
  add('doan', `${stt}. Thư ký (người ghi biên bản): ` + nguoiDong(thuKyTen, thuKyCv, thuKy.danh_xung));
  add('de_muc', 'II. NỘI DUNG CUỘC HỌP');
  let muc = 1;
  const bc = ai.bao_cao || [];
  if (bc.length) { add('muc_nho', `${muc++}. Báo cáo của các đơn vị`); bc.forEach(r => add('gach', `- ${v(r.don_vi)}: ` + strs(r.noi_dung).join(' '))); }
  const tl = ai.thao_luan || [];
  if (tl.length) {
    add('muc_nho', `${muc++}. Ý kiến thảo luận`);
    tl.forEach((t, i) => { add('doan', `${String.fromCharCode(97 + i)}) ${t.van_de || ''}`); (t.y_kien || []).forEach(k => add('gach', `- ${v(k.nguoi)}: ${k.y_kien || ''}`)); });
  }
  if (muc === 1) add('doan', THIEU);
  const kl = conclusions(ai.ket_luan);
  add('de_muc', 'III. KẾT LUẬN CỦA CHỦ TRÌ');
  if (!kl.length) add('doan', THIEU);
  kl.forEach((k, i) => {
    const ph = ok(k.phoiHop) ? `; phối hợp: ${k.phoiHop}` : '';
    const hs = ok(k.hoSo) ? ` Hồ sơ: ${k.hoSo}.` : '';
    add('doan', `${i + 1}. ${k.noiDung.replace(/\.+$/, '')}. Đơn vị thực hiện: ${v(k.thucHien)}${ph}. Thời hạn: ${ngayVN(k.han)}.${hs}`);
  });
  if (kl.length) b.push({ k: 'bang', t: 'Bảng phân công công việc:' });
  const ctn = ai.chua_thong_nhat || [];
  if (ctn.length) { add('de_muc', 'IV. CÁC VẤN ĐỀ CHƯA THỐNG NHẤT'); ctn.forEach(r => add('gach', `- ${r.van_de || ''}: ${r.huong_xu_ly || ''}`)); }
  if (ok(ai.hop_tiep_theo)) add('doan', `Cuộc họp tiếp theo: ${ai.hop_tiep_theo}.`);
  add('doan', `Cuộc họp kết thúc vào ${gio(ketThuc)}, ngày ${ngayDai(ketThuc)}.`);

  return {
    id: meeting.id, coQuanChuQuan: s.coQuanChuQuan, tenBan: s.tenBan, so: `     /${s.kyHieu}`,
    tenCuocHop: ai.ten_cuoc_hop || meeting.title, blocks: b, thuKy: thuKyTen || '', chuToa: chuTriTen || '', chuToaChucVu: chuTriCv || '',
    noiNhan: (s.noiNhan || '').split('\n').map(x => x.trim()).filter(Boolean), tomTat: ai.tom_tat || '', ketLuan: kl,
    canhBao: strs(ai.canh_bao), tomTatNguoi: (ai.tom_tat_nguoi || []).filter(x => (x.tom_tat || '').trim()).map(x => ({ nguoi: x.nguoi || '', tomTat: x.tom_tat })),
    chinhThuc: false, taoLuc: Date.now(),
  };
}

/** Đổi một tên (hoặc nhãn "Người nói N") thành tên khác trong toàn bộ biên bản. */
export function rename(m, oldName, newName) {
  if (!oldName || !newName || oldName === newName) return m;
  const re = new RegExp(oldName.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '(?![0-9])', 'g');
  const r = t => (t || '').replace(re, () => newName);
  return {
    ...m, tenCuocHop: r(m.tenCuocHop), blocks: m.blocks.map(x => ({ ...x, t: r(x.t) })), thuKy: r(m.thuKy), chuToa: r(m.chuToa),
    tomTat: r(m.tomTat), canhBao: m.canhBao.map(r),
    ketLuan: m.ketLuan.map(k => ({ ...k, noiDung: r(k.noiDung), thucHien: r(k.thucHien), phoiHop: r(k.phoiHop) })),
    tomTatNguoi: m.tomTatNguoi.map(x => ({ nguoi: r(x.nguoi), tomTat: r(x.tomTat) })),
  };
}

/** Văn bản thuần để copy dán vào Zalo, email. */
export function plainText(m) {
  const L = [];
  if (m.coQuanChuQuan) L.push(m.coQuanChuQuan.toUpperCase());
  L.push((m.tenBan || '').toUpperCase(), `Số: ${m.so}`, '', 'BIÊN BẢN', m.tenCuocHop, '');
  m.blocks.forEach(b => {
    L.push(b.t);
    if (b.k === 'bang') m.ketLuan.forEach((k, i) => L.push(`${i + 1}. ${k.noiDung} | Thực hiện: ${k.thucHien || '?'}` + (k.phoiHop ? ` | Phối hợp: ${k.phoiHop}` : '') + ` | Hạn: ${k.han ? ngayVN(k.han) : '?'}`));
  });
  L.push('', `THƯ KÝ: ${m.thuKy}`, `CHỦ TỌA: ${m.chuToa}`);
  return L.join('\n');
}
