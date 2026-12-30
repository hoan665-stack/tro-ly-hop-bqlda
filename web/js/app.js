// Trợ lý họp, bản web: chạy trên iPhone, iPad, máy tính bảng, laptop. Dữ liệu lưu ngay trong trình duyệt của máy.
import { db, persist } from './db.js';
import * as S from './settings.js';
import { Recorder, toMp3 } from './recorder.js';
import * as G from './gemini.js';
import { build, rename, plainText, fmt, speakerName, THIEU, ngayVN } from './minutes.js';
import { toDocx } from './docx.js';
import { extract } from './extract.js';

const $ = (s, r = document) => r.querySelector(s);
const app = $('#app');
const esc = s => (s ?? '').toString().replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const red = s => esc(s).split(esc(THIEU)).join(`<span class="thieu">${esc(THIEU)}</span>`);
const uid = () => (crypto.randomUUID ? crypto.randomUUID() : Date.now().toString(36) + Math.random().toString(36).slice(2));
const MARK = { KET_LUAN: 'Kết luận', GIAO_VIEC: 'Giao việc', GHI_CHU: 'Ghi chú' };
const COLORS = ['#17324A', '#2E7D5B', '#8A4B08', '#6A3D9A', '#B3261E', '#00677F', '#5D4037', '#455A64'];
const GEMINI_MIME = ['audio/mpeg', 'audio/mp3', 'audio/wav', 'audio/x-wav', 'audio/aac', 'audio/ogg', 'audio/flac', 'audio/x-flac', 'audio/aiff'];
const isIOS = /iP(hone|ad|od)/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
const standalone = matchMedia('(display-mode: standalone)').matches || navigator.standalone;

let rec = null, live = null;              // phiên ghi đang chạy
let job = { id: null, running: false, stage: '', progress: -1, error: null, note: null, startedAt: 0 };
let runId = 0;
setInterval(() => { const el = document.getElementById('cho'); if (el && job.running) el.textContent = fmt((Date.now() - job.startedAt) / 1000); }, 1000);
const setJob = p => { job = { ...job, ...p }; if (location.hash.startsWith('#/hop/' + job.id)) route(); };

function toast(t) { const d = document.createElement('div'); d.className = 'toast'; d.textContent = t; document.body.appendChild(d); setTimeout(() => d.remove(), 3500); }
function dlg(html, wire) {
  const d = document.createElement('div'); d.className = 'overlay'; d.innerHTML = `<div class="dialog">${html}</div>`;
  document.body.appendChild(d); const close = () => d.remove();
  d.addEventListener('click', e => { if (e.target === d) close(); });
  wire?.(d, close); return close;
}
async function shareOrDownload(blob, name) {
  const file = new File([blob], name, { type: blob.type });
  if (navigator.canShare?.({ files: [file] })) { try { await navigator.share({ files: [file], title: name }); return 'Đã mở bảng chia sẻ'; } catch (e) { if (e.name === 'AbortError') return null; } }
  const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = name; document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(a.href), 60000); return 'Đã tải ' + name;
}
const slug = t => (t || 'cuoc-hop').normalize('NFC').replace(/[^\p{L}\p{N}]+/gu, '-').replace(/^-|-$/g, '');

// ---------------- Định tuyến ----------------
window.addEventListener('hashchange', route);
async function route() {
  const h = location.hash || '#/';
  if (rec && !h.startsWith('#/ghi')) { location.hash = '#/ghi'; return; }
  if (h.startsWith('#/ghi')) return viewRecord();
  if (h.startsWith('#/cai-dat')) return viewSettings();
  const m = /^#\/hop\/([^/]+)(?:\/(\d))?/.exec(h);
  if (m) return viewMeeting(decodeURIComponent(m[1]), +(m[2] || 0));
  return viewHome();
}

