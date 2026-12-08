import { api, resetCsrf } from '../api.js';
import { h, card, page, button, form, field, select, notice, badge, toast } from '../ui.js';
import { options } from './explorer.js';

export async function settings([outcome], ctx) {
  const [me, github, ai, prefs, repos] = await Promise.all(['/api/account', '/api/github/status', '/api/settings/ai', '/api/settings/preferences', '/api/repositories'].map(p => api(p)));
  const connect = privateAccess => async () => {
    const { url } = await api(`/api/github/connect?privateAccess=${privateAccess}`, { method: 'POST' });
    location.assign(url);
  };
  const leave = message => { resetCsrf(); toast(message); location.hash = '#/login'; };
  const useAi = h('input', { type: 'checkbox', name: 'useAiReview' });
  useAi.checked = prefs.useAiReview;
  return page('Settings', me.email,
    outcome === 'connected' && notice('GitHub connected.'),
    outcome === 'failed' && notice('GitHub connection failed. Please try again.', 'error'),
    h('div', { class: 'grid' },
      card('Profile', form(async d => { await api('/api/account', { method: 'PUT', body: d }); toast('Profile saved'); },
        field('Full name', 'fullName', { value: me.fullName, required: true, maxlength: 120 }), h('button', {}, 'Save name'))),
      card('Change password', form(async d => { await api('/api/account/password', { method: 'PUT', body: d }); leave('Password changed. Sign in again.'); },
        field('Current password', 'currentPassword', { type: 'password', required: true }),
        field('New password', 'newPassword', { type: 'password', required: true, minlength: 8, maxlength: 72 }),
        h('button', {}, 'Change password'))),
      card('GitHub',
        !github.configured && notice('GitHub OAuth is not configured. Set GITHUB_CLIENT_ID, GITHUB_CLIENT_SECRET and ENCRYPTION_KEY, then restart.'),
        github.connected ? [h('p', {}, badge('COMPLETED'), `Connected as ${github.login} (${github.privateAccess ? 'public and private repositories' : 'public repositories'})`),
          button('Disconnect and revoke', async () => {
            const { revoked } = await api('/api/github/connection', { method: 'DELETE' });
            toast(revoked ? 'Disconnected and revoked' : 'Removed locally. Also revoke the app in your GitHub settings.');
            ctx.refresh();
          }, 'danger')]
          : [h('p', { class: 'muted' }, 'Not connected. Private access uses the GitHub "repo" scope, which also permits writes. RepoMind only reads.'),
            h('div', { class: 'row' }, button('Connect GitHub', connect(false), 'primary'), button('Connect with private repositories', connect(true)))]),
      card('AI providers',
        h('p', {}, badge(ai.llmAvailable ? 'COMPLETED' : 'FAILED'), `LLM ${ai.llmAvailable ? 'configured' : 'not configured'}: ${ai.chatModel} at ${ai.chatBaseUrl}`),
        h('p', {}, badge(ai.embeddingsAvailable ? 'COMPLETED' : 'FAILED'), `Embeddings ${ai.embeddingsAvailable ? 'configured' : 'not configured'}: ${ai.embeddingModel} at ${ai.embeddingBaseUrl}`),
        h('p', { class: 'muted' }, 'Set AI_API_KEY and EMBEDDING_API_KEY as environment variables and restart. "Configured" means a key is present, not that it has been tested. Code excerpts are sent to these providers.')),
      card('Preferences', form(async d => {
        await api('/api/settings/preferences', { method: 'PUT', body: { defaultRepositoryId: d.defaultRepositoryId ? Number(d.defaultRepositoryId) : null,
          defaultBranch: d.defaultBranch, languages: d.languages, minSeverity: d.minSeverity, searchMode: d.searchMode, useAiReview: useAi.checked } });
        toast('Preferences saved');
      },
        select('Default repository', 'defaultRepositoryId', [['', 'None'], ...options(repos)], prefs.defaultRepositoryId ?? ''),
        field('Default branch for imports', 'defaultBranch', { value: prefs.defaultBranch }),
        field('Preferred languages for search', 'languages', { value: prefs.languages, placeholder: 'JAVA,PYTHON' }),
        select('Default minimum severity', 'minSeverity', ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFORMATIONAL'], prefs.minSeverity),
        select('Default search type', 'searchMode', ['HYBRID', 'LEXICAL', 'SEMANTIC'], prefs.searchMode),
        h('label', {}, useAi, 'Include AI analysis in reviews by default'),
        h('button', {}, 'Save preferences'))),
      card('Delete account', h('p', { class: 'muted' }, 'Permanently removes your account, repositories, reviews and conversations.'),
        form(async d => {
          if (!confirm('Delete your account permanently?')) return;
          await api('/api/account', { method: 'DELETE', body: d });
          leave('Account deleted');
        }, field('Password', 'password', { type: 'password', required: true }), h('button', { class: 'danger' }, 'Delete account')))));
}
