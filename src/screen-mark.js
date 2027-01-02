document.getElementById('who').textContent = '● ' + (new URLSearchParams(location.search).get('who') || '');
document.getElementById('cut').onclick = () => dm.screenCut();
dm.settings().then((s) => { if (window.I18N) I18N.set(s.opt && s.opt.lang === 'en' ? 'en' : 'bn'); });
