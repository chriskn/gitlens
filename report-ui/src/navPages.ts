import type { Page } from './links';

export interface NavGroup { label: string; pages: { page: Page; label: string }[]; gap?: boolean }

/** The pages by subject, in the order of the reading. The navigation and the shell of a page both read this list. */
export const NAV_GROUPS: NavGroup[] = [
  { label: '', pages: [{ page: 'index', label: 'Summary' }] },
  { label: 'Code', pages: [{ page: 'risks', label: 'Risks' }, { page: 'metrics', label: 'Metrics' }, { page: 'coupling', label: 'Coupling' }] },
  { label: 'People', pages: [{ page: 'ownership', label: 'Ownership' }, { page: 'authors', label: 'Authors' }] },
  { label: 'Work', pages: [{ page: 'commits', label: 'Commits' }, { page: 'work-items', label: 'Work Items' }] },
  { label: '', gap: true, pages: [{ page: 'legend', label: 'Legend' }] }
];

export const NAV_PAGES = NAV_GROUPS.flatMap((g) => g.pages);
