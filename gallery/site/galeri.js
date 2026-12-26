// Sedir theme gallery: filters live in the address bar, so a filtered view can be shared.
(() => {
const $ = s => document.querySelector(s);
const API = 'api/';
let lang = localStorage.getItem('sedir-lang') || (navigator.language.startsWith('tr') ? 'tr' : 'en');
let data = null, counts = {}, mine = new Set();
const voter = localStorage.getItem('sedir-voter') || (() => {
  const id = (crypto.randomUUID ? crypto.randomUUID() : Date.now().toString(36) + Math.random().toString(36).slice(2));
  localStorage.setItem('sedir-voter', id); return id; })();
const st = {q: '', type: '', fam: '', tone: '', src: '', sort: 'pop'};
const T = (tr, en) => lang === 'tr' ? tr : en;
const nm = o => (o && (o[lang] || o.tr || o.en)) || '';
const esc = s => String(s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const heart = '<svg viewBox="0 0 24 24"><path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z"/></svg>';
const SOURCES = {builtin: ['Sedir’de yüklü', 'Built in'], pack: ['İndirilebilir', 'Download'], community: ['Topluluk', 'Community']};
const TONES = {koyu: ['Koyu', 'Dark'], acik: ['Açık', 'Light']};

function readHash() {
  const p = new URLSearchParams(location.hash.slice(1));
  for (const k of Object.keys(st)) if (p.has(k)) st[k] = p.get(k);
  $('#q').value = st.q; $('#sort').value = st.sort;
}
function writeHash() {
  const p = new URLSearchParams();
  for (const [k, v] of Object.entries(st)) if (v && !(k === 'sort' && v === 'pop')) p.set(k, v);
  history.replaceState(null, '', p.toString() ? '#' + p : location.pathname);
}
function srcOf(t) { return t.community ? 'community' : t.source; }

function chips() {
  const L = data.labels;
  const chip = (key, val, label) => `<button type="button" class="chip" data-k="${key}" data-v="${val}" aria-pressed="${st[key] === val}">${esc(label)}</button>`;
  $('#types').innerHTML = chip('type', '', T('Tüm türler', 'All types')) + Object.entries(L.types).map(([k, v]) => chip('type', k, T(v[0], v[1]))).join('');
  $('#families').innerHTML = Object.entries(L.families).map(([k, v]) =>
    `<button type="button" class="swatch" data-k="fam" data-v="${k}" aria-pressed="${st.fam === k}" title="${esc(T(v[0], v[1]))}" aria-label="${esc(T(v[0], v[1]))}" style="background:${v[2]}"></button>`).join('');
  $('#tones').innerHTML = Object.entries(TONES).map(([k, v]) => chip('tone', k, T(v[0], v[1]))).join('');
  $('#sources').innerHTML = Object.entries(SOURCES).filter(([k]) => k !== 'community' || data.themes.some(t => t.community))
    .map(([k, v]) => chip('src', k, T(v[0], v[1]))).join('');
}

function visible() {
  const q = st.q.trim().toLocaleLowerCase('tr');
  let list = data.themes.filter(t => (!st.type || t.type === st.type) && (!st.fam || t.families.includes(st.fam))
    && (!st.tone || t.tone === st.tone) && (!st.src || srcOf(t) === st.src)
    && (!q || (nm(t.name) + ' ' + t.id + ' ' + (t.author || '')).toLocaleLowerCase('tr').includes(q)));
  const by = {pop: (a, b) => (counts[b.id] || 0) - (counts[a.id] || 0) || b.added.localeCompare(a.added),
              new: (a, b) => b.added.localeCompare(a.added) || nm(a.name).localeCompare(nm(b.name), lang),
              az: (a, b) => nm(a.name).localeCompare(nm(b.name), lang)};
  return list.sort(by[st.sort] || by.pop);
}

function render() {
  const list = visible(), L = data.labels;
  $('#grid').innerHTML = list.map(t => `<article class="card"><button type="button" class="pic" data-open="${t.id}" aria-label="${esc(nm(t.name))}">
      <img src="${t.preview}" alt="" loading="lazy" width="1280" height="720"><span class="tag${t.community ? ' com' : ''}">${esc(t.community ? T('Topluluk', 'Community') : T(L.types[t.type][0], L.types[t.type][1]))}</span></button>
    <div class="meta"><h3>${esc(nm(t.name))}</h3><span class="dots">${t.colors.map(c => `<i style="background:${c}"></i>`).join('')}</span>
      <button type="button" class="like" data-like="${t.id}" aria-pressed="${mine.has(t.id)}" aria-label="${T('Beğen', 'Like')}">${heart}<span>${counts[t.id] || 0}</span></button></div>
    <div class="sub">${esc(T(SOURCES[srcOf(t)][0], SOURCES[srcOf(t)][1]))}${t.author && t.author !== 'Sedir' ? ' · ' + esc(t.author) : ''}</div></article>`).join('');
  $('#empty').hidden = list.length > 0;
  $('#count').textContent = T(`${list.length} tema`, `${list.length} theme${list.length === 1 ? '' : 's'}`);
  $('#clear').hidden = !(st.q || st.type || st.fam || st.tone || st.src);
  document.querySelectorAll('[data-k]').forEach(b => b.setAttribute('aria-pressed', String(st[b.dataset.k] === b.dataset.v && (b.dataset.v !== '' || b.dataset.k === 'type'))));
  writeHash();
}

async function vote(id) {
  const on = !mine.has(id);
  on ? mine.add(id) : mine.delete(id);
  counts[id] = Math.max(0, (counts[id] || 0) + (on ? 1 : -1));
  sync(id);
  try {
    const r = await fetch(API + 'oy.php', {method: 'POST', body: new URLSearchParams({tema: id, oylayan: voter, islem: on ? 'ver' : 'geri'})});
    const j = await r.json();
    if (j.ok) counts[id] = j.sayi; else throw j;
  } catch (e) { on ? mine.delete(id) : mine.add(id); counts[id] = Math.max(0, (counts[id] || 0) + (on ? -1 : 1)); }
  sync(id);
}
function sync(id) {
  document.querySelectorAll(`[data-like="${id}"]`).forEach(b => { b.setAttribute('aria-pressed', String(mine.has(id))); b.querySelector('span').textContent = counts[id] || 0; });
}

function open(id) {
  const t = data.themes.find(x => x.id === id), L = data.labels;
  if (!t) return;
  const fam = t.families.map(f => T(L.families[f][0], L.families[f][1])).join(', ');
  const size = t.size ? (t.size / 1048576).toFixed(1) + ' MB' : '';
  $('#detailBody').innerHTML = `<img src="${t.preview}" alt="">
   <div class="dinfo"><div><div class="eyebrow"><i></i>${esc(T(L.types[t.type][0], L.types[t.type][1]).toLocaleUpperCase(lang))}</div>
     <h2>${esc(nm(t.name))}</h2>
     <div class="facts"><span>${T('Hazırlayan', 'By')}</span><b>${esc(t.author || 'Sedir')}</b><span>${T('Renk', 'Colour')}</span><b>${esc(fam)}</b>
       ${size ? `<span>${T('Boyut', 'Size')}</span><b>${size}</b>` : ''}${t.license ? `<span>${T('Lisans', 'Licence')}</span><b>${esc(t.license)}</b>` : ''}</div>
     <div class="actions"><button type="button" class="like" data-like="${t.id}" aria-pressed="${mine.has(t.id)}">${heart}<span>${counts[t.id] || 0}</span></button>
       ${t.file ? `<a class="ghost" href="${t.file}" download>${T('.sedirtema indir', 'Download .sedirtema')} ↓</a>` : ''}</div></div>
     <div class="how"><b>${T('TV’de kur', 'Install on the TV')}</b><ol>${t.source === 'builtin'
       ? `<li>${T('Sedir’de bu tema hazır.', 'This theme comes with Sedir.')}</li><li>${T('Ayarlar › Tema Galerisi’nde seç ve OK’e bas.', 'Pick it in Settings › Theme Gallery and press OK.')}</li>`
       : `<li>${T('Sedir’i aç: Ayarlar › Tema Galerisi.', 'Open Sedir: Settings › Theme Gallery.')}</li><li>${T('Temayı seç, Kur’a bas. Dosya doğrulanıp kurulur.', 'Pick the theme and press Install. The file is verified, then installed.')}</li>`}</ol></div></div>`;
  $('#detail').showModal();
}

function texts() {
  document.documentElement.lang = lang;
  document.querySelectorAll('[data-en]').forEach(e => { if (!e.dataset.tr) e.dataset.tr = e.textContent; e.textContent = lang === 'en' ? e.dataset.en : e.dataset.tr; });
  document.querySelectorAll('[data-en-placeholder]').forEach(e => { if (!e.dataset.trPlaceholder) e.dataset.trPlaceholder = e.placeholder; e.placeholder = lang === 'en' ? e.dataset.enPlaceholder : e.dataset.trPlaceholder; });
  $('#lang').textContent = lang === 'tr' ? 'EN' : 'TR';
  if (data) { chips(); render(); }
}

document.addEventListener('click', e => {
  const k = e.target.closest('[data-k]'), like = e.target.closest('[data-like]'), op = e.target.closest('[data-open]');
  if (k) { st[k.dataset.k] = st[k.dataset.k] === k.dataset.v ? '' : k.dataset.v; render(); }
  else if (like) vote(like.dataset.like);
  else if (op) open(op.dataset.open);
});
$('#q').addEventListener('input', e => { st.q = e.target.value; render(); });
$('#sort').addEventListener('change', e => { st.sort = e.target.value; render(); });
$('#clear').addEventListener('click', () => { Object.assign(st, {q: '', type: '', fam: '', tone: '', src: ''}); $('#q').value = ''; render(); });
$('#lang').addEventListener('click', () => { lang = lang === 'tr' ? 'en' : 'tr'; localStorage.setItem('sedir-lang', lang); texts(); });
$('#detail').addEventListener('click', e => { if (e.target === $('#detail')) $('#detail').close(); });

const fileIn = document.querySelector('.file input');
fileIn.addEventListener('change', () => { const f = fileIn.files[0]; fileIn.nextElementSibling.textContent = f ? `${f.name} · ${(f.size / 1048576).toFixed(1)} MB` : T('.sedirtema dosyası seç', 'Choose a .sedirtema file'); });
$('#form').addEventListener('submit', async e => {
  e.preventDefault();
  const out = $('#result'), btn = e.target.querySelector('button[type=submit]');
  const f = fileIn.files[0];
  if (f && f.size > 30e6) { out.className = 'err'; out.textContent = T('Tema en çok 30 MB olabilir.', 'A theme can be 30 MB at most.'); return; }
  btn.disabled = true; out.className = ''; out.textContent = T('Gönderiliyor…', 'Sending…');
  try {
    const r = await fetch(API + 'gonder.php', {method: 'POST', body: new FormData(e.target)});
    const j = await r.json();
    if (!j.ok) throw j;
    out.className = 'ok';
    out.textContent = T(`Teşekkürler! İnceleme kodun: ${j.kod}. Güvenlik denetiminden geçince galeride yayınlanır.`, `Thank you! Your review code: ${j.kod}. It appears here once it passes the security check.`);
    e.target.reset(); fileIn.dispatchEvent(new Event('change'));
  } catch (err) { out.className = 'err'; out.textContent = err && (lang === 'tr' ? err.hata : err.error) || T('Gönderilemedi, sonra tekrar dene.', 'Could not send; try again later.'); }
  btn.disabled = false;
});

readHash();
texts();
Promise.all([fetch('index.json').then(r => r.json()), fetch(API + 'oy.php?oylayan=' + encodeURIComponent(voter)).then(r => r.json()).catch(() => ({}))])
  .then(([idx, v]) => { data = idx; counts = v.sayilar || {}; mine = new Set(v.benim || []); chips(); render(); })
  .catch(() => { $('#empty').hidden = false; $('#empty').textContent = T('Galeri yüklenemedi.', 'The gallery could not load.'); });
})();
