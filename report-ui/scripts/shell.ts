// The shell of a page: what the HTML paints before the script of the page has loaded and Vue has mounted. A page is a
// file of its own and its script is large, so without a shell every click on the navigation shows a white page first
// and then the dark navigation (a flicker). The shell has the dimensions and colours of `Layout.vue`, so the swap to
// the real page changes nothing the eye can see. The stylesheet of the page is linked before it and defines the tokens.
import { NAV_GROUPS, NAV_PAGES } from '../src/navPages';
import type { Page } from '../src/links';
import { LOGO_VIEW_BOX, logoMarkup } from '../src/logoShape';

const CSS = `
.boot { display: flex; min-height: 100vh; }
.boot-nav { flex: 0 0 208px; display: flex; flex-direction: column; padding: 0 var(--space-2) var(--space-3); background: var(--nav-bg); color: var(--nav-text); position: sticky; top: 0; align-self: flex-start; height: 100vh; overflow: hidden; }
.boot-top { display: flex; align-items: center; justify-content: space-between; gap: var(--space-2); height: var(--head-h); box-sizing: border-box; margin: 0 calc(-1 * var(--space-2)) var(--space-2); padding: 0 var(--space-2) 0 19px; border-bottom: 1px solid var(--nav-line); }
.boot-brand { display: flex; align-items: center; gap: var(--space-2); font-size: var(--fs-3); font-weight: bold; color: var(--nav-text-strong); }
.boot-brand svg { flex: none; display: block; }
.boot-group { display: flex; flex-direction: column; }
.boot-group.gap { margin-top: 14px; }
.boot-label { padding: 14px var(--space-2) 3px 11px; font-size: var(--fs-1); font-weight: 600; color: var(--nav-muted); }
.nav-min .boot-group { display: none; }
.boot-toggle { flex: none; box-sizing: border-box; height: 28px; width: 28px; display: flex; align-items: center; justify-content: center; color: var(--nav-text); border: 1px solid var(--nav-border); border-radius: var(--radius); }
.nav-min .boot-close, .boot-open { display: none; }
.nav-min .boot-open { display: block; }
.boot-nav a { text-decoration: none; color: var(--nav-text); padding: 6px var(--space-2); border-left: 3px solid transparent; }
.boot-nav a.current { color: var(--nav-text-strong); border-left-color: var(--nav-current-line); background: var(--nav-current); font-weight: 600; }
.boot-main { flex: 1; min-width: 0; }
.boot-head { display: flex; align-items: center; height: var(--head-h); box-sizing: border-box; background: var(--surface); border-bottom: 1px solid var(--border-strong); padding: 0 var(--space-5); }
.boot-head h1 { margin: 0; }
.nav-min .boot-nav { flex-basis: 48px; padding-inline: var(--space-1); align-items: center; }
.nav-min .boot-top { align-self: stretch; margin-inline: calc(-1 * var(--space-1)); padding: 0; justify-content: center; }
.nav-min .boot-brand, .nav-min .boot-nav a { display: none; }
@media (max-width: 700px) { .boot-nav { flex-basis: 128px; } .boot-head { padding-left: var(--space-3); padding-right: var(--space-3); } }
`;

/** The choice of the reader (navigation hidden) is known only in the browser, so a script sets the class before the first paint. */
const NAV_MIN = `try { if (window.localStorage.getItem('gitlens.nav') === 'min') document.documentElement.classList.add('nav-min'); } catch (e) { /* no storage */ }`;

/** The icons of the toggle (Lucide panel-left-close and panel-left-open, as `Icon.vue` draws them). */
const toggle = (): string => {
  const svg = (cls: string, arrow: string) => `<svg class="${cls}" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect width="18" height="18" x="3" y="3" rx="2"/><path d="M9 3v18"/><path d="${arrow}"/></svg>`;
  return svg('boot-close', 'm16 15-3-3 3-3') + svg('boot-open', 'm14 9 3 3-3 3');
};

/** The logo, as `Logo.vue` draws it. */
const logo = (): string => `<svg width="36" height="36" viewBox="${LOGO_VIEW_BOX}" aria-hidden="true" focusable="false">${logoMarkup('boot-logo')}</svg>`;

/** The style and the script of the head. */
export const shellHead = (): string => `  <style>${CSS}</style>\n  <script>${NAV_MIN}</script>`;

/** The markup inside `#app`: the navigation with the current page marked, and the head of the page with its title. */
export function shellBody(page: Page): string {
  const anchor = (entry: (typeof NAV_PAGES)[number]) => `<a href="${entry.page}.html"${entry.page === page ? ' class="current" aria-current="page"' : ''}>${entry.label}</a>`;
  const links = NAV_GROUPS.map((g) => `<div class="boot-group${g.gap ? ' gap' : ''}">${g.label ? `<div class="boot-label">${g.label}</div>` : ''}${g.pages.map(anchor).join('')}</div>`).join('');
  const title = NAV_PAGES.find((entry) => entry.page === page)!.label;
  return `<div class="boot"><nav class="boot-nav" aria-label="Report pages"><div class="boot-top"><strong class="boot-brand">${logo()}GitLens</strong><span class="boot-toggle">${toggle()}</span></div>${links}</nav><main class="boot-main"><header class="boot-head"><h1>${title}</h1></header></main></div>`;
}
