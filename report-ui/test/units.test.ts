import { describe, expect, it } from 'vitest';
import { duration } from '../src/format';
import { link, parseParams } from '../src/links';
import { readTable } from '../src/data/loader';
import { camelKey } from '../src/labels';
import { periodOf, periodsBetween } from '../src/periods';
import { shortPackage } from '../src/cells';
import { formatTime } from '../src/time';
import { Trace } from '../src/trace';

describe('trace', () => {
  const t = new Trace({ itemCommits: [[0, -2], [1]], commitClasses: [[5], [5, 6]], itemLinks: [1] });
  it('keeps the origin and counts the commits per class', () => {
    expect(t.commitsOf(0)).toEqual([{ commit: 0, origin: 'message' }, { commit: 1, origin: 'merge' }]);
    expect([...t.classesOf(0)]).toEqual([[5, 2], [6, 1]]);
  });
  it('goes back from a class to its items', () => expect([...t.itemsOf(new Set([6]))]).toEqual([0, 1]));
});
describe('periods', () => {
  it('starts a week on Monday, over the end of a year', () => expect(periodOf('2020-01-01', 'week')).toBe('2019-12-30'));
  it('lists periods without a commit too', () => {
    expect(periodsBetween('2020-01-31', '2020-04-01', 'month')).toEqual(['2020-01', '2020-02', '2020-03', '2020-04']);
    expect(periodsBetween('2020-02-01', '2021-01-01', 'quarter')).toEqual(['2020 Q1', '2020 Q2', '2020 Q3', '2020 Q4', '2021 Q1']);
    expect(periodsBetween('2020-01-01', '2020-01-08', 'week')).toEqual(['2019-12-30', '2020-01-06']);
  });
});
it('reads a table of columns and lists', () => {
  const source = { GITLENS: { t: { schemaVersion: 3, available: true, columns: ['a', 'b'], rows: [[1, null]] } } } as unknown as Window;
  expect(readTable('t', source).rows).toEqual([{ a: 1, b: null }]);
});
it('keeps a work item with a # in a link', () => expect(parseParams(link('work-items', { item: '#12' }).split('?')[1]).item).toBe('#12'));
it('gives an item without a setting no address', () => expect([new Trace({ itemCommits: [], commitClasses: [], itemLinks: [1] }).linkOf(0), new Trace({ itemCommits: [], commitClasses: [], itemLinks: [] }).linkOf(3)]).toEqual([1, -1]));
it('keeps the root package whole and cuts the others', () => expect(['org.acme.shop', 'org.acme.shop.web.page.x', 'other.a.b'].map((n) => shortPackage(n, 'org.acme.shop', 2))).toEqual(['org.acme.shop', 'web.page', 'other.a']));
it('writes a time with its zone', () => expect([formatTime('2026-12-27T12:41:44Z'), formatTime('soon')]).toEqual(['2026-12-27 12:41:44 UTC', 'soon']));
it('writes a duration in words', () => expect([duration('12m'), duration('1y'), duration('0-4')]).toEqual(['12 months', '1 year', '0-4']));
it('makes the key of a label as the files do', () => expect(['Lines of Code', 'Commit SHA', 'Co-Authored Commits', 'DoA Main Author'].map(camelKey)).toEqual(['linesOfCode', 'commitSha', 'coAuthoredCommits', 'doaMainAuthor']));
