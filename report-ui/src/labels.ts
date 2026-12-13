import { loadFile } from './data/loader';

/** Words of the report that are no column of a data file, by key. */
const WORDS: Record<string, string> = {
  topMethod: 'Top Method', topMethodCc: 'Top Method CC', topMethodLine: 'Top Method Line', reasons: 'Reasons', impact: 'Impact', inTangle: 'In Tangle'
};

let names: Map<string, string> | undefined;

/** The name of every column of the packages, classes and methods tables, from the legend (the first table wins). */
function modelNames(): Map<string, string> {
  if (!names) {
    names = new Map();
    try {
      const legend = loadFile('legend') as unknown as { files: { file: string; columns: { key: string; label?: string }[] }[] };
      for (const file of ['packages', 'classes', 'methods']) {
        for (const c of legend.files.find((f) => f.file === file)?.columns ?? []) {
          if (c.label && !names.has(c.key)) {
            names.set(c.key, c.label);
          }
        }
      }
    } catch {
      // no legend loaded: the keys are split into words
    }
  }
  return names;
}

/** The name of a metric key: the column name of the model. A key the legend does not know is split at its capitals. */
export function labelOf(key: string): string {
  const known = WORDS[key] ?? modelNames().get(key);
  if (known) {
    return known;
  }
  const words = key.replace(/([a-z0-9])([A-Z])/g, '$1 $2').toLowerCase();
  return words.charAt(0).toUpperCase() + words.slice(1);
}
