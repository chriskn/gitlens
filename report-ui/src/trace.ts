// The trace: work item to commits to classes, and back. The data file holds positions in the tables, no names.
import { loadFile, type Row } from './data/loader';

export interface ItemCommit { commit: number; origin: 'message' | 'merge' }

export class Trace {
  private readonly itemCommits: number[][];
  private readonly commitClasses: number[][];
  private readonly itemLinks: number[];
  constructor(source: { itemCommits: number[][]; commitClasses: number[][]; itemLinks: number[] } = loadFile('trace') as never) {
    this.itemCommits = source.itemCommits;
    this.commitClasses = source.commitClasses;
    this.itemLinks = source.itemLinks;
  }
  /** The position of the setting that gives the address of an item, -1 for none. The run applied its patterns. */
  linkOf(item: number): number { return this.itemLinks[item] ?? -1; }
  /** A commit that has the item from its merge is stored as -position - 1. */
  commitsOf(item: number): ItemCommit[] {
    return (this.itemCommits[item] ?? []).map((v) => (v < 0 ? { commit: -v - 1, origin: 'merge' } : { commit: v, origin: 'message' }));
  }
  /** The classes an item changed, each with the number of its commits. */
  classesOf(item: number): Map<number, number> {
    const found = new Map<number, number>();
    for (const { commit } of this.commitsOf(item)) for (const c of this.commitClasses[commit]) found.set(c, (found.get(c) ?? 0) + 1);
    return found;
  }
  /** The classes a commit changed. */
  classesOfCommit(commit: number): readonly number[] { return this.commitClasses[commit] ?? []; }
  /** The items of every commit, by the position of the commit. */
  itemsByCommit(): Map<number, number[]> {
    const found = new Map<number, number[]>();
    this.itemCommits.forEach((_, item) => this.commitsOf(item).forEach(({ commit }) => found.set(commit, [...(found.get(commit) ?? []), item])));
    return found;
  }
  /** The commits that changed one of the classes. */
  commitsOfClasses(classes: ReadonlySet<number>): Set<number> {
    return new Set(this.commitClasses.flatMap((list, i) => (list.some((c) => classes.has(c)) ? [i] : [])));
  }
  /** The items that changed one of the classes. */
  itemsOf(classes: ReadonlySet<number>): Set<number> {
    const commits = this.commitsOfClasses(classes);
    return new Set(this.itemCommits.flatMap((_, i) => (this.commitsOf(i).some((c) => commits.has(c.commit)) ? [i] : [])));
  }
}

/** The classes a link asks for: the one file, else every file with the class name. */
export const askedClasses = (classes: Row[], asked: { file?: string; class?: string }): Set<number> =>
  (asked.file ? positions(classes, 'filePath', asked.file) : asked.class ? positions(classes, 'class', asked.class) : new Set());

export const positions = (rows: Row[], key: string, value: string): Set<number> => new Set(rows.flatMap((r, i) => (r[key] === value ? [i] : [])));
