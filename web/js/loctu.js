// Bỏ từ tục, chửi thề, lời lẽ phản cảm khỏi lời thoại và văn bản.
const TU = ['địt con mẹ', 'địt mẹ nó', 'đụ má nó', 'đù má nó', 'mẹ cha nó', 'địt mẹ', 'đụ má', 'đụ mẹ', 'đù má', 'đéo mẹ', 'con mẹ mày', 'con mẹ nó', 'mẹ kiếp', 'mả mẹ', 'mả cha', 'thằng chó', 'đồ chó', 'chó chết', 'chó má', 'óc chó', 'khốn nạn', 'đồ khốn', 'mất dạy', 'vãi cả lồn', 'vãi lồn', 'vãi đái', 'vãi chưởng', 'vãi cứt', 'ngu như bò', 'ngu như chó', 'đồ ngu', 'thằng ngu', 'chết mẹ', 'mẹ nó', 'cái đéo', 'địt', 'đụ', 'đéo', 'đếch', 'lồn', 'buồi', 'cặc', 'cứt', 'đĩ', 'đm', 'đmm', 'đcm', 'vcl', 'vkl', 'clgt', 'cmn'];
const esc = s => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&').replace(/ /g, '\\s+');
const RE = new RegExp('(?<![\\p{L}\\p{N}])(' + TU.slice().sort((a, b) => b.length - a.length).map(esc).join('|') + ')(?![\\p{L}\\p{N}])', 'giu');
export function sach(t) {
  if (!t || !t.trim()) return t || '';
  const x = t.replace(RE, '');
  if (x === t) return t;
  const r = x.replace(/[ \t]{2,}/g, ' ').replace(/\s+([,.;:!?])/g, '$1').replace(/([,;:])\s*([,.;:!?])/g, '$2').replace(/^[\s,;:.!?]+/, '').trim();
  return /^\p{Lu}/u.test(t) ? r.charAt(0).toUpperCase() + r.slice(1) : r;
}
