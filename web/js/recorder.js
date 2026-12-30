// Ghi âm trong trình duyệt: lấy âm thanh micro, hạ về 16 kHz một kênh, nén MP3 32 kbps ngay khi ghi
// (khoảng 14 MB mỗi giờ), lưu từng đoạn 5 giây vào máy để không mất bản ghi nếu trình duyệt bị đóng.
// Chữ chạy trực tiếp dùng dịch vụ nhận giọng nói của trình duyệt (Web Speech API, tiếng Việt).
import { db } from './db.js';
/* global lamejs */

export class Recorder {
  constructor(mid, cb) { this.mid = mid; this.cb = cb; this.samples = 0; this.paused = false; this.seq = 0; this.buf = []; this.left = new Float32Array(0); this.t = 0; this.live = false; }

  async start({ live }) {
    this.stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true, channelCount: 1 } });
    const AC = window.AudioContext || window.webkitAudioContext;
    this.ctx = new AC();
    if (this.ctx.state === 'suspended') await this.ctx.resume();
    const src = this.ctx.createMediaStreamSource(this.stream);
    this.an = this.ctx.createAnalyser(); this.an.fftSize = 1024; src.connect(this.an);
    this.proc = this.ctx.createScriptProcessor(4096, 1, 1);
    src.connect(this.proc); this.proc.connect(this.ctx.destination);
    this.ratio = this.ctx.sampleRate / 16000;
    this.enc = new lamejs.Mp3Encoder(1, 16000, 32);
    this.proc.onaudioprocess = e => { if (!this.paused && !this.stopped) this.feed(e.inputBuffer.getChannelData(0)); };
    this.flusher = setInterval(() => this.flush(), 5000);
    this.levelTimer = setInterval(() => this.level(), 100);
    await this.wake();
    this.onVis = () => { if (document.visibilityState === 'visible') this.wake(); };
    document.addEventListener('visibilitychange', this.onVis);
    if (live) this.startSpeech();
  }

  feed(x) {
    // ghép phần dư của lần trước, lấy trung bình từng cửa sổ để hạ tần số lấy mẫu
    const a = new Float32Array(this.left.length + x.length); a.set(this.left); a.set(x, this.left.length);
    const out = new Int16Array(Math.floor((a.length - this.t) / this.ratio) + 1);
    let n = 0, t = this.t;
    while (t + this.ratio <= a.length) {
      const i0 = Math.floor(t), i1 = Math.floor(t + this.ratio); let s = 0;
      for (let i = i0; i < i1; i++) s += a[i];
      const v = Math.max(-1, Math.min(1, s / Math.max(1, i1 - i0)));
      out[n++] = v < 0 ? v * 32768 : v * 32767; t += this.ratio;
    }
    const k = Math.floor(t); this.left = a.slice(k); this.t = t - k;
    const pcm = out.subarray(0, n); this.samples += n;
    for (let i = 0; i < pcm.length; i += 1152) { const mp3 = this.enc.encodeBuffer(pcm.subarray(i, i + 1152)); if (mp3.length) this.buf.push(new Uint8Array(mp3)); }
  }

  async flush() {
    if (!this.buf.length) return;
    const b = new Blob(this.buf, { type: 'audio/mpeg' }); this.buf = [];
    await db.putChunk(this.mid, this.seq++, b);
    this.cb.onSaved?.(this.seconds);
  }
  get seconds() { return this.samples / 16000; }

  level() {
    if (!this.an) return;
    const d = new Float32Array(this.an.fftSize); this.an.getFloatTimeDomainData(d);
    let e = 0; for (const v of d) e += v * v;
    this.cb.onLevel?.(this.paused ? 0.02 : Math.min(1, Math.max(0.02, Math.sqrt(e / d.length) * 6)), this.seconds);
  }

  async wake() { try { if ('wakeLock' in navigator && !this.stopped) this.lock = await navigator.wakeLock.request('screen'); } catch { } }

  setPaused(p) {
    this.paused = p;
    if (this.sr) { if (p) { this.srWanted = false; try { this.sr.stop(); } catch { } } else { this.srWanted = true; this.srStart(); } }
  }

  startSpeech() {
    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SR) { this.cb.onSpeechError?.('Trình duyệt này không có chép chữ trực tiếp. Bản ghi vẫn được lưu, Gemini sẽ gỡ băng sau khi họp.'); return; }
    this.sr = new SR(); this.sr.lang = 'vi-VN'; this.sr.continuous = true; this.sr.interimResults = true;
    this.srWanted = true; this.fails = 0; let segStart = null;
    this.sr.onresult = e => {
      this.fails = 0;
      for (let i = e.resultIndex; i < e.results.length; i++) {
        const r = e.results[i], text = r[0].transcript.trim();
        if (segStart === null) segStart = Math.max(0, this.seconds - 2);
        if (r.isFinal) { if (text) this.cb.onSeg?.({ start: segStart, end: this.seconds, text }); segStart = null; this.cb.onPartial?.(''); }
        else this.cb.onPartial?.(text);
      }
    };
    this.sr.onerror = e => {
      if (['not-allowed', 'service-not-allowed', 'audio-capture', 'language-not-supported'].includes(e.error)) {
        this.srWanted = false;
        this.cb.onSpeechError?.('Trình duyệt không cho chép chữ trực tiếp (' + e.error + '). Bản ghi vẫn được lưu, Gemini sẽ gỡ băng sau khi họp.');
      }
    };
    this.sr.onend = () => { if (this.srWanted && !this.stopped && !this.paused) { if (++this.fails > 20) { this.srWanted = false; this.cb.onSpeechError?.('Chép chữ trực tiếp bị ngắt nhiều lần nên đã tắt. Bản ghi vẫn được lưu.'); return; } setTimeout(() => this.srStart(), 300); } };
    this.srStart();
  }
  srStart() { try { this.sr.start(); } catch { } }

  async stop() {
    this.stopped = true; this.srWanted = false;
    try { this.sr?.stop(); } catch { }
    clearInterval(this.flusher); clearInterval(this.levelTimer);
    document.removeEventListener('visibilitychange', this.onVis);
    try { this.proc.disconnect(); } catch { }
    this.stream?.getTracks().forEach(t => t.stop());
    try { await this.ctx.close(); } catch { }
    const last = this.enc?.flush(); if (last?.length) this.buf.push(new Uint8Array(last));
    await this.flush();
    try { await this.lock?.release(); } catch { }
    return this.seconds;
  }
}

