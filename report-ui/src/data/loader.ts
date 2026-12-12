export const SCHEMA_VERSION = 1;

export type Row = Record<string, unknown>;

declare global {
  interface Window {
    JARLENS?: Record<string, { schemaVersion: number } & Record<string, unknown>>;
  }
}

export class DataError extends Error {}

/** The content of data/<name>.js: `window.JARLENS.<name> = { "schemaVersion": 1, "<array>": [...] }`. */
export function loadFile(name: string, source: Window = window): { schemaVersion: number } & Record<string, unknown> {
  const file = source.JARLENS?.[name];
  if (!file) {
    throw new DataError(`data/${name}.js is missing or did not load.`);
  }
  if (file.schemaVersion !== SCHEMA_VERSION) {
    throw new DataError(
      `data/${name}.js has schema version ${String(file.schemaVersion)}, this report reads version ${SCHEMA_VERSION}.`
    );
  }
  return file;
}

export function loadRows<T = Row>(name: string, array: string, source: Window = window): T[] {
  const rows = loadFile(name, source)[array];
  if (!Array.isArray(rows)) {
    throw new DataError(`data/${name}.js has no list "${array}".`);
  }
  return rows as T[];
}

/** Runs [read] and returns its value, or the message of the data error to show in an error box. */
export function guard<T>(read: () => T): { value: T; error?: undefined } | { value?: undefined; error: string } {
  try {
    return { value: read() };
  } catch (e) {
    if (e instanceof DataError) {
      return { error: e.message };
    }
    throw e;
  }
}
