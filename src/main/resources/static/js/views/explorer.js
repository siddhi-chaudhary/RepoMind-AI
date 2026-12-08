import { api } from '../api.js';
import { h, card, page, empty, button, select, codeView, short } from '../ui.js';

export async function repoPicker(id) {
  const [repos, prefs] = await Promise.all([api('/api/repositories'), api('/api/settings/preferences')]);
  const chosen = repos.find(r => r.id === Number(id)) || repos.find(r => r.id === prefs.defaultRepositoryId) || repos[0];
  return { repos, prefs, chosen };
}
export const options = repos => repos.map(r => [r.id, `${r.owner}/${r.name}`]);
export const needRepo = title => page(title, '', card(null, empty('Import a repository first on the ', h('a', { href: '#/repositories' }, 'Repositories'), ' page.')));

function tree(files, repoId, current) {
  const root = new Map();
  for (const f of files) {
    const parts = f.path.split('/');
    let level = root;
    parts.slice(0, -1).forEach(dir => {
      if (!(level.get(dir) instanceof Map)) level.set(dir, new Map());
      level = level.get(dir);
    });
    level.set(parts.at(-1), f);
  }
  const open = current ? current.path.split('/') : [];
  const draw = (level, depth) => [...level.entries()]
    .sort(([a, x], [b, y]) => (y instanceof Map) - (x instanceof Map) || a.localeCompare(b))
    .map(([name, node]) => {
      if (!(node instanceof Map)) {
        return h('button', { type: 'button', title: node.path, class: current?.id === node.id ? 'on' : '', onclick: () => location.hash = `#/explorer/${repoId}/${node.id}` }, name);
      }
      const kids = h('div', { class: 'kids' });
      const toggle = h('button', { type: 'button', 'aria-expanded': 'false' }, `▸ ${name}/`);
      const flip = () => {
        const expand = !kids.childElementCount; // children are built only when first opened
        kids.replaceChildren(...(expand ? draw(node, depth + 1) : []));
        toggle.textContent = `${expand ? '▾' : '▸'} ${name}/`;
        toggle.setAttribute('aria-expanded', String(expand));
      };
      toggle.addEventListener('click', flip);
      if (open[depth] === name) flip();
      return h('div', {}, toggle, kids);
    });
  return h('div', { class: 'tree card' }, draw(root, 0));
}

export async function explorer([repoId, fileId, start, end]) {
  const { repos, chosen } = await repoPicker(repoId);
  if (!chosen) return needRepo('Explorer');
  const files = await api(`/api/repositories/${chosen.id}/files`);
  const current = files.find(f => f.id === Number(fileId));
  const file = current && await api(`/api/repositories/${chosen.id}/files/${current.id}`);
  const picker = select('Repository', 'repo', options(repos), chosen.id);
  picker.querySelector('select').addEventListener('change', e => location.hash = `#/explorer/${e.target.value}`);

  const viewer = file ? h('div', {},
    h('div', { class: 'between' }, h('div', {}, h('h2', {}, file.path.split('/').pop()), h('div', { class: 'mono muted' }, file.path),
      h('div', { class: 'muted' }, `${file.language}, ${current.lineCount} lines, commit ${short(file.commitSha)}`)),
      h('div', { class: 'row' }, h('a', { href: `#/assistant/${chosen.id}/new/${file.id}` }, 'Ask about this file'),
        h('a', { href: `#/reviews/${chosen.id}/FILE/${encodeURIComponent(file.path)}` }, 'Review this file'))),
    file.symbols.length > 0 && h('details', {}, h('summary', {}, `Structure (${file.symbols.length} symbols, ${file.imports.length} imports)`),
      file.packageName && h('p', { class: 'mono' }, `package ${file.packageName}`),
      h('pre', {}, [...file.imports.map(i => `import ${i}`), ...file.symbols].join('\n'))),
    codeView(file.content, file.language, Number(start) || 0, Number(end) || Number(start) || 0))
    : card(null, empty(files.length ? 'Select a file from the tree.' : 'No files indexed. Index this repository on the Repositories page.'));

  return page('Repository explorer', `${chosen.owner}/${chosen.name}`, picker,
    h('div', { class: 'split' }, tree(files, chosen.id, current), viewer));
}
