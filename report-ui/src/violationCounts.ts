import type { Row } from './data/loader';

/** How many violations (not the suppressed ones) each package, class and method has, from the rows of violations.js. */
export interface ViolationCounts {
  byPackage: Map<string, number>;
  byClass: Map<string, number>;
  /** Key: class, method name and descriptor, see {@link methodKey}. */
  byMethod: Map<string, number>;
}

export const methodKey = (cls: unknown, method: unknown, descriptor: unknown) => `${cls}|${method}|${descriptor}`;

export function countViolations(rows: Row[]): ViolationCounts {
  const counts: ViolationCounts = { byPackage: new Map(), byClass: new Map(), byMethod: new Map() };
  const add = (map: Map<string, number>, key: string) => map.set(key, (map.get(key) ?? 0) + 1);
  for (const row of rows) {
    if (row.suppressed === true) {
      continue;
    }
    if (row.package) add(counts.byPackage, String(row.package));
    if (row.class) add(counts.byClass, String(row.class));
    if (row.class && row.method) add(counts.byMethod, methodKey(row.class, row.method, row.descriptor));
  }
  return counts;
}
