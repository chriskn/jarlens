/** The schema version of each data file that this report reads (the writer numbers every file; summary is at 4, violations at 3, the others at 2). */
const VERSIONS: Record<string, number> = { summary: 4, violations: 3 };
export const versionOf = (name: string): number => VERSIONS[name] ?? 2;

export type Row = Record<string, unknown>;

declare global {
  interface Window {
    JARLENS?: Record<string, { schemaVersion: number } & Record<string, unknown>>;
  }
}

export class DataError extends Error {}

/** The content of data/<name>.js: `window.JARLENS.<name> = { "schemaVersion": 2, "<array>": [...] }`. */
export function loadFile(name: string, source: Window = window): { schemaVersion: number } & Record<string, unknown> {
  const file = source.JARLENS?.[name];
  if (!file) {
    throw new DataError(`data/${name}.js is missing or did not load.`);
  }
  if (file.schemaVersion !== versionOf(name)) {
    throw new DataError(
      `data/${name}.js has schema version ${String(file.schemaVersion)}, this report reads version ${versionOf(name)}.`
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

/** The legend of a file: its columns in the order of the JSON file, written by the data writer. */
export function columnKeys(file: string, source: Window = window): string[] {
  const legend = loadFile('legend', source) as unknown as { files: { file: string; columns: { key: string }[] }[] };
  const entry = legend.files.find((f) => f.file === file);
  if (!entry) {
    throw new DataError(`data/legend.js has no columns for ${file}.`);
  }
  return entry.columns.map((c) => c.key);
}

/** One entry of `shards.js`: the rows of a package and the scripts (keys) that hold them. */
export interface ShardEntry {
  package: string;
  rows: number;
  keys: string[];
}

export interface ShardManifest {
  methods: ShardEntry[];
  classDependencies: ShardEntry[];
  graph: ShardEntry[];
}

export const loadManifest = (source: Window = window): ShardManifest =>
  loadFile('shards', source) as unknown as ShardManifest;

/** The shard entry of a package in one list of the manifest, if it has rows. */
export const shardOf = (entries: ShardEntry[], pkg: string): ShardEntry | undefined =>
  entries.find((e) => e.package === pkg);

/**
 * Loads data/<key>.js (a shard) the way a page loads its other scripts and returns what it set. A script that cannot
 * be loaded gives no error of its own in the browser, so this rejects with a [DataError] that names the file.
 */
export function loadScript(key: string, source: Window = window, doc?: Document): Promise<Record<string, unknown>> {
  const present = source.JARLENS?.[key];
  if (present) {
    return Promise.resolve(present);
  }
  return new Promise((resolve, reject) => {
    const page = doc ?? document;
    const script = page.createElement('script');
    script.src = `data/${key}.js`;
    script.onload = () => {
      const loaded = source.JARLENS?.[key];
      loaded ? resolve(loaded) : reject(new DataError(`data/${key}.js loaded but did not set its data.`));
    };
    script.onerror = () => reject(new DataError(`data/${key}.js was not found or did not load.`));
    page.head.appendChild(script);
  });
}

/** The rows of the shards [keys], in order; `array` names the list in each file (`methods`, `dependencies`). */
export async function loadShardRows(keys: string[], array: string, source: Window = window, doc?: Document): Promise<Row[]> {
  const files = await Promise.all(keys.map((key) => loadScript(key, source, doc)));
  return files.flatMap((file, i) => {
    const rows = file[array];
    if (!Array.isArray(rows)) {
      throw new DataError(`data/${keys[i]}.js has no list "${array}".`);
    }
    return rows as Row[];
  });
}
