import { api } from '../api.js';
import { h, card, page, empty, button, form, select, notice } from '../ui.js';
import { repoPicker, options, needRepo } from './explorer.js';

export async function assistant([repoId, conversationId, fileId], ctx) {
    const { repos, chosen } = await repoPicker(repoId);
    if (!chosen) return needRepo('AI assistant');
    const [conversations, status] = await Promise.all([api(`/api/conversations?repositoryId=${chosen.id}`), api('/api/settings/ai')]);
    const current = conversations.find(c => c.id === Number(conversationId));
    const selectedFile = fileId ? (await api(`/api/repositories/${chosen.id}/files`)).find(f => f.id === Number(fileId)) : null;
    const messages = current ? await api(`/api/conversations/${current.id}/messages`) : [];
    const picker = select('Repository', 'repo', options(repos), chosen.id);
    picker.querySelector('select').addEventListener('change', e => location.hash = `#/assistant/${e.target.value}`);

    const show = m => h('div', { class: `msg ${m.role}` }, m.content,
        m.citations.length > 0 && h('div', {}, m.citations.map(c => h('div', {},
            h('a', { class: 'mono', href: `#/explorer/${chosen.id}/${c.fileId}/${c.startLine}/${c.endLine}` }, `[${c.label}] ${c.path}:${c.startLine}-${c.endLine}`)))));

    const ask = form(async (d, el) => {
            let target = current;
            if (!target) target = await api('/api/conversations', { method: 'POST', body: { repositoryId: chosen.id } });
            await api(`/api/conversations/${target.id}/messages`, { method: 'POST', body: { question: d.question, fileId: fileId ? Number(fileId) : null } });
            el.reset();
            const next = `#/assistant/${chosen.id}/${target.id}${fileId ? '/' + fileId : ''}`; // keep the file for follow-ups
            if (location.hash === next) ctx.refresh(); else location.hash = next;
        },
        h('label', {}, selectedFile ? 'Question about the selected file' : 'Question about this repository',
            h('textarea', { name: 'question', required: true, maxlength: 2000, placeholder: 'How does authentication work?' })),
        h('button', { class: 'primary' }, 'Ask'));

    return page('AI assistant', 'Answers are built from retrieved code and cite file and line ranges',
        !status.llmAvailable && notice('No LLM provider is configured. Questions return the most relevant source excerpts without a written answer.'),
        picker,
        selectedFile && notice(`Asking only about ${selectedFile.path}. `, '', h('a', { href: `#/assistant/${chosen.id}${conversationId && conversationId !== 'new' ? '/' + conversationId : ''}` }, 'Ask about the whole repository instead')),
        h('div', { class: 'split' },
            card('Conversations',
                button('New conversation', async () => {
                    const c = await api('/api/conversations', { method: 'POST', body: { repositoryId: chosen.id } });
                    location.hash = `#/assistant/${chosen.id}/${c.id}`;
                }),
                h('ul', { class: 'list' }, conversations.map(c => h('li', { class: 'between' },
                    h('a', { href: `#/assistant/${chosen.id}/${c.id}` }, current?.id === c.id ? `● ${c.title}` : c.title),
                    button('Delete', async () => {
                        if (!confirm('Delete this conversation?')) return;
                        await api(`/api/conversations/${c.id}`, { method: 'DELETE' });
                        if (current?.id === c.id) location.hash = `#/assistant/${chosen.id}`; else ctx.refresh();
                    }, 'danger'))))),
            h('div', {}, messages.length ? messages.map(show) : card(null, empty('Ask a question to start.')), card(null, ask))));
}
