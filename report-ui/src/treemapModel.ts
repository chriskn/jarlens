import type { Row } from './data/loader';

export type Level = 'classes' | 'packages';

const num = (row: Row, key: string) => Number(row[key]) || 0;

/** What a tile's area shows; the label names the unit of the level (a class has methods, a package has classes). A size may exist on one level only. */
export interface SizeOption { id: string; label: Record<Level, string>; of: Partial<Record<Level, (row: Row) => number>> }

export const SIZES: SizeOption[] = [
  { id: 'instructions', label: { classes: 'Instructions', packages: 'Instructions' }, of: { classes: (r) => num(r, 'instructions'), packages: (r) => num(r, 'totalInstructions') } },
  { id: 'members', label: { classes: 'Methods', packages: 'Classes' }, of: { classes: (r) => num(r, 'methodCount'), packages: (r) => num(r, 'classes') } },
  { id: 'coupling', label: { classes: 'Coupling (Ca + Ce)', packages: 'Coupling (Ca + Ce)' }, of: { classes: (r) => num(r, 'afferentCoupling') + num(r, 'efferentCoupling'), packages: (r) => num(r, 'coupling') } }
];

/** The sizes a level offers. */
export const sizesFor = (level: Level): SizeOption[] => SIZES.filter((s) => s.of[level] !== undefined);

/** What a tile's colour shows: the key of a class, the key of a package and how a package value comes about. */
export interface ColourOption { id: string; label: Record<Level, string>; classKey: string; packageKey: string; packageAgg: string }

// The first five are ready-made pairs as in NDepend and have a limit, so their steps are fixed; the last has none.
export const COLOURS: ColourOption[] = [
  { id: 'complexity', label: { classes: 'WMC', packages: 'Max class WMC' }, classKey: 'wmc', packageKey: 'maxWmc', packageAgg: 'the highest class complexity' },
  { id: 'coupling', label: { classes: 'Coupling (CBO)', packages: 'Coupling (Ca + Ce)' }, classKey: 'cbo', packageKey: 'coupling', packageAgg: 'Ca + Ce, the class dependencies across the package boundary' },
  { id: 'cohesion', label: { classes: 'LCOM4', packages: 'Avg LCOM4' }, classKey: 'lcom4', packageKey: 'avgLcom4', packageAgg: 'the average of its classes' },
  { id: 'method', label: { classes: 'Max method CC', packages: 'Max method CC' }, classKey: 'maxMethodCc', packageKey: 'maxMethodCc', packageAgg: 'the most complex method' },
  { id: 'instability', label: { classes: 'Instability', packages: 'Instability' }, classKey: 'instability', packageKey: 'instability', packageAgg: 'the package value' },
  { id: 'violations', label: { classes: 'Violations', packages: 'Violations' }, classKey: 'violations', packageKey: 'violations', packageAgg: 'the sum of the violations of its classes and methods' }
];

export interface Tile { name: string; package: string; size: number; colour: number }

/**
 * The tiles of one level, the biggest first. A tile without area cannot be drawn: those are counted, not dropped silently.
 * The rows are the visible ones, so the filter of the package table narrows the treemap.
 */
export function tiles(level: Level, packages: Row[], classes: Row[], size: SizeOption, colour: ColourOption): { tiles: Tile[]; skipped: number } {
  const sizeOf = size.of[level];
  if (!sizeOf) {
    return { tiles: [], skipped: 0 };
  }
  const isClass = level === 'classes';
  const key = isClass ? colour.classKey : colour.packageKey;
  const all = (isClass ? classes : packages).map((r) => ({
    name: String(r[isClass ? 'class' : 'package']),
    package: String(r.package),
    size: sizeOf(r),
    colour: num(r, key)
  }));
  const drawn = all.filter((t) => t.size > 0).sort((a, b) => b.size - a.size);
  return { tiles: drawn, skipped: all.length - drawn.length };
}

/** The tiles of a class treemap grouped by package, the shape ECharts draws as nested rectangles. */
export function groupByPackage<T extends { package: string }>(leaves: T[]): { name: string; children: T[] }[] {
  const byPackage = new Map<string, T[]>();
  for (const leaf of leaves) {
    const group = byPackage.get(leaf.package);
    if (group) {
      group.push(leaf);
    } else {
      byPackage.set(leaf.package, [leaf]);
    }
  }
  return [...byPackage].map(([name, children]) => ({ name, children }));
}
