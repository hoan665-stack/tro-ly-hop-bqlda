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
// "Ông Nguyễn Văn A". Không rõ ông hay bà thì ghi "Ông/Bà" để thư ký sửa.
function nguoi(ten, dx) {
  let t = v(ten), tien = 'Ông/Bà';
  const m = DANH_XUNG.exec(t);
  if (m) { const w = m[1].toLowerCase(); tien = (w === 'ông' || w === 'anh') ? 'Ông' : (w === 'bà' || w === 'chị') ? 'Bà' : 'Đồng chí'; t = t.slice(m[0].length).trim(); }
  else { const d = (dx || '').trim().toLowerCase(); if (d === 'ông') tien = 'Ông'; else if (d === 'bà') tien = 'Bà'; else if (d === 'đồng chí') tien = 'Đồng chí'; }
  return `${tien} ${t}`;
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

  const tenHop = ai.ten_cuoc_hop || meeting.title;
  add('doan', `Thời gian bắt đầu: ${gio(batDau)}, ngày ${ngayDai(batDau)}.`);
  add('doan', `Địa điểm: ${v(ai.dia_diem || s.diaDiem).replace(/\.+$/, '')}.`);
  const LA = ['I', 'II', 'III', 'IV', 'V', 'VI']; let la = 0;
  add('de_muc', `${LA[la++]}. THÀNH PHẦN THAM DỰ`);
  const tp = (Array.isArray(ai.thanh_phan) ? ai.thanh_phan : []).slice();
  // Thành phần thường lệ trong Cài đặt: thêm những người, đơn vị chưa được giới thiệu trong cuộc họp
  const daCo = tp.map(d => [d.don_vi, ...(d.nguoi || []).map(n => n.ten)].join(' ').toLowerCase()).join(' | ');
  thanhPhanThuongLe(s).forEach(x => { const key = x.split(/[:,]/)[0].trim().toLowerCase(); if (key && !daCo.includes(key)) tp.push(thuongLe(x)); });
  add('doan', `1. Chủ trì (chủ tọa): ${nguoi(chuTriTen, chuTri.danh_xung)}, ${v(chuTriCv).replace(/\.+$/, '')}.`);
  add('doan', `2. Thư ký (người ghi biên bản): ${nguoi(thuKyTen, thuKy.danh_xung)}, ${v(thuKyCv).replace(/\.+$/, '')}.`);
  const tongNguoi = parseInt(String(ai.tong_so_nguoi ?? '').replace(/\D/g, ''), 10);
  add('doan', '3. Đại biểu tham dự' + (tongNguoi > 0 ? ` (tổng số ${tongNguoi} người)` : '') + ':');
  const boQua = [tenKhoa(chuTriTen), tenKhoa(thuKyTen)].filter(Boolean);
  const dong = n => `${nguoi(n?.ten, n?.danh_xung)}, ${v(n?.chuc_vu).replace(/\.+$/, '')}.`;
  let coAi = false;
  tp.forEach(d => {
    const ds = d.nguoi || [];
    const con = ds.filter(n => !boQua.includes(tenKhoa(n.ten)));
    if (ds.length && !con.length) return;
    coAi = true;
    const dv = daiDien(d.don_vi);
    if (con.length <= 1) add('gach', `- ${dv}: ${dong(con[0])}`);
    else { add('gach', `- ${dv}:`); con.forEach(n => add('gach', `+ ${dong(n)}`)); }
  });
  if (!coAi) add('gach', `- ${THIEU}`);
  const vm = (ai.vang_mat || []).filter(n => ok(n.ten));
  if (vm.length) add('doan', '4. Vắng mặt: ' + vm.map(n => nguoi(n.ten, n.danh_xung) + (ok(n.ly_do) ? ` (${n.ly_do})` : '')).join('; ') + '.');

  add('de_muc', `${LA[la++]}. NỘI DUNG CUỘC HỌP`);
  let muc = 1;
  const bc = ai.bao_cao || [];
  if (bc.length) { add('muc_nho', `${muc++}. Báo cáo của các đơn vị`); bc.forEach(r => add('gach', `- ${v(r.don_vi)}: ` + strs(r.noi_dung).join(' '))); }
  const tl = ai.thao_luan || [];
  if (tl.length) {
    add('muc_nho', `${muc++}. Ý kiến thảo luận`);
    tl.forEach((t, i) => { add('doan', `${String.fromCharCode(97 + i)}) ${t.van_de || ''}`); (t.y_kien || []).forEach(k => add('gach', `- ${v(k.nguoi)}: ${k.y_kien || ''}`)); });
  }
  if (muc === 1) add('doan', THIEU);

  const q = ai.bieu_quyet || {};
  const so = x => { const n = parseInt(String(x ?? '').replace(/\D/g, ''), 10); return isNaN(n) ? null : n; };
  const tong = so(q.tong_so);
  if (tong > 0) {
    const pt = n => n == null ? `${THIEU} phiếu` : `${n} phiếu, chiếm ${(Math.round(n * 1000 / tong) / 10).toString().replace('.', ',')}%`;
    add('de_muc', `${LA[la++]}. KẾT QUẢ BIỂU QUYẾT, THÔNG QUA`);
    if (ok(q.noi_dung)) add('doan', `Nội dung biểu quyết: ${q.noi_dung.replace(/\.+$/, '')}.`);
    add('gach', `- Tổng số phiếu: ${tong} phiếu.`);
    add('gach', `- Số phiếu tán thành: ${pt(so(q.tan_thanh))}.`);
    add('gach', `- Số phiếu không tán thành: ${pt(so(q.khong_tan_thanh))}.`);
  }

  const kl = conclusions(ai.ket_luan);
  add('de_muc', `${LA[la++]}. KẾT LUẬN CỦA CHỦ TRÌ`);
  if (!kl.length) add('doan', THIEU);
  kl.forEach((k, i) => {
    const ph = ok(k.phoiHop) ? `; phối hợp: ${k.phoiHop}` : '';
    const hs = ok(k.hoSo) ? ` Hồ sơ: ${k.hoSo}.` : '';
    add('doan', `${i + 1}. ${k.noiDung.replace(/\.+$/, '')}. Đơn vị thực hiện: ${v(k.thucHien)}${ph}. Thời hạn: ${ngayVN(k.han)}.${hs}`);
  });
  if (kl.length) b.push({ k: 'bang', t: 'Bảng phân công công việc:' });
  const ctn = ai.chua_thong_nhat || [];
  if (ctn.length) { add('muc_nho', 'Các vấn đề chưa thống nhất:'); ctn.forEach(r => add('gach', `- ${r.van_de || ''}: ${r.huong_xu_ly || ''}`)); }
  if (ok(ai.hop_tiep_theo)) add('doan', `Cuộc họp tiếp theo: ${ai.hop_tiep_theo}.`);
  add('doan', `Cuộc họp kết thúc vào ${gio(ketThuc)}, ngày ${ngayDai(ketThuc)}./.`);

  return {
    id: meeting.id, coQuanChuQuan: s.coQuanChuQuan, tenBan: s.tenBan, so: `     /${s.kyHieu}`,
    tenCuocHop: tenHop, blocks: b, thuKy: thuKyTen || '', chuToa: chuTriTen || '', chuToaChucVu: chuTriCv || '',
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
