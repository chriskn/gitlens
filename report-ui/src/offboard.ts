// What if these people leave? The same procedure as the command of GitLens: the greedy Truck Factor over the authors by
// degree of authorship, with the coverage of the run.
export interface Owned { path: string; authors: string[] }
/** The authors of a file from the text of the table; a name in [whole] stays one author although it holds the separator. */
export function splitAuthors(joined: string, whole: Iterable<string>): string[] {
  let rest = `;${joined};`;
  const found: string[] = [];
  for (const name of whole) {
    if (name.includes(';') && rest.includes(`;${name};`)) {
      found.push(name);
      rest = rest.replace(`;${name};`, () => ';');
    }
  }
  return [...found, ...rest.split(';').filter(Boolean)].sort();
}

export interface Result { affected: Owned[]; orphaned: Owned[]; files: number; before: number; after: number }

/** Removes the author with the most files until fewer than [coverage] of the files have an author; ties go by name. */
export function truckFactor(files: Owned[], coverage: number): number {
  const byAuthor = new Map<string, number[]>();
  const left = files.map((f) => new Set(f.authors).size);
  files.forEach((f, i) => new Set(f.authors).forEach((a) => byAuthor.set(a, [...(byAuthor.get(a) ?? []), i])));
  let covered = left.filter((n) => n > 0).length;
  const order = [...byAuthor].sort(([a, x], [b, y]) => y.length - x.length || (a < b ? -1 : 1));
  let count = 0;
  for (const [, owned] of order) {
    if (files.length === 0 || covered / files.length < coverage) return count;
    for (const i of owned) if (--left[i] === 0) covered--;
    count++;
  }
  return count;
}

export function simulate(files: Owned[], removed: ReadonlySet<string>, coverage: number): Result {
  const after = files.map((f) => ({ path: f.path, authors: f.authors.filter((a) => !removed.has(a)) }));
  const affected = files.filter((f) => f.authors.some((a) => removed.has(a)));
  return {
    affected, files: files.length,
    orphaned: files.filter((f, i) => f.authors.length > 0 && after[i].authors.length === 0),
    before: truckFactor(files, coverage), after: truckFactor(after, coverage)
  };
}
