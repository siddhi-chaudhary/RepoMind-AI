import { api } from '../api.js';
import { h, card, page, empty, button, form, field, select, notice, badge, when, short, codeView } from '../ui.js';
import { repoPicker, options, needRepo } from './explorer.js';
import { ACTIVE } from './repositories.js';

const SEVERITIES = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFORMATIONAL'];

export async function start([repoId, scope, target]) {
  const [{ repos, prefs, chosen }, status] = await Promise.all([repoPicker(repoId), api('/api/settings/ai')]);
  if (!chosen) return needRepo('Code review');
  const ai = h('input', { type: 'checkbox', name: 'useAi', disabled: !status.llmAvailable });
  ai.checked = status.llmAvailable && prefs.useAiReview;
  return page('Start a code review', 'Static rules always run. AI analysis is optional.',
    !status.llmAvailable && notice('AI analysis is unavailable until an LLM provider is configured.'),
    card(null, form(async d => {
      const review = await api('/api/reviews', { method: 'POST', body: { repositoryId: Number(d.repositoryId), scope: d.scope, target: d.target, useAi: ai.checked } });
      location.hash = `#/review/${review.id}`;
    },
      select('Repository', 'repositoryId', options(repos), chosen.id),
      select('Scope', 'scope', [['REPOSITORY', 'Entire indexed repository'], ['BRANCH', 'Branch'], ['DIRECTORY', 'Directory'], ['FILE', 'Single file'], ['COMMIT', 'Commit'], ['PULL_REQUEST', 'Pull request']], scope || 'REPOSITORY'),
      field('Target: branch name, directory, file path, commit id or pull request number', 'target', { value: target ? decodeURIComponent(target) : '' }),
      h('label', {}, ai, 'Include AI analysis (sends selected code to your configured provider)'),
      h('button', { class: 'primary' }, 'Start review'))));
}

const findingRow = f => h('li', {}, badge(f.severity), h('a', { href: `#/finding/${f.reviewId}/${f.id}` }, f.title),
  h('div', { class: 'muted mono' }, `${f.filePath}:${f.startLine}-${f.endLine}  ${f.category}  ${f.source}  ${f.verification}`));

export async function report([id], ctx) {
  const [{ review: r, findings }, prefs] = await Promise.all([api(`/api/reviews/${id}`), api('/api/settings/preferences')]);
  const busy = ACTIVE.includes(r.status);
  if (busy) ctx.later(ctx.refresh, 2500);
  const list = h('div');
  const severity = select('Minimum severity', 'severity', SEVERITIES, prefs.minSeverity);
  const category = select('Category', 'category', [['', 'All'], ...[...new Set(findings.map(f => f.category))].sort()], '');
  const source = select('Source', 'source', [['', 'All'], 'STATIC', 'AI'], '');
  const value = el => el.querySelector('select').value;
  const draw = () => {
    const shown = findings.filter(f => SEVERITIES.indexOf(f.severity) <= SEVERITIES.indexOf(value(severity))
      && (!value(category) || f.category === value(category)) && (!value(source) || f.source === value(source)))
      .sort((a, b) => SEVERITIES.indexOf(a.severity) - SEVERITIES.indexOf(b.severity));
    list.replaceChildren(shown.length ? h('ul', { class: 'list' }, shown.map(findingRow))
      : empty(busy ? 'Review in progress.' : findings.length ? 'No findings match these filters.' : 'No findings. This does not prove the code is free of defects.'));
  };
  [severity, category, source].forEach(el => el.addEventListener('change', draw));
  draw();
  return page(`Review #${r.id}`, `${r.repositoryName}, ${r.scope} ${r.target || ''} on ${r.branch} at ${short(r.commitSha)}`,
    card(null, h('div', { class: 'between' }, h('span', {}, badge(r.status), `${r.filesReviewed} files, ${r.findingCount} findings, ${when(r.createdAt)}`),
      busy ? button('Cancel review', async () => { await api(`/api/reviews/${r.id}/cancel`, { method: 'POST' }); }, 'danger')
        : button('Delete review', async () => {
          if (!confirm('Delete this review?')) return;
          await api(`/api/reviews/${r.id}`, { method: 'DELETE' });
          location.hash = '#/history';
        }, 'danger')),
      busy && h('progress', { max: 100, value: r.progress }),
      r.message && h('p', { class: 'muted' }, r.message)),
    card('Findings', h('div', { class: 'row' }, severity, category, source), list));
}

