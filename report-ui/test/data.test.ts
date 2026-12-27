// The data of the sample reports: the tables of the pages, the legend, the links and the trace.
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DATA } from '../scripts/pageData';
import { DataError, readTable } from '../src/data/loader';
import { filesOf, loadTable, TABLE_FILES, type TableName } from '../src/data/tables';
import { commitCount, commitUrl, itemUrl, missingInsights, type Run } from '../src/run';
import { askedClasses, Trace } from '../src/trace';
import { jsonRows, sampleWindow } from './sample';

const NAMES = Object.keys(TABLE_FILES) as TableName[];
const all = [...new Set(Object.values(DATA).flat())];
const full = sampleWindow('full', all);
const plain = sampleWindow('plain', all);
const run = (w: Window) => w.GITLENS!.summary as unknown as Run;

describe('a table of the report', () => {
  it.each(NAMES)('%s has the rows and values of its JSON file', (name) => {
    const [file] = filesOf([name]);
    const shown = readTable(file, full);
    expect(shown.available).toBe(true);
    expect(shown.rows).toEqual(jsonRows('full', file));
  });
  it('joins the two tables of the commits', () => {
    const { rows, keys } = loadTable('commits', full);
    const risk = new Map(jsonRows('full', 'insight_commit_risk').map((r) => [r.commitSha, r.commitRiskScore]));
    expect(rows).toHaveLength(risk.size);
    expect(rows.every((r) => r.commitRiskScore === risk.get(r.commitSha))).toBe(true);
    expect(new Set(keys).size).toBe(keys.length);
  });
  it('writes the kinds in words', () => {
    expect(new Set(loadTable('work-items', full).rows.map((r) => r.issueKeyKind))).toEqual(new Set(['pull request', 'ticket']));
    expect(new Set(loadTable('commits', full).rows.map((r) => r.fixSource))).toEqual(new Set([null, 'ticket', 'message']));
  });
  it('is not available when the run did not write it', () => {
    expect(loadTable('ownership', plain)).toMatchObject({ available: false, rows: [] });
    expect(() => readTable('nothing', full)).toThrow(DataError);
  });
});

describe('the legend', () => {
  beforeEach(() => { vi.resetModules(); vi.stubGlobal('window', full); });
  afterEach(() => vi.unstubAllGlobals());
  it('has an entry for every column of every table', async () => {
    const { legendFiles } = await import('../src/labels');
    const missing = NAMES.flatMap((name) => {
      const keys = new Set(legendFiles().find((f) => f.file === name)?.columns.map((c) => c.key));
      return loadTable(name, full).keys.filter((k) => !keys.has(k)).map((k) => `${name}.${k}`);
    });
    expect(missing).toEqual([]);
  });
  it('says fixes where the files say bugfix commits, and names the column of the file', async () => {
    const { legendFiles } = await import('../src/labels');
    const own = legendFiles().flatMap((f) => f.columns).filter((c) => c.label !== c.column);
    expect(new Set(own.map((c) => `${c.column} is ${c.label}`))).toEqual(new Set(['Bugfix Commits is Fixes', 'Bugfix Commit Ratio is Fix Ratio', 'Bugfix Storms is Fix Storms']));
  });
});

describe('the trace', () => {
  const trace = new Trace(full.GITLENS!.trace as never);
  it('gives every work item its commits, and by the way it got them', () => {
    loadTable('work-items', full).rows.forEach((r, i) => {
      const found = trace.commitsOf(i);
      expect([found.length, found.filter((c) => c.origin === 'merge').length, trace.classesOf(i).size]).toEqual([r.commits, r.commitsFromMerge, r.classes]);
    });
  });
  it('gives every class its commits', () => {
    loadTable('classes', full).rows.forEach((r, i) => expect(trace.commitsOfClasses(new Set([i])).size).toBe(r.commits));
  });
});

describe('the addresses', () => {
  it('come from the settings of the run', () => {
    expect(commitUrl(run(full), 'abc')).toBe('https://git.example.org/shop/commit/abc');
    const items = loadTable('work-items', full).rows.map((r) => String(r.issueKey));
    const trace = new Trace(full.GITLENS!.trace as never);
    const url = (key: string) => itemUrl(run(full), key, trace.linkOf(items.indexOf(key)));
    expect([url('SHOP-1'), url('#12')]).toEqual(['https://tracker.example.org/browse/SHOP-1', 'https://git.example.org/shop/issues/12']);
    expect(url('<IMG SRC=X ONERROR=ALERT(1)>')).toBeUndefined();
  });
  it('are missing without settings', () => expect([commitUrl(run(plain), 'abc'), itemUrl(run(plain), 'SHOP-1', -1)]).toEqual([undefined, undefined]));
  it('hold a key with markup only encoded', () => {
    const odd = { summary: { config: { links: { commit: null, issueKeys: [{ pattern: 'a', url: 'https://a.example/{key}' }, { pattern: '.', url: 'https://b.example/{key}' }] } } } } as unknown as Run;
    expect(itemUrl(odd, '"><x>$&', 1)).toBe('https://b.example/%22%3E%3Cx%3E%24%26');
  });
});

describe('classes of one name in two files', () => {
  const odd = sampleWindow('odd', all);
  const classes = loadTable('classes', odd).rows;
  const two = classes.filter((r) => r.class === 'org.acme.shop.Task');
  it('are told apart by their path in every table of classes', () => {
    expect(two.map((r) => r.commits)).toEqual([3, 1]);
    for (const name of ['churn-size', 'history-risk'] as const) {
      const rows = loadTable(name, odd).rows;
      expect(rows.map((r) => r.filePath), name).toEqual(classes.map((r) => r.filePath));
    }
    for (const row of loadTable('repeat-offenders', full).rows) {
      expect(loadTable('classes', full).rows.find((c) => c.filePath === row.filePath)).toMatchObject({ class: row.class, commits: row.commits });
    }
  });
  it('are asked for by the file, or by the name for both', () => {
    expect(askedClasses(classes, { file: String(two[1].filePath), class: 'org.acme.shop.Task' }).size).toBe(1);
    expect(askedClasses(classes, { class: 'org.acme.shop.Task' }).size).toBe(2);
    expect(askedClasses(classes, { file: 'gone.java' }).size).toBe(0);
  });
  it('has the address that a pattern of the run gives, also one that only Java reads', () => {
    expect(itemUrl(run(odd), 'BIG IMPORT', new Trace(odd.GITLENS!.trace as never).linkOf(0))).toBe('https://tracker.example.org/browse/BIG%20IMPORT');
  });
});

it('names the insights that a run left out', () => {
  const part = run(sampleWindow('part', all));
  expect(missingInsights(part, 'commit_messages', 'features', 'commit_risk')).toEqual(['features', 'commit_risk']);
  expect(missingInsights(run(full), 'features')).toEqual([]);
});

it('counts the commits after the filters', () => expect(commitCount(run(full))).toBe(jsonRows('full', 'insight_commit_messages').length));
