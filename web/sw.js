// Lưu sẵn giao diện để mở được cả khi mất mạng. Mỗi bản mới đổi số phiên bản, app hiện nút cập nhật.
const V = '__V__';
const CACHE = 'tro-ly-hop-' + V;
const FILES = ['./', 'index.html', 'manifest.webmanifest', 'css/app.css?v=' + V, 'js/app.js?v=' + V, 'js/app.js', 'js/db.js', 'js/settings.js', 'js/recorder.js',
  'js/gemini.js', 'js/loctu.js', 'js/minutes.js', 'js/docx.js', 'js/extract.js', 'js/lame.min.js', 'icons/icon.svg', 'icons/icon-192.png', 'icons/apple-touch-icon.png',
  'fonts/bevietnampro_regular.ttf', 'fonts/bevietnampro_semibold.ttf', 'fonts/bevietnampro_bold.ttf',
  'fonts/tinos_regular.ttf', 'fonts/tinos_bold.ttf', 'fonts/tinos_italic.ttf', 'fonts/tinos_bolditalic.ttf'];
self.addEventListener('install', e => e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES.map(f => new Request(f, { cache: 'reload' }))))));
self.addEventListener('activate', e => e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k.startsWith('tro-ly-hop-') && k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim())));
self.addEventListener('message', e => { if (e.data === 'skip') self.skipWaiting(); });
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url);
  if (e.request.method !== 'GET' || u.origin !== location.origin) return; // không chặn yêu cầu gửi Gemini
  e.respondWith(caches.match(e.request, { ignoreSearch: u.pathname.endsWith('/') }).then(r => r || fetch(e.request)));
});
