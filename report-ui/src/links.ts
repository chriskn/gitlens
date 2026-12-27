export type Page = 'index' | 'risks' | 'metrics' | 'coupling' | 'ownership' | 'authors' | 'commits' | 'work-items' | 'legend';

export interface LinkParams {
  pkg?: string;
  class?: string;
  /** The path of a class: two files can have one class name. It goes before `class`. */
  file?: string;
  /** A work item, such as BEAM-1 or #1. */
  item?: string;
  author?: string;
  /** The open tab of a page. */
  tab?: string;
}

const KEYS = ['pkg', 'class', 'file', 'item', 'author', 'tab'] as const;

/** The one place that builds a link to a page: `metrics.html?class=a.b.C`. */
export function link(page: Page, params: LinkParams = {}): string {
  const query = new URLSearchParams();
  for (const key of KEYS) {
    const value = params[key];
    if (value) query.set(key, value);
  }
  const text = query.toString();
  return text ? `${page}.html?${text}` : `${page}.html`;
}

export function parseParams(search: string): LinkParams {
  const query = new URLSearchParams(search);
  const params: LinkParams = {};
  for (const key of KEYS) {
    const value = query.get(key);
    if (value) params[key] = value;
  }
  return params;
}
