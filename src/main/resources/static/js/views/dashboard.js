import { api } from '../api.js';
import { h, card, page, empty, badge, when } from '../ui.js';

function bars(counts) {
  const entries = Object.entries(counts).sort((a, b) => b[1] - a[1]);
  if (!entries.length) return empty('No data yet.');
  const max = entries[0][1];
  return entries.map(([name, n]) => h('div', { class: 'bar' }, h('span', {}, name.replaceAll('_', ' ')),
    h('progress', { max, value: n, 'aria-label': `${name}: ${n}` }), h('span', { class: 'mono' }, String(n))));
}

function chart(history, value, label) {
  if (!history.length) return empty('Run a review to see this chart.');
  const values = history.map(value);
  const max = Math.max(...values, 0.0001);
  return h('div', { class: 'spark' }, history.map((r, i) => {
    const a = h('a', { href: `#/review/${r.id}`, title: `${r.repositoryName}, ${when(r.createdAt)}: ${label(values[i])}`, 'aria-label': label(values[i]) });
    a.style.height = `${100 * values[i] / max}%`;
    return a;
  }));
}

const links = (items, href, text) => items.length
  ? h('ul', { class: 'list' }, items.map(i => h('li', {}, h('a', { href: href(i) }, text(i)), i.at && h('div', { class: 'muted' }, when(i.at)))))
  : empty('Nothing yet.');

export async function dashboard() {
  const d = await api('/api/dashboard');
  const c = d.cards;
  return page('Dashboard', 'Live figures from your repositories and reviews',
    h('div', { class: 'stats' }, [['Repositories', c.repositories], ['Indexed', c.indexed], ['Reviews', c.reviews],
      ['Findings', c.findings], ['Critical', c.critical, 'CRITICAL'], ['High', c.high, 'HIGH']]
      .map(([name, n, cls]) => h('div', { class: 'card' }, h('strong', { class: cls }, String(n)), h('span', { class: 'muted' }, name)))),
    c.repositories === 0 && card(null, empty('Start by ', h('a', { href: '#/repositories' }, 'importing a repository'), '.')),
    h('div', { class: 'grid' },
      card('Findings by severity', bars(d.severity)),
      card('Findings by category', bars(d.categories)),
      card('Indexed files by language', bars(d.languages)),
      card('Indexing status', bars(d.indexStatus)),
      card('Findings per review', chart(d.history, r => r.findingCount, v => `${v} findings`)),
      card('Health trend: findings per reviewed file', chart(d.history, r => r.findingCount / Math.max(1, r.filesReviewed), v => `${v.toFixed(2)} per file`),
        h('p', { class: 'muted' }, 'Lower is better. Reviews with different scopes are not directly comparable.')),
      card('Latest findings', links(d.latestFindings, f => `#/finding/${f.reviewId}/${f.id}`, f => `[${f.severity}] ${f.title}`)),
      card('Recently added repositories', links(d.recentRepositories, r => `#/explorer/${r.id}`, r => r.name)),
      card('Recently indexed', links(d.recentlyIndexed, r => `#/explorer/${r.id}`, r => r.name)),
      card('Recent reviews', links(d.history.slice(-5).reverse(), r => `#/review/${r.id}`, r => `${r.repositoryName}: ${r.findingCount} findings`)),
      card('Recent conversations', links(d.conversations, v => `#/assistant/${v.repositoryId}/${v.id}`, v => v.title)),
      card('Notifications', links(d.notifications, n => n.link || '#/dashboard', n => n.message))));
}