/** Đổi file âm thanh bất kỳ (m4a, webm...) sang MP3 16 kHz một kênh để gửi Gemini. */
export async function toMp3(blob, onProgress) {
  const AC = window.AudioContext || window.webkitAudioContext;
  const ctx = new AC();
  const audio = await ctx.decodeAudioData(await blob.arrayBuffer());
  ctx.close?.();
  const len = Math.ceil(audio.duration * 16000);
  const off = new OfflineAudioContext(1, len, 16000);
  const s = off.createBufferSource(); s.buffer = audio; s.connect(off.destination); s.start();
  const r = await off.startRendering();
  const f = r.getChannelData(0); const enc = new lamejs.Mp3Encoder(1, 16000, 32); const out = [];
  const step = 1152 * 50;
  for (let i = 0; i < f.length; i += step) {
    const part = f.subarray(i, i + step); const pcm = new Int16Array(part.length);
    for (let k = 0; k < part.length; k++) { const v = Math.max(-1, Math.min(1, part[k])); pcm[k] = v < 0 ? v * 32768 : v * 32767; }
    for (let k = 0; k < pcm.length; k += 1152) { const b = enc.encodeBuffer(pcm.subarray(k, k + 1152)); if (b.length) out.push(new Uint8Array(b)); }
    onProgress?.(i / f.length);
    if (i % (step * 20) === 0) await new Promise(r => setTimeout(r));
  }
  const l = enc.flush(); if (l.length) out.push(new Uint8Array(l));
  return new Blob(out, { type: 'audio/mpeg' });
}