export async function finding([reviewId, findingId]) {
  const { review, findings } = await api(`/api/reviews/${reviewId}`);
  const f = findings.find(x => x.id === Number(findingId));
  if (!f) return page('Finding not found', '', h('a', { href: `#/review/${reviewId}` }, 'Back to report'));
  const section = (title, text) => text && [h('h2', {}, title), h('p', {}, text)];
  return page(f.title, h('a', { href: `#/review/${reviewId}` }, `Back to review #${reviewId}`),
    card(null, badge(f.severity), badge(f.category), badge(f.source === 'AI' ? 'AI SUGGESTION' : 'STATIC RULE'), badge(f.verification),
      h('p', { class: 'muted' }, `Finding #${f.id}, confidence ${Math.round(f.confidence * 100)}%, ${when(f.createdAt)}`),
      h('p', { class: 'mono' }, `${f.filePath}:${f.startLine}-${f.endLine}`),
      f.fileId ? [h('a', { href: `#/explorer/${review.repositoryId}/${f.fileId}/${f.startLine}/${f.endLine}` }, 'Open in source viewer'),
        !f.sameRevision && h('span', { class: 'muted' }, ' (the indexed file is from a different commit, so lines may differ)')]
        : h('span', { class: 'muted' }, 'This file is not in the current index.')),
    card(null, section('Explanation', f.explanation), section('Technical reasoning', f.reasoning), section('Potential impact', f.impact),
      h('h2', {}, 'Original code'), h('pre', {}, f.originalCode),
      section('Recommended fix', f.recommendation),
      f.suggestedCode && [h('h2', {}, 'Suggested code (not applied to your repository)'), h('pre', {}, f.suggestedCode)]));
}

export async function history([pageNo, repoId, branch], ctx) {
  const number = Number(pageNo) || 0;
  const repo = repoId && repoId !== '-' ? repoId : '';
  const query = new URLSearchParams({ page: number });
  if (repo) query.set('repositoryId', repo);
  if (branch) query.set('branch', decodeURIComponent(branch));
  const [data, repos] = await Promise.all([api(`/api/reviews?${query}`), api('/api/repositories')]);
  const chosen = new Set();
  const go = (p, r, b) => location.hash = `#/history/${p}/${r || '-'}${b ? '/' + encodeURIComponent(b) : ''}`;
  if (data.items.some(r => ACTIVE.includes(r.status))) ctx.later(ctx.refresh, 4000);
  return page('Review history', 'Select two completed reviews of one repository to compare them',
    card(null, form(d => go(0, d.repo, d.branch), h('div', { class: 'row' },
      select('Repository', 'repo', [['', 'All'], ...options(repos)], repo),
      field('Branch', 'branch', { value: branch ? decodeURIComponent(branch) : '' }),
      h('button', {}, 'Filter')))),
    card(null,
      data.items.length ? h('ul', { class: 'list' }, data.items.map(r => {
        const box = h('input', { type: 'checkbox', 'aria-label': `Select review ${r.id}`, disabled: r.status !== 'COMPLETED' });
        box.addEventListener('change', () => box.checked ? chosen.add(r.id) : chosen.delete(r.id));
        return h('li', { class: 'between' }, h('span', {}, box, badge(r.status), h('a', { href: `#/review/${r.id}` }, `#${r.id} ${r.repositoryName}`),
          h('span', { class: 'muted' }, ` ${r.scope} ${r.target || ''} on ${r.branch} at ${short(r.commitSha)}, ${r.findingCount} findings, ${when(r.createdAt)}`)),
          button('Delete', async () => {
            if (!confirm(`Delete review #${r.id}?`)) return;
            await api(`/api/reviews/${r.id}`, { method: 'DELETE' });
            ctx.refresh();
          }, 'danger'));
      })) : empty('No reviews found. ', h('a', { href: '#/reviews' }, 'Start one'), '.'),
      h('div', { class: 'row' },
        button('Compare selected', () => {
          if (chosen.size !== 2) throw new Error('Select exactly two completed reviews');
          const [a, b] = [...chosen].sort((x, y) => x - y);
          location.hash = `#/compare/${a}/${b}`;
        }, 'primary'),
        number > 0 && button('Previous page', () => go(number - 1, repo, branch && decodeURIComponent(branch))),
        number + 1 < data.totalPages && button('Next page', () => go(number + 1, repo, branch && decodeURIComponent(branch))))));
}

export async function compare([base, head]) {
  const c = await api(`/api/reviews/compare?base=${base}&head=${head}`);
  const group = (title, list, help) => card(`${title} (${list.length})`, h('p', { class: 'muted' }, help),
    list.length ? h('ul', { class: 'list' }, list.map(findingRow)) : empty('None.'));
  return page('Review comparison', `#${c.base.id} (${short(c.base.commitSha)}) to #${c.head.id} (${short(c.head.commitSha)})`,
    group('Newly introduced', c.introduced, 'Present only in the newer review.'),
    group('Still present', c.persisting, 'Matched by fingerprint or code, independent of line numbers.'),
    group('Potentially resolved', c.potentiallyResolved, 'The flagged code no longer appears in the re-reviewed scope. Confirm manually.'),
    group('Not reassessed', c.notReassessed, 'Not reported again, but the code is unchanged or was outside the newer scope.'));
}