// ---------------- Trang chủ ----------------
async function viewHome() {
  const s = await S.load();
  const list = await db.allMeetings();
  const loai = S.loaiHopList(s);
  const today = new Date();
  app.innerHTML = `
  <header class="top"><div><div class="sub">${esc(today.toLocaleDateString('vi-VN', { weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric' }).replace(/^./, c => c.toUpperCase()))}</div><h1>Cuộc họp</h1></div>
    <button class="icon" id="gear" aria-label="Cài đặt">${ICON.gear}</button></header>
  ${isIOS && !standalone ? `<div class="hint">Để dùng như app: bấm nút <b>Chia sẻ</b> của Safari rồi chọn <b>Thêm vào Màn hình chính</b>.</div>` : ''}
  <section class="rec-card">
    <div class="rec-head"><span class="dot"></span><div><b>Ghi âm cuộc họp</b><div class="muted-l">${s.chuTrucTiep && !s.khongGuiRaNgoai ? 'Chữ chạy ngay khi đang họp. Giữ màn hình sáng trong lúc ghi.' : 'Chỉ ghi âm. Giữ màn hình sáng trong lúc ghi.'}</div></div></div>
    <div class="chips">${loai.map((l, i) => `<button class="chip ${i === 0 ? 'on' : ''}" data-l="${esc(l)}">${esc(l)}</button>`).join('')}</div>
    <input id="ten" class="in-dark" placeholder="Tên cuộc họp (không bắt buộc)">
    <button class="big" id="start">${ICON.mic}<span>Bắt đầu ghi</span></button>
    <label class="ghost-l">Nhập file ghi âm có sẵn<input type="file" id="file" accept="audio/*,video/mp4" hidden></label>
  </section>
  <h2 class="sec">Đã ghi (${list.length})</h2>
  <div class="list">${list.length ? list.map(m => `
    <a class="item" href="#/hop/${encodeURIComponent(m.id)}">
      <div class="i-main"><b>${esc(m.title)}</b><span class="muted">${new Date(m.createdAt).toLocaleString('vi-VN', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })} · ${fmt(m.durationSec)}${m.diarized ? ' · đã tách người nói' : ''}</span></div>
      <span class="chev">${ICON.chev}</span></a>`).join('') : '<div class="empty">Chưa có cuộc họp nào. Bấm Bắt đầu ghi khi cuộc họp bắt đầu.</div>'}</div>`;
  let loaiChon = loai[0];
  app.querySelectorAll('.chip').forEach(c => c.onclick = () => { app.querySelectorAll('.chip').forEach(x => x.classList.remove('on')); c.classList.add('on'); loaiChon = c.dataset.l; });
  $('#gear').onclick = () => location.hash = '#/cai-dat';
  $('#start').onclick = async () => {
    const d = new Date(); const ten = $('#ten').value.trim() || `${loaiChon} ${String(d.getDate()).padStart(2, '0')}/${String(d.getMonth() + 1).padStart(2, '0')}`;
    await startRecording(ten, loaiChon);
  };
  $('#file').onchange = async e => {
    const f = e.target.files[0]; if (!f) return;
    const id = uid(); const dur = await duration(f);
    await db.putChunk(id, 0, f);
    const d = new Date(f.lastModified || Date.now());
    await db.putMeeting({ id, title: f.name.replace(/\.[^.]+$/, '') || loaiChon, type: loaiChon, createdAt: d.getTime() - dur * 1000, durationSec: dur, segments: [], markers: [], speakers: {}, diarized: false, imported: true });
    location.hash = `#/hop/${encodeURIComponent(id)}/2`;
  };
}
function duration(blob) { return new Promise(res => { const a = new Audio(); a.preload = 'metadata'; a.onloadedmetadata = () => { res(isFinite(a.duration) ? a.duration : 0); URL.revokeObjectURL(a.src); }; a.onerror = () => res(0); a.src = URL.createObjectURL(blob); }); }

// ---------------- Ghi âm ----------------
async function startRecording(title, type) {
  const s = await S.load();
  const id = uid();
  live = { id, title, type, createdAt: Date.now(), seconds: 0, levels: [], segments: [], partial: '', markers: [], paused: false, speechMsg: null };
  rec = new Recorder(id, {
    onLevel: (l, sec) => { live.seconds = sec; live.levels.push(l); if (live.levels.length > 64) live.levels.shift(); drawRec(); },
    onSeg: seg => { live.segments.push(seg); live.partial = ''; drawTranscript(); },
    onPartial: t => { live.partial = t; drawTranscript(); },
    onSpeechError: m => { live.speechMsg = m; drawTranscript(); },
    onSaved: sec => db.putMeeting(liveMeeting('recording')),
  });
  try {
    await rec.start({ live: s.chuTrucTiep && !s.khongGuiRaNgoai });
  } catch (e) { rec = null; live = null; dlg(`<h3>Chưa mở được micro</h3><p>${esc(e.message || e)}</p><p>Anh cho phép trình duyệt dùng micro rồi thử lại.</p><div class="acts"><button class="btn" data-x>Đóng</button></div>`, (d, c) => d.querySelector('[data-x]').onclick = c); return; }
  await db.putMeeting(liveMeeting('recording'));
  location.hash = '#/ghi';
}
function liveMeeting(status) {
  return { id: live.id, title: live.title, type: live.type, createdAt: live.createdAt, durationSec: live.seconds, status,
    segments: applyMarkers(live.segments.concat(live.partial ? [{ start: Math.max(0, live.seconds - 2), end: live.seconds, text: live.partial }] : []), live.markers),
    markers: live.markers, speakers: {}, diarized: false };
}
function applyMarkers(segs, marks) {
  const out = segs.map(x => ({ ...x }));
  for (const m of marks) {
    let i = out.findIndex(x => m.at >= x.start - 0.5 && m.at <= x.end + 1.5);
    if (i < 0) i = out.findIndex(x => x.start >= m.at);
    if (i < 0) i = out.length - 1;
    if (i >= 0) out[i].mark = m.kind;
  }
  return out;
}
function viewRecord() {
  if (!rec) { location.hash = '#/'; return; }
  app.innerHTML = `<div class="dark">
    <div class="r-top"><span class="dot blink" id="rdot"></span><span id="rstat">Đang ghi. Giữ màn hình sáng</span></div>
    <div class="r-title">${esc(live.title)}</div>
    <div class="timer" id="timer">00:00</div>
    <div class="wave" id="wave"></div>
    <div class="marks">${Object.entries(MARK).map(([k, v]) => `<button class="mk" data-k="${k}">${v}</button>`).join('')}</div>
    <div class="live" id="live"></div>
    <div class="r-ctl"><button class="round" id="pause" aria-label="Tạm dừng">${ICON.pause}</button>
      <button class="stop" id="stop" aria-label="Kết thúc"><span></span></button><span class="round ghost"></span></div></div>`;
  $('#pause').onclick = () => { live.paused = !live.paused; rec.setPaused(live.paused); $('#pause').innerHTML = live.paused ? ICON.play : ICON.pause; drawRec(); };
  app.querySelectorAll('.mk').forEach(b => b.onclick = () => { live.markers.push({ at: live.seconds, kind: b.dataset.k }); toast('Đã đánh dấu ' + MARK[b.dataset.k] + ' lúc ' + fmt(live.seconds)); });
  $('#stop').onclick = () => dlg(`<h3>Kết thúc cuộc họp?</h3><p>Bản ghi ${fmt(live.seconds)} sẽ được lưu. Chọn Kết thúc & tạo biên bản để soạn biên bản ngay. Bấm ra ngoài để ghi tiếp.</p>
    <div class="acts col"><button class="btn primary" data-a="1">Kết thúc & tạo biên bản</button><button class="btn" data-a="0">Chỉ lưu</button></div>`,
    (d, close) => d.querySelectorAll('[data-a]').forEach(b => b.onclick = async () => { close(); await stopRecording(b.dataset.a === '1'); }));
  drawRec(); drawTranscript();
}
function drawRec() {
  const t = $('#timer'); if (!t) return;
  t.textContent = fmt(live.seconds);
  $('#rstat').textContent = live.paused ? 'Đang tạm dừng' : 'Đang ghi. Giữ màn hình sáng';
  $('#rdot').className = 'dot ' + (live.paused ? 'paused' : 'blink');
  const w = $('#wave'); const L = live.levels.slice(-48);
  w.innerHTML = L.map(l => `<i style="height:${Math.round(6 + l * 64)}px"></i>`).join('');
}
function drawTranscript() {
  const el = $('#live'); if (!el) return;
  const segs = live.segments.slice(-30);
  el.innerHTML = (live.speechMsg ? `<div class="warn">${esc(live.speechMsg)}</div>` : '') +
    segs.map(x => `<p><span class="ts">${fmt(x.start)}</span>${esc(x.text)}</p>`).join('') + (live.partial ? `<p class="partial">${esc(live.partial)}</p>` : '') +
    (!segs.length && !live.partial && !live.speechMsg ? '<p class="partial">Chữ sẽ hiện ở đây khi mọi người nói.</p>' : '');
  el.scrollTop = el.scrollHeight;
}
async function stopRecording(taoBienBan) {
  const r = rec; rec = null;
  const sec = await r.stop(); live.seconds = sec;
  const id = live.id;
  if (sec < 1) { await db.deleteMeeting(id); live = null; toast('Bản ghi quá ngắn, chưa lưu'); location.hash = '#/'; return; }
  await db.putMeeting(liveMeeting('done')); live = null;
  location.hash = `#/hop/${encodeURIComponent(id)}/${taoBienBan ? 2 : 0}`;
  if (taoBienBan) geminiFromAudio(id);
}
// Khôi phục bản ghi dở nếu trình duyệt bị đóng giữa chừng
async function recover() {
  for (const m of await db.allMeetings()) if (m.status === 'recording') {
    const b = await db.audioBlob(m.id);
    if (!b) { await db.deleteMeeting(m.id); continue; }
    await db.putMeeting({ ...m, status: 'done', durationSec: m.durationSec || await duration(b), recovered: true });
  }
}

