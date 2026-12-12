// The overview of the hotspots: where the lists agree (a matrix) and where the hotspots lie (counts per subsystem).
import { relativeName } from './cells';
import { HOTSPOTS, type HotspotKey } from './hotspots';

type Row = Record<string, unknown>;

/** The colour of each list, the same in the bars and their legend: blues for classes, greens for packages, amber for methods. */
export const HOTSPOT_COLORS: Record<HotspotKey, string> = {
  complexAndWidelyUsed: '#4f6578', dominantMethod: '#6b87a0', broadClasses: '#9db3c6',
  cycleHubs: '#3f7f6f', zoneOfPain: '#6fae9d', mostDependent: '#a9d1c5',
  topMethods: '#b0793a'
};

/** How many parts a reader should be able to tell apart in the bars. */
const WANTED_SUBSYSTEMS = 5;
const MAX_DEPTH = 8;

/** The first [depth] segments of a package below the root package of the JAR; the root package itself is "(root)". */
export function subsystemOf(packageName: string, root: string, depth = 1): string {
  const relative = relativeName(packageName, root);
  if (relative === '' || relative === root) return '(root)';
  return relative.split('.').slice(0, depth).join('.');
}

/** The package of a class name; a nested class (Outer$Inner) lies in the package of its outer class. */
export function packageOfClass(className: string): string {
  const at = className.lastIndexOf('.');
  return at < 0 ? '' : className.slice(0, at);
}

const PACKAGE_KEY: Record<HotspotKey, (row: Row) => string> = {
  complexAndWidelyUsed: (r) => packageOfClass(String(r.class)),
  dominantMethod: (r) => packageOfClass(String(r.class)),
  broadClasses: (r) => packageOfClass(String(r.class)),
  cycleHubs: (r) => String(r.package),
  zoneOfPain: (r) => String(r.package),
  mostDependent: (r) => String(r.package),
  topMethods: (r) => packageOfClass(String(r.class))
};

/**
 * The depth below the root package at which the packages fall into at least WANTED_SUBSYSTEMS parts, or the depth
 * after which they stop falling apart. A JAR whose code all lies under one package (org.hibernate) needs depth 2.
 */
export function subsystemDepth(packages: string[], root: string): number {
  let best = 1;
  let distinct = 0;
  for (let depth = 1; depth <= MAX_DEPTH; depth += 1) {
    const count = new Set(packages.map((p) => subsystemOf(p, root, depth))).size;
    if (count > distinct) {
      best = depth;
      distinct = count;
    }
    if (count >= WANTED_SUBSYSTEMS) break;
  }
  return best;
}

export interface SubsystemCount { subsystem: string; total: number; counts: Record<HotspotKey, number> }

/** How many entries of each hotspot list lie in each subsystem, the one with the most entries first. */
export function subsystemCounts(lists: Record<HotspotKey, Row[]>, root: string): SubsystemCount[] {
  const entries = HOTSPOTS.flatMap(({ key }) => (lists[key] ?? []).map((row) => ({ key, pkg: PACKAGE_KEY[key](row) })));
  const depth = subsystemDepth(entries.map((e) => e.pkg), root);
  const bySubsystem = new Map<string, SubsystemCount>();
  for (const { key, pkg } of entries) {
    const subsystem = subsystemOf(pkg, root, depth);
    let entry = bySubsystem.get(subsystem);
    if (!entry) {
      entry = { subsystem, total: 0, counts: Object.fromEntries(HOTSPOTS.map((h) => [h.key, 0])) as Record<HotspotKey, number> };
      bySubsystem.set(subsystem, entry);
    }
    entry.counts[key] += 1;
    entry.total += 1;
  }
  return [...bySubsystem.values()].sort((a, b) => b.total - a.total || a.subsystem.localeCompare(b.subsystem));
}

export interface MatrixRow { name: string; marks: boolean[]; count: number }

/**
 * The places that are in at least one of the lists, those in the most lists first, then the best rank; the marks follow
 * [listKeys]. It reads the lists of the summary, which hold the same places as the columns Hotspot Count and Hotspot
 * Lists of classes and packages, so the Summary does not have to load the tables.
 */
export function matrixRows(lists: Record<HotspotKey, Row[]>, nameKey: string, listKeys: HotspotKey[]): MatrixRow[] {
  const places = new Map<string, { marks: boolean[]; best: number }>();
  listKeys.forEach((key, column) => {
    (lists[key] ?? []).forEach((row, rank) => {
      const name = String(row[nameKey]);
      const place = places.get(name) ?? { marks: listKeys.map(() => false), best: rank };
      place.marks[column] = true;
      place.best = Math.min(place.best, rank);
      places.set(name, place);
    });
  });
  return [...places.entries()]
    .map(([name, p]) => ({ name, marks: p.marks, count: p.marks.filter(Boolean).length, best: p.best }))
    .sort((a, b) => b.count - a.count || a.best - b.best || a.name.localeCompare(b.name))
    .map(({ name, marks, count }) => ({ name, marks, count }));
}
