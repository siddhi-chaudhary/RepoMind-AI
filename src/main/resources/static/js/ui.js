/*/* All content is inserted as text nodes, so repository data can never become markup. */
export function h(tag, props = {}, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(props || {})) {
    if (value === null || value === undefined || value === false) continue;
    if (key.startsWith('on')) el.addEventListener(key.slice(2), value);
    else if (key === 'class') el.className = value;
    else if (key === 'value') el.dataset.value = value;
    else el.setAttribute(key, value === true ? '' : value);
  }
  el.append(...children.flat(Infinity).filter(c => c !== null && c !== undefined && c !== false));
  if (props && props.value !== undefined && props.value !== null) el.value = props.value;
  return el;
}

export function toast(message) {
  const el = h('div', {}, message);
  document.getElementById('toast').append(el);
  setTimeout(() => el.remove(), 6000);
}

/** Runs an action, disabling the control meanwhile and reporting failures. */
export async function run(control, action) {
  if (control) control.disabled = true;
  try { await action(); }
  catch (e) { toast(e.message); }
  finally { if (control) control.disabled = false; }
}

export const button = (label, action, cls = '') =>
    h('button', { type: 'button', class: cls, onclick: e => run(e.currentTarget, action) }, label);

export function form(onSubmit, ...children) {
  return h('form', { onsubmit: e => {
      e.preventDefault();
      const data = Object.fromEntries(new FormData(e.target));
      run(e.submitter, () => onSubmit(data, e.target));
    } }, ...children);
}

export const field = (label, name, props = {}) => h('label', {}, label, h('input', { name, ...props }));

export function select(label, name, options, value, props = {}) {
  const el = h('select', { name, ...props }, options.map(o => {
    const [v, text] = Array.isArray(o) ? o : [o, o];
    return h('option', { value: v }, text);
  }));
  if (value !== undefined && value !== null) el.value = value;
  return h('label', {}, label, el);
}

export const badge = text => h('span', { class: `badge ${text}` }, text);
export const empty = (...c) => h('div', { class: 'empty' }, ...c);
export const notice = (text, cls = '', ...extra) => h('div', { class: `notice ${cls}` }, text, ...extra);
export const card = (title, ...c) => h('section', { class: 'card' }, title && h('h2', {}, title), ...c);
export const page = (title, subtitle, ...c) =>
    [h('header', { class: 'page' }, h('h1', {}, title), h('div', { class: 'muted' }, subtitle)), ...c];
export const when = iso => iso ? new Date(iso).toLocaleString() : 'never';
export const short = sha => sha ? sha.slice(0, 7) : '-';

const KEYWORDS = new Set(('abstract and as async await boolean break case catch class const continue def default delete do double elif else enum export extends false final finally float for from function if implements import in instanceof int interface let long new not null or package pass private protected public raise record return static super switch this throw throws true try var void while with yield None True False self '
    + 'SELECT FROM WHERE INSERT INTO UPDATE DELETE CREATE TABLE JOIN ON AND OR NOT NULL PRIMARY KEY').split(' '));

/** Small line-based highlighter. Returns one array of nodes per line. */
export function highlight(source, language) {
  const hash = ['PYTHON', 'YAML'].includes(language);
  const comment = hash ? '#.*' : language === 'SQL' ? '--.*' : '\\/\\/.*';
  const pattern = new RegExp(`(${comment})|(\\/\\*)|("(?:\\\\.|[^"\\\\])*"|'(?:\\\\.|[^'\\\\])*')|\\b(\\d+(?:\\.\\d+)?)\\b|([A-Za-z_]\\w*)`, 'g');
  const plain = ['MARKDOWN', 'TEXT'].includes(language);
  let inBlock = false;
  return source.split('\n').map(line => {
    if (plain || line.length > 1000) return [line];
    const out = [];
    let at = 0;
    const span = (cls, text) => out.push(h('span', { class: cls }, text));
    if (inBlock) {
      const end = line.indexOf('*/');
      if (end < 0) { span('c', line); return out; }
      span('c', line.slice(0, end + 2)); at = end + 2; inBlock = false;
    }
    pattern.lastIndex = at;
    let m;
    while ((m = pattern.exec(line))) {
      out.push(line.slice(at, m.index));
      at = pattern.lastIndex;
      if (m[1]) span('c', m[1]);
      else if (m[2]) {
        const end = line.indexOf('*/', at);
        const stop = end < 0 ? line.length : end + 2;
        span('c', line.slice(m.index, stop));
        inBlock = end < 0; at = pattern.lastIndex = stop;
      } else if (m[3]) span('s', m[3]);
      else if (m[4]) span('n', m[4]);
      else if (KEYWORDS.has(m[5])) span('k', m[5]);
      else out.push(m[5]);
    }
    out.push(line.slice(at));
    return out;
  });
}

export function codeView(source, language, start = 0, end = 0) {
  const SIZE = 1500;
  const lines = highlight(source, language);
  const box = h('div', { class: 'code', tabindex: '0', 'aria-label': 'Source code' });
  const draw = from => {
    const rows = lines.slice(from, from + SIZE).map((nodes, i) => {
      const n = from + i + 1;
      return h('div', { class: `ln${n >= start && n <= end ? ' hit' : ''}`, 'data-line': n }, h('b', {}, String(n)), h('span', {}, ...nodes));
    });
    box.replaceChildren(
        ...(from > 0 ? [button(`Show lines before ${from + 1}`, () => draw(Math.max(0, from - SIZE)))] : []),
        ...rows,
        ...(from + SIZE < lines.length ? [button(`Show lines after ${from + SIZE}`, () => draw(from + SIZE))] : []));
  };
  draw(start > SIZE ? Math.floor((start - 1) / SIZE) * SIZE : 0);
  if (start) setTimeout(() => {
    const row = box.querySelector(`[data-line="${start}"]`);
    if (row) box.scrollTop += row.getBoundingClientRect().top - box.getBoundingClientRect().top - 80;
  });
  return box;
}