// ---------------- Cuộc họp ----------------
async function viewMeeting(id, tab) {
  const m = await db.getMeeting(id);
  if (!m) { location.hash = '#/'; return; }
  const mins = await db.getMinutes(id);
  const s = await S.load();
  const labels = [...new Set((m.segments || []).map(x => x.speaker).filter(Boolean))];
  const audio = await db.audioBlob(id);
  app.innerHTML = `
  <header class="top sm"><button class="icon" id="back" aria-label="Quay lại">${ICON.back}</button>
    <div class="t-main"><b>${esc(m.title)}</b><span class="muted">${new Date(m.createdAt).toLocaleString('vi-VN', { weekday: 'short', day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })}, ${fmt(m.durationSec)}</span></div>
    <button class="icon" id="share" aria-label="Gửi lời thoại">${ICON.share}</button><button class="icon danger" id="del" aria-label="Xóa">${ICON.trash}</button></header>
  <div class="tabs">${['Lời thoại', 'Tóm tắt', 'Biên bản'].map((t, i) => `<a class="tab ${i === tab ? 'on' : ''}" href="#/hop/${encodeURIComponent(id)}/${i}">${t}</a>`).join('')}</div>
  <div id="body"></div>`;
  $('#back').onclick = () => location.hash = '#/';
  $('#share').onclick = async () => { const t = transcriptText(m); if (navigator.share) { try { await navigator.share({ title: m.title, text: t }); return; } catch { } } await navigator.clipboard?.writeText(t); toast('Đã copy lời thoại'); };
  $('#del').onclick = async () => {
    const mb = audio ? (audio.size / 1048576).toFixed(1) : 0;
    dlg(`<h3>Xóa bản ghi này?</h3><p>${audio ? `File ghi âm đang chiếm ${mb} MB. Xóa rồi thì không nghe lại hay cho Gemini nghe lại được nữa, không khôi phục được.` : 'Cuộc họp này không còn file ghi âm.'}</p>
      <div class="acts col">${audio ? '<button class="btn danger" data-a="audio">Chỉ xóa file ghi âm, giữ lời thoại và biên bản</button>' : ''}<button class="btn" data-a="all">Xóa cả cuộc họp</button><button class="btn ghost" data-a="no">Thôi</button></div>`,
      (d, close) => d.querySelectorAll('[data-a]').forEach(b => b.onclick = async () => {
        close();
        if (b.dataset.a === 'audio') { await db.deleteAudio(id); await db.putMeeting({ ...m, imported: false }); toast('Đã xóa file ghi âm'); route(); }
        if (b.dataset.a === 'all') { await db.deleteMeeting(id); location.hash = '#/'; }
      }));
  };
  const body = $('#body');
  if (tab === 0) return tabTranscript(body, m, labels, audio, mins);
  return tabMinutes(body, m, mins, tab, s, audio);
}
function transcriptText(m) { return m.title + '\n\n' + (m.segments || []).map(x => `[${fmt(x.start)}] ` + (x.speaker ? speakerName(m, x.speaker) + ': ' : '') + (x.mark ? `(${MARK[x.mark]}) ` : '') + x.text).join('\n'); }

