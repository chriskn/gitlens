export const SCHEMA_VERSION = 2;

export type Row = Record<string, unknown>;
type DataFile = { schemaVersion: number } & Record<string, unknown>;

declare global {
  interface Window { GITLENS?: Record<string, DataFile> }
}

export class DataError extends Error {}

/** The content of data/<name>.js. */
export function loadFile(name: string, source: Window = window): DataFile {
  const file = source.GITLENS?.[name];
  if (!file) throw new DataError(`data/${name}.js is missing or did not load.`);
  if (file.schemaVersion !== SCHEMA_VERSION) {
    throw new DataError(`data/${name}.js has schema version ${String(file.schemaVersion)}, this report reads version ${SCHEMA_VERSION}.`);
  }
  return file;
}

export interface Table<T = Row> { rows: T[]; keys: string[]; available: boolean }

/** A table: the file names the columns once and holds the rows as lists. `available` is false when the run did not write it. */
export function readTable<T = Row>(name: string, source: Window = window): Table<T> {
  const file = loadFile(name, source) as unknown as { available: boolean; columns: string[]; rows: unknown[][] };
  if (!Array.isArray(file.rows)) throw new DataError(`data/${name}.js has no rows.`);
  const keys = file.columns;
  const rows = file.rows.map((values) => {
    const row: Row = {};
    for (let i = 0; i < keys.length; i++) row[keys[i]] = values[i];
    return row as T;
  });
  return { rows, keys, available: file.available };
}

/** Runs [read] and returns its value, or the message of the data error to show in an error box. */
export function guard<T>(read: () => T): { value: T; error?: undefined } | { value?: undefined; error: string } {
  try {
    return { value: read() };
  } catch (e) {
    if (e instanceof DataError) return { error: e.message };
    throw e;
  }
}
