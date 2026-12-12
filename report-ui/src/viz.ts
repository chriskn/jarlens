import type { Row } from './data/loader';

export interface Dep { from: string; to: string; component?: string; cyclic?: boolean }

export interface Dsm {
  /** Names in matrix order: row i depends on column j. */
  order: string[];
  /** [column, row, count] for every dependency between two names of [order]. */
  cells: { col: number; row: number; count: number; cyclic: boolean }[];
}

/**
 * Orders the names so that a tangle stays together and every dependency between tangles points from an earlier
 * name to a later one: all cells outside a tangle then lie on one side of the diagonal, and a cell on the other
 * side is a dependency against the layering. Ties are broken by name, so the order is stable.
 */
export function buildDsm(names: string[], deps: Dep[], componentOf: (name: string) => string, limit = Infinity): Dsm {
  const unitOf = (name: string) => componentOf(name) || name;
  const present = new Set(names);
  const units = new Map<string, string[]>();
  for (const name of [...names].sort()) {
    units.set(unitOf(name), [...(units.get(unitOf(name)) ?? []), name]);
  }
  const out = new Map<string, Set<string>>();
  const indegree = new Map<string, number>([...units.keys()].map((u) => [u, 0]));
  for (const d of deps) {
    if (!present.has(d.from) || !present.has(d.to)) continue;
    const a = unitOf(d.from);
    const b = unitOf(d.to);
    if (a === b || out.get(a)?.has(b)) continue;
    out.set(a, (out.get(a) ?? new Set()).add(b));
    indegree.set(b, (indegree.get(b) ?? 0) + 1);
  }
  const ready = [...indegree].filter(([, n]) => n === 0).map(([u]) => u).sort();
  const sorted: string[] = [];
  const placed = new Set<string>();
  while (sorted.length < units.size) {
    if (ready.length === 0) {
      // a cycle that no tangle names (siblings of different levels): break it at the unit with the fewest unplaced
      // predecessors, so the rows are not lost and the cycle costs as few cells below the diagonal as possible
      const rest = [...indegree].filter(([u]) => !placed.has(u)).sort((a, b) => a[1] - b[1] || (a[0] < b[0] ? -1 : 1));
      ready.push(rest[0][0]);
    }
    const unit = ready.shift()!;
    if (placed.has(unit)) continue;
    placed.add(unit);
    sorted.push(unit);
    for (const next of [...(out.get(unit) ?? [])].sort()) {
      indegree.set(next, indegree.get(next)! - 1);
      if (indegree.get(next) === 0 && !placed.has(next)) {
        ready.push(next);
        ready.sort();
      }
    }
  }
  const order = sorted.flatMap((u) => units.get(u) ?? []).slice(0, limit);
  const index = new Map(order.map((n, i) => [n, i]));
  const cells = deps
    .filter((d) => index.has(d.from) && index.has(d.to) && d.from !== d.to)
    .map((d) => ({ col: index.get(d.to)!, row: index.get(d.from)!, count: 1, cyclic: d.cyclic === true }));
  return { order, cells };
}