function tabTranscript(body, m, labels, audio, mins) {
  const url = audio ? URL.createObjectURL(audio) : null;
  body.innerHTML = `
    ${url ? `<div class="player"><audio id="aud" controls preload="metadata" src="${url}"></audio></div>` : '<div class="hint">Không còn file ghi âm.</div>'}
    ${labels.length ? `<div class="pad"><div class="muted">Người nói: chạm để gõ tên thật, tên được thay trong cả biên bản</div><div class="chips sp">${labels.map((l, k) => `<button class="spk" style="background:${COLORS[k % COLORS.length]}" data-l="${esc(l)}">${esc(speakerName(m, l))}</button>`).join('')}</div></div>` : ''}
    <div class="segs">${(m.segments || []).length ? m.segments.map((x, i) => `
      <div class="seg" data-i="${i}"><span class="ts">${fmt(x.start)}</span><div class="s-main">
        ${x.speaker ? `<b style="color:${COLORS[labels.indexOf(x.speaker) % COLORS.length]}">${esc(speakerName(m, x.speaker))}</b>` : ''}
        ${x.mark ? `<span class="badge">${MARK[x.mark]}</span>` : ''}<div class="s-text">${esc(x.text)}</div></div></div>`).join('') :
      `<div class="empty">Chưa có lời thoại. ${audio ? 'Bấm Soạn biên bản để Gemini nghe lại file và gỡ băng.' : ''}</div>`}</div>
    <div class="bottom"><button class="btn primary wide" id="soan" ${job.running ? 'disabled' : ''}>Soạn biên bản</button></div>`;
  const aud = $('#aud');
  body.querySelectorAll('.spk').forEach(b => b.onclick = () => renameDialog(m, b.dataset.l));
  body.querySelectorAll('.seg').forEach(el => el.onclick = e => {
    if (el.classList.contains('editing')) return;
    const i = +el.dataset.i, x = m.segments[i];
    if (aud) { aud.currentTime = x.start; aud.play().catch(() => { }); }
    el.classList.add('editing');
    el.querySelector('.s-main').innerHTML = `<textarea class="ta">${esc(x.text)}</textarea><div class="row"><button class="btn sm" data-mk>${x.mark ? MARK[x.mark] : 'Thêm dấu'}</button><span class="sp1"></span><button class="btn sm ghost" data-no>Thôi</button><button class="btn sm primary" data-ok>Lưu</button></div>`;
    const ta = el.querySelector('.ta'); ta.focus(); ta.style.height = ta.scrollHeight + 'px';
    let mark = x.mark || null;
    el.querySelector('[data-mk]').onclick = ev => { ev.stopPropagation(); const order = [null, 'KET_LUAN', 'GIAO_VIEC', 'GHI_CHU']; mark = order[(order.indexOf(mark) + 1) % 4]; ev.target.textContent = mark ? MARK[mark] : 'Thêm dấu'; };
    el.querySelector('[data-no]').onclick = ev => { ev.stopPropagation(); route(); };
    el.querySelector('[data-ok]').onclick = async ev => { ev.stopPropagation(); m.segments[i] = { ...x, text: ta.value.trim(), mark: mark || undefined }; await db.putMeeting(m); route(); };
  });
  $('#soan').onclick = () => { location.hash = `#/hop/${encodeURIComponent(m.id)}/2`; if (!mins) geminiFromAudio(m.id); };
}
function renameDialog(m, label) {
  dlg(`<h3>Tên thật của ${esc(label)}</h3><input class="in" id="nn" value="${esc(m.speakers?.[label] || '')}" placeholder="Họ tên, chức vụ"><div class="acts"><button class="btn ghost" data-no>Thôi</button><button class="btn primary" data-ok>Đổi tên</button></div>`, (d, close) => {
    d.querySelector('[data-no]').onclick = close;
    d.querySelector('[data-ok]').onclick = async () => {
      const name = d.querySelector('#nn').value.trim(); const old = speakerName(m, label);
      m.speakers = { ...(m.speakers || {}), [label]: name }; await db.putMeeting(m);
      const mn = await db.getMinutes(m.id); if (mn) await db.putMinutes(rename(mn, old, name || label));
      close(); route();
    };
  });
}

