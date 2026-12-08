import { api, resetCsrf } from './api.js';
import { h, button, notice, empty } from './ui.js';
import { login, register } from './views/auth.js';
import { dashboard } from './views/dashboard.js';
import { repositories } from './views/repositories.js';
import { explorer } from './views/explorer.js';
import { search } from './views/search.js';
import { assistant } from './views/assistant.js';
import { start, report, finding, history, compare } from './views/reviews.js';
import { settings } from './views/settings.js';

const routes = { dashboard, repositories, explorer, search, assistant, reviews: start, review: report, finding, history, compare, settings };
const menu = [['dashboard', 'Dashboard'], ['repositories', 'Repositories'], ['explorer', 'Repository Explorer'], ['search', 'Code Search'],
  ['assistant', 'AI Assistant'], ['reviews', 'Code Reviews'], ['history', 'Review History'], ['settings', 'Settings']];
const section = { review: 'reviews', finding: 'reviews', compare: 'history' };
const root = document.getElementById('app');
let generation = 0;
let timer = null;

async function render(isRefresh = false) {
  const mine = ++generation;
  clearTimeout(timer);
  const [name = 'dashboard', ...args] = location.hash.replace(/^#\/?/, '').split('/').filter(Boolean);
  if (name === 'login') return root.replaceChildren(login());
  if (name === 'register') return root.replaceChildren(register());
  const view = routes[name];
  const ctx = {
    refresh: () => mine === generation ? render(true) : undefined,
    later: (fn, ms) => { if (mine === generation) timer = setTimeout(fn, ms); }
  };
  const main = h('main', { id: 'main' }, empty('Loading…'));
  const active = section[name] || name;
  const shell = h('div', { class: 'shell' },
    h('nav', { 'aria-label': 'Main' }, h('div', { class: 'brand' }, 'RepoMind ', h('span', {}, 'AI')),
      menu.map(([key, label]) => h('a', { href: `#/${key}`, class: key === active ? 'on' : '', 'aria-current': key === active ? 'page' : null }, label)),
      h('div', { class: 'foot' }, button('Sign out', async () => {
        await api('/api/auth/logout', { method: 'POST' });
        resetCsrf();
        location.hash = '#/login';
      }))),
    main);
  if (!isRefresh) root.replaceChildren(shell);
  let content;
  try {
    content = view ? await view(args, ctx) : [empty('Page not found. ', h('a', { href: '#/dashboard' }, 'Go to the dashboard'))];
  } catch (e) {
    if (e.status === 401) return;
    content = [notice(e.message, 'error'), button('Retry', () => render())];
  }
  if (mine !== generation) return;
  main.replaceChildren(...[content].flat(Infinity).filter(Boolean));
  if (isRefresh) {
    const y = window.scrollY;
    root.replaceChildren(shell);
    window.scrollTo(0, y);
  }
}

window.addEventListener('hashchange', () => render());
render();
