// RepoMind AI public landing page script. Plain JavaScript, no dependencies.

// The application lives at /index.html and uses #/ routes. Links that still point at "/#/..." (the GitHub connection
// redirect, old bookmarks) are sent there with their route intact, before anything on this page is drawn.
function sendAppRoutesToTheApp() {
    if (/^#\/./.test(location.hash)) location.replace('/index.html' + location.hash);
}
sendAppRoutesToTheApp();
window.addEventListener('hashchange', sendAppRoutesToTheApp);

document.addEventListener('DOMContentLoaded', () => {
    const root = document.documentElement;
    root.classList.add('js');

    const nav = document.querySelector('.nav');
    const onScroll = () => nav.classList.toggle('scrolled', window.scrollY > 8);
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });

    const burger = document.querySelector('.burger');
    const menu = document.getElementById('menu');
    const setMenu = open => {
        menu.classList.toggle('open', open);
        burger.setAttribute('aria-expanded', String(open));
        burger.setAttribute('aria-label', open ? 'Close menu' : 'Open menu');
    };
    burger.addEventListener('click', () => setMenu(!menu.classList.contains('open')));
    menu.addEventListener('click', e => { if (e.target.closest('a')) setMenu(false); });
    document.addEventListener('keydown', e => { if (e.key === 'Escape') setMenu(false); });

    const year = document.getElementById('year');
    if (year) year.textContent = new Date().getFullYear();

    const items = document.querySelectorAll('.reveal');
    if (!('IntersectionObserver' in window)) {
        items.forEach(el => el.classList.add('in'));
        return;
    }
    const seen = new IntersectionObserver(entries => {
        for (const entry of entries) {
            if (entry.isIntersecting) {
                entry.target.classList.add('in');
                seen.unobserve(entry.target);
            }
        }
    }, { threshold: 0.12, rootMargin: '0px 0px -40px 0px' });
    items.forEach(el => seen.observe(el));
});