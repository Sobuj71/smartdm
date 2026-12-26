'use strict';
// লিংকের বিশেষ ধরন: FTP, arXiv-এর পেপার আর GitHub/HuggingFace-এর মিরর
let MIRRORS = { github: '', hf: '' };
function setMirrors(m) {
  MIRRORS = { github: String((m && m.github) || '').trim().replace(/\/+$/, ''), hf: String((m && m.hf) || '').trim().replace(/\/+$/, '') };
}

const isFtp = (u) => /^s?ftp:\/\//i.test(u || '');

// arxiv.org-এর যেকোনো পেপার পাতা থেকে PDF-এর ঠিকানা
const ARXIV = /^https?:\/\/(?:www\.|export\.)?arxiv\.org\/(?:abs|pdf|html)\/((?:\d{4}\.\d{4,5}|[a-z-]+(?:\.[A-Z]{2})?\/\d{7})(?:v\d+)?)(?:\.pdf)?\/?(?:[?#].*)?$/;
function arxiv(u) {
  const m = ARXIV.exec(u || '');
  return m ? { id: m[1], url: 'https://arxiv.org/pdf/' + m[1], abs: 'https://arxiv.org/abs/' + m[1] } : null;
}
function arxivTitle(html) {
  const m = /<meta\s+name="citation_title"\s+content="([^"]*)"/i.exec(html || '');
  if (!m) return '';
  return m[1].replace(/&amp;/g, '&').replace(/&#39;|&#x27;/g, "'").replace(/&quot;/g, '"').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/\s+/g, ' ').trim().slice(0, 150);
}

// GitHub-এর রিলিজ/আর্কাইভ/raw ফাইল আর HuggingFace-এর লিংক নিজের দেওয়া মিরর দিয়ে
function mirror(u) {
  if (MIRRORS.github && /^https:\/\/(github\.com\/[^/]+\/[^/]+\/(releases\/download|archive|raw)\/|raw\.githubusercontent\.com\/)/i.test(u)) return MIRRORS.github + '/' + u;
  if (MIRRORS.hf && /^https:\/\/huggingface\.co\//i.test(u)) return MIRRORS.hf + u.slice('https://huggingface.co'.length);
  return u;
}
// মিরর অন্য কারও সার্ভার: সেখানে লগইনের কুকি বা পাসওয়ার্ড যায় না
const isMirror = (u) => [MIRRORS.github, MIRRORS.hf].some((m) => m && String(u).startsWith(m + '/'));

module.exports = { setMirrors, isFtp, arxiv, arxivTitle, mirror, isMirror };