async function tabMinutes(body, m, mins, tab, s, audio) {
  const running = job.running && job.id === m.id;
  let h = '';
  if (running) h += `<div class="pad"><b>${esc(job.stage || 'Gemini đang soạn biên bản')}${job.progress >= 0 ? ': ' + Math.round(job.progress * 100) + '%' : ''}</b>
    <div class="bar ${job.progress < 0 ? 'indet' : ''}"><i style="width:${job.progress >= 0 ? job.progress * 100 : 30}%"></i></div>
    <div class="row"><span class="muted sp1">Đã chờ <span id="cho">${fmt((Date.now() - job.startedAt) / 1000)}</span>. Cuộc họp 1 giờ thường mất vài phút. Giữ trang này mở cho đến khi xong.</span><button class="btn sm ghost err" id="huy">Hủy</button></div></div>`;
  if (job.id === m.id && !job.running && (job.error || job.note)) h += `<div class="pad ${job.error ? 'err' : 'ok'}">${esc(job.error || job.note).replace(/\n/g, '<br>')}${job.error && job.error.includes('Cài đặt') ? ' <a href="#/cai-dat">Mở Cài đặt</a>' : ''}</div>`;
  const wireCancel = () => { const b = document.getElementById('huy'); if (b) b.onclick = () => { runId++; job = { id: m.id, running: false, note: 'Đã hủy. File ghi âm vẫn còn, anh có thể bấm làm lại.' }; route(); }; };
  if (!mins) {
    h += `<div class="pad"><h3>Chưa có biên bản</h3>${s.khongGuiRaNgoai
      ? '<p class="muted">Đang bật Không gửi ra ngoài: app lập biên bản ngay trên máy từ lời thoại và các chỗ đã đánh dấu. Chỗ thiếu hiện chữ đỏ để thư ký điền.</p>'
      : '<p class="muted">Gemini nghe lại toàn bộ file ghi âm, gỡ băng, tách từng người nói, rồi soạn tóm tắt và biên bản theo Mẫu 1.9 NĐ 30/2020 kèm bảng phân công. Anh sửa trực tiếp trên tờ biên bản trước khi xuất Word.</p><p class="err">Gói Gemini miễn phí cho phép Google dùng nội dung gửi lên. Không dùng cho cuộc họp có nội dung mật.</p>'}</div>
      <div class="bottom"><button class="btn primary wide" id="go" ${job.running ? 'disabled' : ''}>${s.khongGuiRaNgoai ? 'Lập biên bản trên máy' : 'Gemini nghe lại và soạn biên bản'}</button></div>`;
    body.innerHTML = h; wireCancel();
    $('#go').onclick = () => s.khongGuiRaNgoai ? localMinutes(m.id) : geminiFromAudio(m.id);
    return;
  }
  if (tab === 1) {
    h += `<div class="pad sum"><p>${esc(mins.tomTat || 'Chưa có tóm tắt.')}</p>
      ${mins.tomTatNguoi.length ? `<h3>Ý kiến từng người</h3>${mins.tomTatNguoi.map(t => `<div class="card"><b class="accent">${esc(t.nguoi)}</b><div>${esc(t.tomTat)}</div></div>`).join('')}` : ''}
      <h3>Phân công công việc (${mins.ketLuan.length})</h3>${mins.ketLuan.map((k, i) => `<div class="card"><b>${i + 1}. ${esc(k.noiDung)}</b><div class="muted">Thực hiện: ${esc(k.thucHien || '?')}${k.phoiHop && k.phoiHop !== '?' ? ', phối hợp: ' + esc(k.phoiHop) : ''}</div><div class="${!k.han || k.han === '?' ? 'err' : 'muted'}">Hạn: ${k.han && k.han !== '?' ? ngayVN(k.han) : '?'}</div></div>`).join('')}
      ${mins.canhBao.length ? `<h3 class="warnh">Cần kiểm tra lại</h3>${mins.canhBao.map(c => `<div class="warn">${esc(c)}</div>`).join('')}` : ''}</div>`;
  } else h += sheet(mins);
  h += `<div class="bottom"><button class="btn" id="more" ${job.running ? 'disabled' : ''}>Thêm</button><button class="btn yellow wide" id="word">Xuất Word</button></div>`;
  body.innerHTML = h; wireCancel();
  if (tab === 2) wireSheet(body, m, mins);
  $('#word').onclick = async () => { const r = await shareOrDownload(toDocx(mins), `Bien-ban-${slug(m.title)}.docx`); if (r) toast(r); };
  $('#more').onclick = () => dlg(`<h3>Thêm</h3><div class="acts col">
      <button class="btn" data-a="copy">Copy biên bản</button>
      ${audio ? '<button class="btn" data-a="audio">Tải file ghi âm</button>' : ''}
      ${!s.khongGuiRaNgoai ? '<button class="btn" data-a="gem">Gemini nghe lại và soạn lại</button><button class="btn" data-a="text">Soạn lại từ lời thoại đã sửa</button>' : ''}
      <button class="btn" data-a="local">Lập lại biên bản trên máy</button><button class="btn ghost" data-a="x">Đóng</button></div>`,
    (d, close) => d.querySelectorAll('[data-a]').forEach(b => b.onclick = async () => {
      close();
      const a = b.dataset.a;
      if (a === 'copy') { await navigator.clipboard.writeText(plainText(mins)); toast('Đã copy biên bản, anh dán vào Zalo hoặc email'); }
      if (a === 'audio') { const ext = audio.type.includes('mpeg') ? 'mp3' : (audio.type.split('/')[1] || 'm4a').split(';')[0]; const r = await shareOrDownload(audio, `Ghi-am-${slug(m.title)}.${ext}`); if (r) toast(r); }
      if (a === 'gem') geminiFromAudio(m.id);
      if (a === 'text') composeFromText(m.id);
      if (a === 'local') localMinutes(m.id);
    }));
}
function sheet(mn) {
  const blocks = mn.blocks.map((b, i) => {
    if (b.k === 'bang') return `<div class="blk bang"><b>${red(b.t)}</b><table><tr><th>TT</th><th>Nội dung</th><th>Thực hiện</th><th>Hạn</th></tr>${mn.ketLuan.map((k, j) => `<tr><td>${j + 1}</td><td>${esc(k.noiDung)}</td><td>${k.thucHien && k.thucHien !== '?' ? esc(k.thucHien) : '<span class="thieu">?</span>'}</td><td>${k.han && k.han !== '?' ? ngayVN(k.han) : '<span class="thieu">?</span>'}</td></tr>`).join('')}</table><div class="note">Bảng dựng từ các kết luận.</div></div>`;
    return `<div class="blk ${b.k}" data-i="${i}">${red(b.t)}</div>`;
  }).join('');
  return `<div class="paper-wrap"><div class="paper">
    <div class="head"><div class="hl">${mn.coQuanChuQuan ? `<div>${esc(mn.coQuanChuQuan.toUpperCase())}</div>` : ''}<div class="b">${esc((mn.tenBan || '').toUpperCase()) || '<span class="thieu">TÊN CƠ QUAN</span>'}</div><div class="rule"></div><div class="so">Số: ${esc(mn.so)}</div></div>
      <div class="hr"><div class="b">CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</div><div class="b u">Độc lập - Tự do - Hạnh phúc</div></div></div>
    ${!mn.chinhThuc ? '<div class="duthao">DỰ THẢO</div>' : ''}
    <div class="ttl">BIÊN BẢN</div><div class="blk ten" data-i="ten">${red(mn.tenCuocHop)}</div>
    ${blocks}
    <div class="sign"><div><b>THƯ KÝ</b><i>(Ký, ghi rõ họ tên)</i><b>${mn.thuKy ? esc(mn.thuKy) : `<span class="thieu">${THIEU}</span>`}</b></div><div><b>CHỦ TỌA</b><i>(Ký, ghi rõ họ tên)</i><b>${mn.chuToa ? esc(mn.chuToa) : `<span class="thieu">${THIEU}</span>`}</b></div></div><div class="sign1"><b>CÁC THÀNH VIÊN KHÁC</b><i>(Ký, ghi rõ họ tên)</i></div>
    <div class="nn"><b><i>Nơi nhận:</i></b>${mn.noiNhan.map(x => `<div>- ${esc(x)}</div>`).join('')}</div>
  </div>
  <div class="sheet-ctl"><label class="sw"><input type="checkbox" id="ct" ${mn.chinhThuc ? 'checked' : ''}><span></span></label><span>${mn.chinhThuc ? 'Bản chính thức (đã bỏ chữ DỰ THẢO)' : 'Đang là dự thảo. Gạt sang khi đã duyệt xong'}</span></div>
  <div class="sheet-ctl"><button class="btn sm" id="add">Thêm đoạn</button><span class="muted">Chạm vào đoạn bất kỳ để sửa.</span></div></div>`;
}
function wireSheet(body, m, mn) {
  const save = async () => { await db.putMinutes(mn); route(); };
  body.querySelector('#ct').onchange = e => { mn.chinhThuc = e.target.checked; save(); };
  body.querySelector('#add').onclick = () => { mn.blocks.push({ k: 'doan', t: '' }); save(); };
  body.querySelectorAll('.blk[data-i]').forEach(el => el.onclick = () => {
    if (el.querySelector('textarea')) return;
    const i = el.dataset.i; const cur = i === 'ten' ? mn.tenCuocHop : mn.blocks[+i].t;
    el.innerHTML = `<textarea class="ta times">${esc(cur)}</textarea><div class="row"><button class="btn sm ghost" data-del>Bỏ đoạn</button><span class="sp1"></span><button class="btn sm ghost" data-no>Thôi</button><button class="btn sm primary" data-ok>Lưu</button></div>`;
    const ta = el.querySelector('textarea'); ta.style.height = Math.max(60, ta.scrollHeight) + 'px'; ta.focus();
    ta.oninput = () => { ta.style.height = 'auto'; ta.style.height = ta.scrollHeight + 'px'; };
    el.querySelector('[data-no]').onclick = e => { e.stopPropagation(); route(); };
    el.querySelector('[data-del]').onclick = e => { e.stopPropagation(); if (i !== 'ten') { mn.blocks.splice(+i, 1); save(); } };
    el.querySelector('[data-ok]').onclick = e => { e.stopPropagation(); if (i === 'ten') mn.tenCuocHop = ta.value; else mn.blocks[+i].t = ta.value; save(); };
  });
}

