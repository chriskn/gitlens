import { readTable } from './data/loader';
import { TABLE_FILES } from './data/tables';

/** A column of the legend: [label] is the name on the pages, [column] the header in the files. */
export interface LegendColumn { key: string; label: string; column: string; type: string; unit: string; description: string; table: string }
export interface LegendFile { file: string; columns: LegendColumn[] }

/** The one exception to "a name comes from the legend": the pages say fix where the files say bugfix commit. */
export const OWN_LABELS: Record<string, string> = { bugfixCommits: 'Fixes', bugfixCommitRatio: 'Fix Ratio', bugfixStorms: 'Fix Storms' };
const inWordsOfThePages = (text: string): string => text.replaceAll('Bugfix Commit Ratio', 'Fix Ratio').replaceAll('Bugfix Commits', 'Fixes');

/** The JSON key of a label: its words in camel case. */
export const camelKey = (label: string): string => label.split(/[^A-Za-z0-9]+/).filter(Boolean)
  .map((w, i) => (i === 0 ? w.toLowerCase() : w[0].toUpperCase() + w.slice(1).toLowerCase())).join('');

let read: LegendFile[] | undefined;
/** The legend of the run, grouped by the tables of the pages. */
export function legendFiles(): LegendFile[] {
  read ??= group();
  return read;
}

function group(): LegendFile[] {
  let rows;
  try {
    ({ rows } = readTable<{ file: string; column: string; type: string; unit: string; description: string }>('metrics_legend'));
  } catch {
    return [];
  }
  const nameOf = new Map<string, string>(Object.entries(TABLE_FILES).flatMap(([name, files]) => files.map((f) => [f, name] as const)));
  const found = new Map<string, LegendColumn[]>();
  for (const r of rows) {
    const file = nameOf.get(r.file) ?? r.file;
    const columns = found.get(file) ?? [];
    const key = camelKey(r.column);
    if (!columns.some((c) => c.key === key)) columns.push({ key, label: OWN_LABELS[key] ?? r.column, column: r.column, type: r.type, unit: r.unit, description: inWordsOfThePages(r.description), table: r.file });
    found.set(file, columns);
  }
  return [...found].map(([file, columns]) => ({ file, columns }));
}

/** A key without an entry in the legend, split at its capitals: `linesOfCode` is Lines Of Code. */
export const words = (key: string): string => key.replace(/([a-z0-9])([A-Z])/g, '$1 $2').replace(/^./, (c) => c.toUpperCase());
