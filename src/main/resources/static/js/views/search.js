import { api } from '../api.js';
import { h, card, page, empty, form, field, select, notice, badge } from '../ui.js';
import { repoPicker, options, needRepo } from './explorer.js';

let last = null; // keeps results when returning from the source viewer

export async function search() {
  const { repos, prefs, chosen } = await repoPicker(last?.repositoryId);
  if (!chosen) return needRepo('Code search');
  const out = h('div');
  const show = res => out.replaceChildren(
    res.notice ? notice(res.notice) : '',
    h('p', { class: 'muted' }, `${res.results.length} results using ${res.activeMode.toLowerCase()} search`),
    ...(res.results.length ? res.results.map(r => card(null,
      h('a', { class: 'mono', href: `#/explorer/${last.repositoryId}/${r.fileId}/${r.startLine}/${r.endLine}` }, `${r.path}:${r.startLine}-${r.endLine}`),
      h('div', { class: 'muted' }, badge(r.language), r.symbol, ` score ${r.score.toFixed(4)}`,
        r.lexicalRank ? `, BM25 rank ${r.lexicalRank}` : '', r.semanticRank ? `, vector rank ${r.semanticRank}` : ''),
      h('pre', {}, r.snippet))) : [card(null, empty('No matches. Try an identifier, class name or file path.'))]));
  const f = form(async d => {
    const body = { repositoryId: Number(d.repositoryId), query: d.query, mode: d.mode, language: d.language, path: d.path, limit: Number(d.limit) };
    const res = await api('/api/search', { method: 'POST', body });
    last = { ...body, res };
    show(res);
  },
    field('Search', 'query', { required: true, maxlength: 500, value: last?.query, placeholder: 'registerUser, password hashing, UserRepository' }),
    h('div', { class: 'row' },
      select('Repository', 'repositoryId', options(repos), chosen.id),
      select('Search type', 'mode', ['HYBRID', 'LEXICAL', 'SEMANTIC'], last?.mode || prefs.searchMode),
      field('Languages (comma separated)', 'language', { value: last?.language ?? prefs.languages, placeholder: 'JAVA,SQL' }),
      field('Path contains', 'path', { value: last?.path }),
      select('Results', 'limit', [10, 20, 50], last?.limit || 20),
      h('button', { class: 'primary' }, 'Search')));
  if (last) show(last.res);
  return page('Code search', 'BM25 and vector retrieval combined with Reciprocal Rank Fusion', card(null, f), out);
}