// ---------------- Soạn biên bản ----------------
async function geminiFromAudio(id) {
  if (job.running) return;
  const s = await S.load();
  if (s.khongGuiRaNgoai) return localMinutes(id);
  const key = await S.getApiKey();
  if (!key) { job = { id, running: false, error: 'Chưa có khóa Gemini. Anh vào Cài đặt nhập khóa trước.' }; route(); return; }
  let m = await db.getMeeting(id);
  let audio = await db.audioBlob(id);
  if (!audio) return composeFromText(id);
  const my = ++runId; const sj = p => { if (my === runId) setJob(p); };
  setJob({ id, running: true, startedAt: Date.now(), error: null, note: null, stage: 'Đang chuẩn bị file ghi âm', progress: 0 });
  let up = null;
  try {
    let mime = (audio.type || '').split(';')[0];
    if (!GEMINI_MIME.includes(mime)) { sj({ stage: 'Đang chuyển file sang MP3' }); audio = await toMp3(audio, p => sj({ progress: p })); mime = 'audio/mpeg'; }
    sj({ stage: `Đang gửi file ghi âm lên Gemini (${Math.ceil(audio.size / 1048576)} MB)`, progress: 0 });
    up = await G.upload(key, audio, mime, m.title.slice(0, 60), p => sj({ progress: p }));
    sj({ stage: 'Gemini đang nghe lại và gỡ băng, tách người nói', progress: -1 });
    let model = s.model;
    const saveModel = async md => { model = md; if (md !== s.model) await S.save({ model: md }); };
    const t = await G.withModel(key, s.model, saveModel, md => G.transcribe(key, md, up.part, m, S.tuDien(s), m.durationSec));
    m = await db.getMeeting(id);
    if (!m.diarized && !m.liveSegments) m.liveSegments = m.segments;
    const keep = Object.fromEntries(Object.entries(m.speakers || {}).filter(([k]) => t.segments.some(x => x.speaker === k)));
    m = { ...m, segments: applyMarkers(t.segments, m.markers || []), diarized: true, speakers: { ...t.names, ...keep } };
    if (my !== runId) return; await db.putMeeting(m);
    sj({ stage: 'Gemini đang soạn biên bản' });
    const r = await G.withModel(key, model, saveModel, md => G.compose(key, md, m, S.tuDien(s), s.chuTri, s.thuKy, (s.thanhPhan || '').split('\n').filter(x => x.trim()).join('; ')));
    if (my !== runId) return; await db.putMinutes(build(m, r.json, s));
    const n = new Set(m.segments.map(x => x.speaker)).size;
    sj({ running: false, note: `Gemini đã gỡ băng, tách ${n} người nói và soạn biên bản. Chạm vào tên người nói ở thẻ Lời thoại để sửa nếu chưa đúng.` });
  } catch (e) { sj({ running: false, error: e.message || String(e) }); }
  finally { if (up?.name) G.deleteFile(key, up.name); }
}
async function composeFromText(id) {
  const s = await S.load();
  if (s.khongGuiRaNgoai) return localMinutes(id);
  const key = await S.getApiKey();
  if (!key) { job = { id, running: false, error: 'Chưa có khóa Gemini. Anh vào Cài đặt nhập khóa trước.' }; route(); return; }
  const m = await db.getMeeting(id);
  if (!(m.segments || []).length) { job = { id, running: false, error: 'Chưa có lời thoại để soạn.' }; route(); return; }
  const my = ++runId; const sj = p => { if (my === runId) setJob(p); };
  setJob({ id, running: true, startedAt: Date.now(), error: null, note: null, stage: 'Gemini đang soạn biên bản', progress: -1 });
  try {
    let model = s.model;
    const r = await G.withModel(key, s.model, async md => { model = md; if (md !== s.model) await S.save({ model: md }); }, md => G.compose(key, md, m, S.tuDien(s), s.chuTri, s.thuKy, (s.thanhPhan || '').split('\n').filter(x => x.trim()).join('; ')));
    if (my !== runId) return; await db.putMinutes(build(m, r.json, s));
    sj({ running: false, note: `Đã soạn bằng ${model}. Anh đọc lại, sửa trực tiếp trên tờ biên bản.` });
  } catch (e) { sj({ running: false, error: e.message || String(e) }); }
}
async function localMinutes(id) {
  const s = await S.load(); const m = await db.getMeeting(id);
  const ai = extract(m);
  await db.putMinutes(build(m, ai, s));
  job = { id, running: false, error: null, note: `Đã lập biên bản từ lời thoại trên máy${ai.ket_luan.length ? `, tìm được ${ai.ket_luan.length} nội dung kết luận, giao việc` : ''}. Anh điền vào các chỗ đỏ trên tờ biên bản.` };
  route();
}

