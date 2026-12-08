import { api } from '../api.js';
import { h, card, page, empty, badge, button, form, field, select, notice, toast, when, short, run } from '../ui.js';

export const ACTIVE = ['QUEUED', 'RUNNING', 'INDEXING'];

export async function repositories(_, ctx) {
  const [repos, github, prefs] = await Promise.all([api('/api/repositories'), api('/api/github/status'), api('/api/settings/preferences')]);

  const importRepo = async (url, branch) => {
    await api('/api/repositories', { method: 'POST', body: { url, branch } });
    toast('Repository added');
    ctx.refresh();
  };

  const remote = h('div');
  let nextPage = 1;
  const loadRemote = async () => {
    const list = await api(`/api/github/repositories?page=${nextPage}`);
    nextPage++;
    remote.append(h('ul', { class: 'list' }, list.map(r => h('li', { class: 'between' },
      h('span', {}, `${r.owner}/${r.name} `, r.isPrivate && badge('PRIVATE')),
      button('Import', () => importRepo(`${r.owner}/${r.name}`, ''))))));
    if (!list.length) toast('No more repositories');
  };

  const item = repo => {
    const busy = repo.job && ACTIVE.includes(repo.job.status);
    const branchBox = h('div');
    const revisionBox = h('div');
    const base = `/api/repositories/${repo.id}`;
    return card(null,
      h('div', { class: 'between' }, h('h2', {}, h('a', { href: `#/explorer/${repo.id}` }, `${repo.owner}/${repo.name}`)),
        h('span', {}, repo.privateRepo && badge('PRIVATE'), badge(repo.indexStatus))),
      h('p', {}, repo.description || h('span', { class: 'muted' }, 'No description')),
      h('p', { class: 'muted' }, `Branch ${repo.selectedBranch} (default ${repo.defaultBranch}). Indexed commit ${short(repo.lastIndexedCommit)} at ${when(repo.lastIndexedAt)}. Remote updated ${when(repo.remoteUpdatedAt)}.`),
      h('p', { class: 'muted' }, `Languages: ${Object.keys(repo.languages).join(', ') || 'unknown'}. Embeddings: ${repo.embedded ? 'yes' : 'no'}.`),
      repo.indexError && notice(repo.indexError, repo.indexStatus === 'INDEXED' ? '' : 'error'),
      busy && h('div', {}, h('progress', { max: 100, value: repo.job.progress }), h('p', { class: 'muted' }, repo.job.message || 'Queued')),
      h('div', { class: 'row' },
        busy ? button('Cancel indexing', async () => { await api(`/api/jobs/${repo.job.id}/cancel`, { method: 'POST' }); toast('Cancellation requested'); }, 'danger')
          : button(repo.lastIndexedCommit ? 'Re-index' : 'Index', async () => { await api(`${base}/index`, { method: 'POST' }); ctx.refresh(); }, 'primary'),
        button('Refresh info', async () => { await api(`${base}/refresh`, { method: 'POST' }); ctx.refresh(); }),
        button('Branches', async () => {
          const list = await api(`${base}/branches`);
          const control = select('Selected branch', 'branch', list.map(b => b.name).includes(repo.selectedBranch) ? list.map(b => b.name) : [repo.selectedBranch, ...list.map(b => b.name)], repo.selectedBranch);
          control.querySelector('select').addEventListener('change', e => run(e.target, async () => {
            await api(`${base}/branch`, { method: 'PUT', body: { branch: e.target.value } });
            toast('Branch selected. Re-index to load it.');
            ctx.refresh();
          }));
          branchBox.replaceChildren(control);
        }),
        button('Index history', async () => {
          const list = await api(`${base}/revisions`);
          revisionBox.replaceChildren(list.length ? h('ul', { class: 'list' }, list.map(r => h('li', { class: 'mono' },
            `${short(r.commitSha)} ${r.branch}: ${r.fileCount} files, ${r.chunkCount} chunks, ${r.skippedCount} skipped, ${when(r.createdAt)}`))) : empty('Not indexed yet.'));
        }),
        button('Remove', async () => {
          if (!confirm(`Remove ${repo.owner}/${repo.name} with its index, reviews and conversations?`)) return;
          await api(base, { method: 'DELETE' });
          ctx.refresh();
        }, 'danger')),
      branchBox, revisionBox);
  };

  if (repos.some(r => r.job && ACTIVE.includes(r.job.status))) ctx.later(ctx.refresh, 2500);

  return page('Repositories', 'Import from GitHub and manage indexing',
    card('Import repository',
      form(d => importRepo(d.url, d.branch), h('div', { class: 'row' },
        field('GitHub URL or owner/name', 'url', { required: true, placeholder: 'https://github.com/owner/name' }),
        field('Branch (optional)', 'branch', { value: prefs.defaultBranch }),
        h('button', { class: 'primary' }, 'Import'))),
      github.connected ? [h('p', {}, button('Browse my GitHub repositories', loadRemote)), remote]
        : h('p', { class: 'muted' }, 'Public repositories work without sign-in. For private ones, ', h('a', { href: '#/settings' }, 'connect GitHub'), '.')),
    repos.length ? repos.map(item) : card(null, empty('No repositories yet.')));
}
