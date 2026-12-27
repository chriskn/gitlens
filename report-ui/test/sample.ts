import { readFileSync } from 'node:fs';
import { join } from 'node:path';

const ROOT = join(__dirname, '..');

export type Sample = 'full' | 'plain' | 'part' | 'odd';

/** The window of a page of a sample report with the data files that are asked for. */
export function sampleWindow(sample: Sample, files: readonly string[]): Window {
  const window = {} as Window;
  for (const file of files) new Function('window', readFileSync(join(ROOT, 'sample', sample, 'html', 'data', `${file}.js`), 'utf8'))(window);
  return window;
}

/** The rows of a JSON file of the same run. */
export const jsonRows = (sample: Sample, table: string): Record<string, unknown>[] =>
  (JSON.parse(readFileSync(join(ROOT, 'sample', sample, 'json', `gitlens_${table}.json`), 'utf8')) as { rows: Record<string, unknown>[] }).rows;
