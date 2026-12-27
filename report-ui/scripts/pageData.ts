import { filesOf } from '../src/data/tables';
import type { Page } from '../src/links';

/** What every page reads, by the names of the pages for the tables. */
const TABLES: Record<Page, string[]> = {
  index: ['checks', 'packages', 'classes', 'churn-size', 'repeat-offenders', 'coupling-packages', 'truck-factor', 'authors', 'work-items'],
  risks: ['classes', 'churn-size', 'repeat-offenders', 'bugfix-storms', 'history-risk'],
  metrics: ['packages', 'classes'],
  coupling: ['coupling-packages', 'coupling-classes'],
  ownership: ['classes', 'ownership', 'truck-factor', 'authors'],
  authors: ['authors', 'author-graph', 'cross-owner', 'late-night'],
  commits: ['classes', 'commits', 'work-items', 'trace'],
  'work-items': ['classes', 'commits', 'work-items', 'trace'],
  legend: []
};

/** The data files of every page: the summary, the legend and those of its tables. */
export const DATA = Object.fromEntries(Object.entries(TABLES).map(([page, tables]) => [page, ['summary', 'metrics_legend', ...filesOf(tables)]])) as Record<Page, string[]>;
