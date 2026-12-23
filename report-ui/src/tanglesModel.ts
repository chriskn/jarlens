import { count, plural } from './format';

export type TangleLevel = 'package' | 'class';

/** A row of the data files. The page reads of a tangle: id, level, size, cycles, backEdgeTotal, backEdgeClassDependencies and parentChildOnly. */
export type TangleRow = Record<string, unknown>;
/** A listed back edge or a class dependency: from and to name two packages or two classes. */
export type EdgeRow = Record<string, unknown>;
export type DependencyRow = Record<string, unknown>;

/** From coarse to fine, the order of the tabs. */
const LEVELS: readonly { level: TangleLevel; label: string }[] = [{ level: 'package', label: 'Packages' }, { level: 'class', label: 'Classes' }];

export interface LevelTab { level: TangleLevel; label: string; count: number }

/** The tabs of the levels that have tangles, with their counts. */
export function levelTabs(tangles: readonly TangleRow[]): LevelTab[] {
  return LEVELS
    .map((l) => ({ ...l, count: tangles.filter((t) => t.level === l.level).length }))
    .filter((tab) => tab.count > 0);
}

/** The level of the linked tangle, else the first tab. */
export function openingLevel(tangles: readonly TangleRow[], linkedId: string | undefined): TangleLevel | undefined {
  const linked = linkedId === undefined ? undefined : tangles.find((t) => t.id === linkedId)?.level;
  return (linked as TangleLevel | undefined) ?? levelTabs(tangles)[0]?.level;
}

/**
 * `CLSSCC_001: 4,712 classes, 43,852 cycles, 2,879 dependencies to cut`, for a package tangle followed by the class
 * dependencies behind them, `(5,534 class dependencies)`, and `, parent and child only` for such a tangle.
 */
export function tangleTitle(tangle: TangleRow): string {
  const members = tangle.level === 'class' ? plural(Number(tangle.size), 'class', 'classes') : plural(Number(tangle.size), 'package', 'packages');
  const cuts = Number(tangle.backEdgeTotal);
  const behind = tangle.level === 'class' ? '' : ` (${plural(Number(tangle.backEdgeClassDependencies), 'class dependency', 'class dependencies')})`;
  const parts = [members, plural(Number(tangle.cycles), 'cycle', 'cycles'), `${count(cuts)} ${cuts === 1 ? 'dependency' : 'dependencies'} to cut${behind}`];
  if (tangle.parentChildOnly === true) parts.push('parent and child only');
  return `${tangle.id}: ${parts.join(', ')}`;
}

/**
 * The class dependencies to cut: for a class tangle the dependency of each listed back edge, for a package tangle every
 * class dependency between the two packages of a listed back edge. In the order of the listed back edges.
 */
export function dependenciesToCut<D extends DependencyRow>(level: string, backEdges: readonly EdgeRow[], dependencies: readonly D[], packageOf: ReadonlyMap<string, string>): D[] {
  return backEdges.flatMap((edge) =>
    dependencies.filter((d) =>
      level === 'class'
        ? d.from === edge.from && d.to === edge.to
        : packageOf.get(String(d.from)) === edge.from && packageOf.get(String(d.to)) === edge.to
    )
  );
}

/** The packages whose class dependency shards the table needs: those the listed back edges start in. */
export function fromPackages(level: string, backEdges: readonly EdgeRow[], packageOf: ReadonlyMap<string, string>): string[] {
  const names = backEdges.map((e) => (level === 'class' ? (packageOf.get(String(e.from)) ?? String(e.from)) : String(e.from)));
  return [...new Set(names)];
}
