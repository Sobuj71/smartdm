'use strict';
// নেটওয়ার্কের বাড়তি সেটিং: কোন ব্রাউজারের পরিচয় দেওয়া হবে, নিজের DNS, আর লেখা থেকে header
const dns = require('dns');
const net = require('net');

const CHROME = '(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const PROFILES = {
  chrome: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 ' + CHROME,
  edge: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 ' + CHROME + ' Edg/131.0.0.0',
  firefox: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0',
  safari: 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15',
};

let DNS_SERVER = '', resolver = null;
function setDns(server) {
  DNS_SERVER = net.isIP(String(server || '').trim()) ? String(server).trim() : '';
  resolver = null;
  if (DNS_SERVER) { resolver = new dns.Resolver({ timeout: 5000, tries: 2 }); resolver.setServers([DNS_SERVER]); }
}
const getDns = () => DNS_SERVER;
// http.request-এর lookup: নিজের DNS দিলে সেটা, না পেলে সিস্টেমেরটা (localhost ইত্যাদি)
function lookup(host, options, cb) {
  if (!resolver || net.isIP(host) || host === 'localhost') return dns.lookup(host, options, cb);
  resolver.resolve4(host, (err, list) => {
    if (err || !list.length) return dns.lookup(host, options, cb);
    if (options && options.all) return cb(null, list.map((address) => ({ address, family: 4 })));
    cb(null, list[0], 4);
  });
}

// "Name: value" লাইনে লাইনে লেখা থেকে header; ভুল লাইন বাদ
function parseHeaders(text) {
  const out = {};
  for (const line of String(text || '').split(/\r?\n/).slice(0, 30)) {
    const m = /^\s*([A-Za-z0-9!#$%&'*+.^_`|~-]{1,64})\s*:\s*(.+?)\s*$/.exec(line);
    if (!m || m[2].length > 4000 || /[\u0000-\u001f]/.test(m[2])) continue;
    if (/^(host|content-length|transfer-encoding|connection|range)$/i.test(m[1])) continue; // ডাউনলোডের নিজের হিসাব নষ্ট হয়
    const key = /^user-agent$/i.test(m[1]) ? 'User-Agent' : /^referer$/i.test(m[1]) ? 'Referer' : /^cookie$/i.test(m[1]) ? 'Cookie' : /^authorization$/i.test(m[1]) ? 'Authorization' : m[1];
    out[key] = m[2];
  }
  return out;
}
const headerText = (h) => Object.entries(h || {}).map(([k, v]) => k + ': ' + v).join('\n');

module.exports = { PROFILES, setDns, getDns, lookup, parseHeaders, headerText };
