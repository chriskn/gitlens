// What the summary says about the run, for all pages. No value is computed here that a table or the summary could hold.
import { loadFile, type Row } from './data/loader';

export interface Summary {
  toolVersion: string; gitCommitSha: string; branch: string; analysisTimestamp: string; readPeriodStart: string | null; readPeriodEnd: string;
  totalCommitsScanned: number; commitsFilteredOut: number; commitsFilteredOutByReason: { merges: number; ignoredMessages: number };
  couplingCommitsExcluded: number; anonymizationMode: string; bugfixCommitsMatched: number; commitsKeyedByMerge: number;
  commitsWithTicket: number; commitsWithPullRequest: number; commitsWithAnyKey: number; commitsByAutomatedAuthors: number;
  mainBranchCommits: number; mainBranchMergeCommits: number; mainBranchSquashCommits: number; mainBranchDirectCommits: number;
  /** Null when the run had no file of issue types. */
  commitsWithIssueType: number | null; bugfixCommitsByTicket: number | null; issueTypesInFile: number | null; issueTypesNotInHistory: number | null;
  insightsRun: string[];
  config: Record<string, unknown>;
}
export interface Run { repository: string; rootPackage: string; summary: Summary }
export type CheckResult = 'PASSED' | 'WARNING' | 'FAILED' | 'SKIPPED';
export interface Check { rule: string; result: CheckResult; value: number | null; limit: number }

export const loadRun = (): Run => loadFile('summary') as unknown as Run;
export const loadChecks = (): Check[] => (loadFile('checks') as unknown as { checks: Check[] }).checks;

/** Whether the run had a file that says which tickets are bugs. */
export const hasIssueTypes = (run: Run | undefined): boolean => run !== undefined && run.summary.issueTypesInFile !== null;
/** The number of commits after the filters. */
export const commitCount = (run: Run): number => run.summary.totalCommitsScanned - run.summary.commitsFilteredOut;

/** The value of a setting by its path, such as `insights.truckFactor.coverage`. */
export function setting(run: Run, path: string): unknown {
  return path.split('.').reduce<unknown>((node, part) => (node as Record<string, unknown> | undefined)?.[part], run.summary.config);
}

/** The address of a commit at its host, if the run has one. */
export function commitUrl(run: Run, sha: string): string | undefined {
  const url = setting(run, 'links.commit') as string | null | undefined;
  return url?.replaceAll('{sha}', () => encodeURIComponent(sha));
}

/** The address of a work item at its tracker by the setting at [position] (see Trace.linkOf). */
export function itemUrl(run: Run, key: string, position: number): string | undefined {
  const links = (setting(run, 'links.issueKeys') ?? []) as { url: string }[];
  return links[position]?.url.replaceAll('{key}', () => encodeURIComponent(key)).replaceAll('{number}', () => key.replace(/\D/g, ''));
}

/** The insights of a page that this run left out. */
export const missingInsights = (run: Run | undefined, ...needed: string[]): string[] => needed.filter((n) => run !== undefined && !run.summary.insightsRun.includes(n));

export const num = (row: Row, key: string): number => Number(row[key]) || 0;
export const text = (row: Row, key: string): string => String(row[key] ?? '');

/** The last part of a class name; a path keeps its file name. */
export const simple = (name: string): string => name.slice(Math.max(name.lastIndexOf('/'), name.includes('/') ? -1 : name.lastIndexOf('.')) + 1) || name;
