// The simulation of the page Ownership against the cases that the command `offboard` is tested against too.
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';
import { simulate, splitAuthors } from '../src/offboard';

interface Case { name: string; coverage: number; removed: string[]; files: Record<string, string[]>; affected: string[]; orphaned: string[]; before: number; after: number }
const cases = JSON.parse(readFileSync(join(__dirname, '..', '..', 'src', 'test', 'resources', 'offboard', 'offboard-cases.json'), 'utf8')) as Case[];

describe('the simulation gives the results of the command', () => {
  it.each(cases)('$name', (c) => {
    // the table joins the names with a semicolon, which a name can hold too
    const names = Object.values(c.files).flat();
    const files = Object.entries(c.files).map(([path, authors]) => ({ path, authors: splitAuthors(authors.join(';'), names) }));
    const r = simulate(files, new Set(c.removed), c.coverage);
    expect([r.affected.map((f) => f.path), r.orphaned.map((f) => f.path), r.before, r.after]).toEqual([c.affected, c.orphaned, c.before, c.after]);
  });
  it('has no Truck Factor without files', () => expect(simulate([], new Set(['ann']), 0.5)).toMatchObject({ files: 0, before: 0, after: 0 }));
});
