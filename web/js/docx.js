// Ghi biên bản ra Word (.docx) theo thể thức NĐ 30/2020: A4, lề trên 20, dưới 20, trái 30, phải 15 mm; Times New Roman cỡ 13.
import { THIEU, ngayVN } from './minutes.js';
const RED = 'C00000';
const esc = s => (s ?? '').toString().replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
function run(t, sz = 26, { b = false, i = false, u = false, color = null } = {}) {
  let pr = ''; if (b) pr += '<w:b/><w:bCs/>'; if (i) pr += '<w:i/><w:iCs/>'; if (u) pr += '<w:u w:val="single"/>'; if (color) pr += `<w:color w:val="${color}"/>`;
  pr += `<w:sz w:val="${sz}"/><w:szCs w:val="${sz}"/>`;
  return `<w:r><w:rPr>${pr}</w:rPr><w:t xml:space="preserve">${esc(t)}</w:t></w:r>`;
}
function runs(t, sz = 26, o = {}) { const p = (t || '').split(THIEU); return p.map((x, k) => run(x, sz, o) + (k < p.length - 1 ? run(THIEU, sz, { ...o, color: RED }) : '')).join(''); }
function p(content, { align = 'both', indent = 0, after = 120, before = 0, keep = false } = {}) {
  return `<w:p><w:pPr>${keep ? '<w:keepNext/>' : ''}<w:spacing w:before="${before}" w:after="${after}" w:line="288" w:lineRule="auto"/>` +
    (indent ? `<w:ind w:firstLine="${indent}"/>` : '') + `<w:jc w:val="${align}"/></w:pPr>${content}</w:p>`;
}
const cell = (w, inner) => `<w:tc><w:tcPr><w:tcW w:w="${w}" w:type="dxa"/></w:tcPr>${inner}</w:tc>`;
function table(widths, cells) {
  let s = `<w:tbl><w:tblPr><w:tblW w:w="${widths.reduce((a, b) => a + b, 0)}" w:type="dxa"/><w:jc w:val="center"/><w:tblBorders>`;
  ['top', 'left', 'bottom', 'right', 'insideH', 'insideV'].forEach(x => s += `<w:${x} w:val="nil"/>`);
  s += '</w:tblBorders><w:tblLayout w:type="fixed"/><w:tblCellMar><w:left w:w="0" w:type="dxa"/><w:right w:w="0" w:type="dxa"/></w:tblCellMar></w:tblPr><w:tblGrid>';
  widths.forEach(w => s += `<w:gridCol w:w="${w}"/>`);
  s += '</w:tblGrid><w:tr>' + widths.map((w, k) => cell(w, cells[k])).join('') + '</w:tr></w:tbl>';
  return s;
}
function taskTable(m) {
  const w = [567, 3988, 1800, 1700, 1300];
  const c = (width, t, { b = false, align = 'left', req = true } = {}) => cell(width,
    p((req && (!t || t === THIEU || t === '?')) ? run(THIEU, 24, { color: RED }) : run(t || '', 24, { b }), { align, after: 40, before: 40 }));
  let s = `<w:tbl><w:tblPr><w:tblW w:w="${w.reduce((a, b) => a + b)}" w:type="dxa"/><w:tblBorders>`;
  ['top', 'left', 'bottom', 'right', 'insideH', 'insideV'].forEach(x => s += `<w:${x} w:val="single" w:sz="4" w:space="0" w:color="000000"/>`);
  s += '</w:tblBorders><w:tblLayout w:type="fixed"/><w:tblCellMar><w:left w:w="80" w:type="dxa"/><w:right w:w="80" w:type="dxa"/></w:tblCellMar></w:tblPr><w:tblGrid>';
  w.forEach(x => s += `<w:gridCol w:w="${x}"/>`);
  s += '</w:tblGrid><w:tr><w:trPr><w:tblHeader/></w:trPr>';
  ['TT', 'Nội dung công việc', 'Đơn vị thực hiện', 'Phối hợp', 'Thời hạn'].forEach((h, i) => s += c(w[i], h, { b: true, align: 'center' }));
  s += '</w:tr>';
  m.ketLuan.forEach((k, i) => {
    s += '<w:tr>' + c(w[0], String(i + 1), { align: 'center' }) + c(w[1], k.noiDung) + c(w[2], k.thucHien) +
      c(w[3], k.phoiHop === '?' ? '' : k.phoiHop, { req: false }) + c(w[4], k.han && k.han !== '?' ? ngayVN(k.han) : '', { align: 'center' }) + '</w:tr>';
  });
  return s + '</w:tbl>' + p('', { after: 60 });
}
function documentXml(m) {
  const left = (m.coQuanChuQuan ? p(run(m.coQuanChuQuan.toUpperCase(), 24), { align: 'center', after: 0 }) : '') +
    p(run((m.tenBan || '').toUpperCase(), 24, { b: true }), { align: 'center', after: 0 }) +
    p(run('──────', 24), { align: 'center', after: 60 }) + p(run(`Số: ${m.so}`, 26), { align: 'center', after: 0 });
  const right = p(run('CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM', 24, { b: true }), { align: 'center', after: 0 }) +
    p(run('Độc lập - Tự do - Hạnh phúc', 26, { b: true, u: true }), { align: 'center', after: 0 });
  let body = table([3800, 5555], [left, right]);
  if (!m.chinhThuc) body += p(run('DỰ THẢO', 26, { b: true, color: RED }), { align: 'right', before: 120, after: 0 });
  body += p(run('BIÊN BẢN', 28, { b: true }), { align: 'center', before: 240, after: 0 });
  body += p(runs(m.tenCuocHop, 28, { b: true }), { align: 'center', after: 240 });
  m.blocks.filter(x => (x.t || '').trim()).forEach(x => {
    if (x.k === 'de_muc' || x.k === 'muc_nho') body += p(runs(x.t, 26, { b: true }), { indent: 567, keep: true });
    else if (x.k === 'bang') body += p(runs(x.t, 26, { b: true }), { indent: 567, keep: true }) + taskTable(m);
    else body += p(runs(x.t), { indent: 567 });
  });
  const ky = (chuc, ten) => p(run(chuc, 26, { b: true }), { align: 'center', after: 0 }) + p(run('(Ký, ghi rõ họ tên)', 26, { i: true }), { align: 'center', after: 1200 }) +
    p(ten ? run(ten, 26, { b: true }) : run(THIEU, 26, { b: true, color: RED }), { align: 'center', after: 0 });
  body += p('', { after: 120 }) + table([4677, 4678], [ky('THƯ KÝ', m.thuKy), ky('CHỦ TỌA', m.chuToa)]);
  body += p(run('CÁC THÀNH VIÊN KHÁC', 26, { b: true }), { align: 'center', before: 360, after: 0 }) + p(run('(Ký, ghi rõ họ tên)', 26, { i: true }), { align: 'center', after: 1200 });
  body += p(run('Nơi nhận:', 24, { b: true, i: true }), { align: 'left', before: 240, after: 0 });
  m.noiNhan.forEach(x => body += p(run(`- ${x}`, 22), { align: 'left', after: 0 }));
  return `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><w:body>${body}<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="851" w:bottom="1134" w:left="1701" w:header="567" w:footer="567" w:gutter="0"/></w:sectPr></w:body></w:document>`;
}
const CT = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/><Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/></Types>`;
const RELS = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>`;
const DOC_RELS = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/></Relationships>`;
const SETTINGS = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:settings xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:defaultTabStop w:val="720"/><w:compat><w:compatSetting w:name="compatibilityMode" w:uri="http://schemas.microsoft.com/office/word" w:val="15"/></w:compat></w:settings>`;
const STYLES = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:eastAsia="Times New Roman" w:cs="Times New Roman"/><w:sz w:val="26"/><w:szCs w:val="26"/><w:lang w:val="vi-VN"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="120" w:line="288" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style></w:styles>`;

// ZIP không nén (store), đủ để Word đọc
const CRC = (() => { const t = new Uint32Array(256); for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xEDB88320 ^ (c >>> 1) : c >>> 1; t[n] = c >>> 0; } return t; })();
function crc32(b) { let c = 0xFFFFFFFF; for (let i = 0; i < b.length; i++) c = CRC[(c ^ b[i]) & 0xFF] ^ (c >>> 8); return (c ^ 0xFFFFFFFF) >>> 0; }
function zip(files) {
  const enc = new TextEncoder(); const parts = []; const central = []; let off = 0;
  for (const [name, text] of files) {
    const nb = enc.encode(name), data = enc.encode(text), crc = crc32(data);
    const h = new DataView(new ArrayBuffer(30));
    h.setUint32(0, 0x04034b50, true); h.setUint16(4, 20, true); h.setUint16(6, 0x0800, true); h.setUint16(8, 0, true);
    h.setUint32(14, crc, true); h.setUint32(18, data.length, true); h.setUint32(22, data.length, true); h.setUint16(26, nb.length, true);
    parts.push(new Uint8Array(h.buffer), nb, data);
    const c = new DataView(new ArrayBuffer(46));
    c.setUint32(0, 0x02014b50, true); c.setUint16(4, 20, true); c.setUint16(6, 20, true); c.setUint16(8, 0x0800, true);
    c.setUint32(16, crc, true); c.setUint32(20, data.length, true); c.setUint32(24, data.length, true); c.setUint16(28, nb.length, true); c.setUint32(42, off, true);
    central.push(new Uint8Array(c.buffer), nb);
    off += 30 + nb.length + data.length;
  }
  const csize = central.reduce((s, x) => s + x.length, 0);
  const e = new DataView(new ArrayBuffer(22));
  e.setUint32(0, 0x06054b50, true); e.setUint16(8, files.length, true); e.setUint16(10, files.length, true); e.setUint32(12, csize, true); e.setUint32(16, off, true);
  return new Blob([...parts, ...central, new Uint8Array(e.buffer)], { type: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' });
}
export function toDocx(m) {
  return zip([['[Content_Types].xml', CT], ['_rels/.rels', RELS], ['word/_rels/document.xml.rels', DOC_RELS], ['word/styles.xml', STYLES], ['word/settings.xml', SETTINGS], ['word/document.xml', documentXml(m)]]);
}