// ---------------- Cài đặt ----------------
async function viewSettings() {
  const s = await S.load(); const coKhoa = await S.hasApiKey();
  const F = [['coQuanChuQuan', 'Cơ quan chủ quản (vd UBND TỈNH THÁI NGUYÊN)'], ['tenBan', 'Tên cơ quan, đơn vị (vd SỞ XÂY DỰNG)'], ['kyHieu', 'Ký hiệu số biên bản (vd BB-SXD)'], ['diaDiem', 'Địa điểm họp thường lệ'],
    ['chuTri', 'Chủ trì: họ tên'], ['chuTriChucVu', 'Chủ trì: chức vụ'], ['thuKy', 'Thư ký: họ tên'], ['thuKyChucVu', 'Thư ký: chức vụ']];
  app.innerHTML = `<header class="top sm"><button class="icon" id="back" aria-label="Quay lại">${ICON.back}</button><div class="t-main"><b>Cài đặt</b></div></header>
  <div class="form">
    <div class="tog ${s.khongGuiRaNgoai ? 'on' : ''}"><div><b>Không gửi ra ngoài</b><div class="muted">Bật cho cuộc họp có thông tin công vụ hoặc mật. App chỉ ghi âm, không gửi gì cho Gemini và tắt chữ chạy trực tiếp (vì chữ chạy dùng dịch vụ nhận giọng nói của Apple hoặc Google). Biên bản được lập ngay trên máy từ các chỗ đánh dấu; chỗ thiếu thư ký điền tay.</div></div><label class="sw"><input type="checkbox" id="kg" ${s.khongGuiRaNgoai ? 'checked' : ''}><span></span></label></div>
    <div class="tog"><div><b>Chữ chạy trực tiếp khi họp</b><div class="muted">Dùng dịch vụ nhận giọng nói của trình duyệt. Chạy tốt nhất trên Chrome hoặc Edge ở laptop. Một số điện thoại không cho chạy cùng lúc với ghi âm.</div></div><label class="sw"><input type="checkbox" id="ct" ${s.chuTrucTiep ? 'checked' : ''}><span></span></label></div>
    <h3>Khóa Gemini API</h3>
    <p class="muted">Lấy khóa miễn phí tại Google AI Studio, mục Get API key, rồi dán vào ô dưới. Khóa được mã hóa và chỉ lưu trong trình duyệt của máy này.</p>
    <p class="err">Gói miễn phí cho phép Google dùng nội dung gửi lên và người của Google có thể đọc. Nếu đơn vị cần, có thể bật thanh toán cho khóa trong AI Studio để dùng gói trả phí.</p>
    <a class="link" href="https://aistudio.google.com/apikey" target="_blank" rel="noopener">Mở Google AI Studio</a>
    <input class="in" id="key" type="password" autocomplete="off" placeholder="${coKhoa ? 'Đã có khóa. Dán khóa mới để thay' : 'Dán khóa vào đây'}">
    <div class="row"><button class="btn primary" id="kt">Lưu và kiểm tra khóa</button>${coKhoa ? '<button class="btn" id="xk">Xóa khóa</button>' : ''}</div>
    <div id="kq"></div>
    <label class="lb">Mô hình soạn biên bản (để trống: app tự chọn)</label><input class="in" id="model" value="${esc(s.model)}" placeholder="Tự chọn"><div class="chips" id="models"></div>
    <h3>Thông tin đầu biên bản</h3>
    ${F.map(([k, l]) => `<label class="lb">${l}</label><input class="in" data-k="${k}" value="${esc(s[k])}">`).join('')}
    <label class="lb">Thành phần tham dự thường lệ (mỗi dòng: Đơn vị: Họ tên, chức vụ; Họ tên, chức vụ. Vd: Văn phòng: Nguyễn Văn A, Chánh Văn phòng). Đưa vào biên bản khi cuộc họp không giới thiệu đủ</label><textarea class="in" data-k="thanhPhan" rows="4">${esc(s.thanhPhan)}</textarea>
    <label class="lb">Nơi nhận (mỗi dòng một nơi)</label><textarea class="in" data-k="noiNhan" rows="3">${esc(s.noiNhan)}</textarea>
    <label class="lb">Các loại họp ở trang chủ (mỗi dòng một loại)</label><textarea class="in" data-k="loaiHop" rows="4">${esc(s.loaiHop)}</textarea>
    <label class="lb">Thuật ngữ, tên riêng của đơn vị (mỗi dòng một cụm, giúp Gemini nghe đúng)</label><textarea class="in" data-k="tuDien" rows="5">${esc(s.tuDien)}</textarea>
    <button class="btn primary wide" id="luu">Lưu thông tin</button>
    <p class="muted small">Bản web ${esc(window.APP_VERSION || '')}. Mã nguồn mở theo giấy phép GPL-3.0.</p>
  </div>`;
  $('#back').onclick = () => location.hash = '#/';
  $('#kg').onchange = async e => { await S.save({ khongGuiRaNgoai: e.target.checked }); route(); };
  $('#ct').onchange = async e => { await S.save({ chuTrucTiep: e.target.checked }); };
  $('#model').onchange = async e => { await S.save({ model: e.target.value.trim() }); };
  const kq = $('#kq');
  $('#kt').onclick = async () => {
    const v = $('#key').value.trim(); if (v) { await S.setApiKey(v); $('#key').value = ''; }
    const k = await S.getApiKey(); if (!k) { kq.innerHTML = '<p class="err">Chưa có khóa</p>'; return; }
    kq.innerHTML = '<p class="muted">Đang kiểm tra...</p>';
    try {
      const list = await G.listModels(k);
      kq.innerHTML = `<p class="ok">Khóa dùng được. Có ${list.length} mô hình.</p>`;
      $('#models').innerHTML = list.filter(n => /flash|pro/.test(n)).slice(0, 12).map(n => `<button class="chip lt ${n === $('#model').value ? 'on' : ''}" data-m="${esc(n)}">${esc(n)}</button>`).join('');
      $('#models').querySelectorAll('[data-m]').forEach(b => b.onclick = async () => { $('#model').value = b.dataset.m; await S.save({ model: b.dataset.m }); $('#models').querySelectorAll('.chip').forEach(x => x.classList.toggle('on', x === b)); });
    } catch (e) { kq.innerHTML = `<p class="err">${esc(e.message).replace(/\n/g, '<br>')}</p>`; }
  };
  $('#xk') && ($('#xk').onclick = async () => { await S.setApiKey(''); toast('Đã xóa khóa'); route(); });
  $('#luu').onclick = async () => { const p = {}; app.querySelectorAll('[data-k]').forEach(el => p[el.dataset.k] = el.value); await S.save(p); toast('Đã lưu'); };
}

