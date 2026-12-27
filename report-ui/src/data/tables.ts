// The tables of GitLens under the names of the pages. A table of the report has the columns of the table of the run; the
// two tables of the commits are one here, because both have a row for every commit.
import { loadFile, readTable, type Row, type Table } from './loader';

export const TABLE_FILES = {
  packages: ['packages'], classes: ['classes'],
  'coupling-packages': ['change_coupling_packages'], 'coupling-classes': ['change_coupling_classes'],
  'churn-size': ['insight_churn_size'], 'repeat-offenders': ['insight_repeat_offenders'], 'bugfix-storms': ['insight_bugfix_storms'],
  'history-risk': ['insight_history_risk_score'], ownership: ['insight_ownership_doa'], 'truck-factor': ['insight_truck_factor'],
  authors: ['insight_authors'], 'author-graph': ['insight_author_graph'], 'cross-owner': ['insight_cross_owner_changes'],
  'late-night': ['insight_late_night_commits'], commits: ['insight_commit_messages', 'insight_commit_risk'], 'work-items': ['insight_features']
} as const satisfies Record<string, readonly string[]>;

/** Values that the files write in capitals and the pages in words. */
const WORDS: Record<string, Record<string, string>> = {
  issueKeyKind: { PULL_REQUEST: 'pull request', TICKET: 'ticket', UNKNOWN: 'unknown' },
  fixSource: { TICKET: 'ticket', MESSAGE: 'message' }
};

export type TableName = keyof typeof TABLE_FILES;

/** The table of a page. Of several files the first decides the rows, the others add their columns by the first column. */
export function loadTable(name: TableName, source: Window = window): Table {
  const [first, ...others] = TABLE_FILES[name].map((file) => readTable(file, source));
  let { rows } = first;
  const keys = [...first.keys];
  for (const other of others) {
    const key = other.keys[0];
    const byKey = new Map(other.rows.map((r) => [r[key], r]));
    rows = rows.map((r) => ({ ...byKey.get(r[key]), ...r }) as Row);
    if (other.available) keys.push(...other.keys.filter((k) => !keys.includes(k)));
  }
  if (first.available) rows = withPaths(TABLE_FILES[name][0], rows, source);
  for (const key of keys.filter((k) => k in WORDS)) rows = rows.map((r) => ({ ...r, [key]: WORDS[key][String(r[key])] ?? r[key] }));
  return { rows, keys, available: first.available };
}

/** A table of classes without their paths names the positions of its files in the table of the classes: every row gets its path. */
function withPaths(file: string, rows: Row[], source: Window): Row[] {
  const files = loadFile(file, source).files as number[] | undefined;
  if (!files || !source.GITLENS?.classes) return rows;
  const classes = readTable('classes', source).rows;
  return rows.map((r, i) => ({ ...r, filePath: classes[files[i]]?.filePath }));
}

/** The data files that a page needs for its tables. */
export const filesOf = (names: readonly string[]): string[] => names.flatMap((n) => (n in TABLE_FILES ? [...TABLE_FILES[n as TableName]] : [n]));

export { loadFile };