// ---------------- Biểu tượng ----------------
const sv = d => `<svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${d}</svg>`;
const ICON = {
  gear: sv('<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>'),
  mic: sv('<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5 11a7 7 0 0 0 14 0M12 18v3"/>'),
  chev: sv('<path d="M9 6l6 6-6 6"/>'), back: sv('<path d="M15 6l-6 6 6 6"/>'),
  share: sv('<circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><path d="M8.6 13.5l6.8 4M15.4 6.5l-6.8 4"/>'),
  trash: sv('<path d="M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6M10 11v6M14 11v6"/>'),
  pause: sv('<path d="M9 5v14M15 5v14"/>'), play: sv('<path d="M7 5l12 7-12 7z" fill="currentColor"/>'),
};

// ---------------- Khởi động ----------------
window.addEventListener('beforeunload', e => { if (rec) { e.preventDefault(); e.returnValue = ''; } });
(async () => {
  persist();
  await recover();
  route();
  if ('serviceWorker' in navigator) {
    const reg = await navigator.serviceWorker.register('sw.js').catch(() => null);
    const offer = w => { if (!w || document.querySelector('.update')) return; const b = document.createElement('button'); b.className = 'update'; b.textContent = 'Có bản mới. Bấm để cập nhật'; b.onclick = () => w.postMessage('skip'); document.body.appendChild(b); };
    if (reg) { if (reg.waiting) offer(reg.waiting); reg.addEventListener('updatefound', () => { const w = reg.installing; w?.addEventListener('statechange', () => { if (w.state === 'installed' && navigator.serviceWorker.controller) offer(w); }); }); setInterval(() => reg.update().catch(() => { }), 30 * 60 * 1000); }
    let reloaded = false; navigator.serviceWorker.addEventListener('controllerchange', () => { if (!reloaded && !rec) { reloaded = true; location.reload(); } });
  }
})();
