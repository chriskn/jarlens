// The lines of the graph picture. One rule decides every line, and the rule is written here once:
//
//   A class dependency a -> b (a pair of classes) is drawn on exactly one line, between what stands for a and what
//   stands for b in the picture. Nothing is drawn twice, nothing is lost, and a dependency inside one folded box has no line.
//
//   What stands for a class (rep): the class itself when its package is *open* (the level, or a package that is unfolded
//   with every package above it down from the level unfolded too), the folded box that holds it otherwise: the first
//   package that is not unfolded on the way from the level down to the class's package.
//
//   - class -> class (both packages open): one line per dependency, in the style of its type, no number.
//   - class -> box and box -> class: one line per class and box, the number is the dependencies behind it.
//   - box -> box (neither package open): one line per pair of boxes, the number is the dependencies behind it.
//
// A line is *internal* (the page can hide it) when both ends are siblings: they sit directly in the same unfolded package,
// which is not the level (two classes of a package, a class and a sub-package of it, two of its sub-packages).
//
// Dependencies to or from a package outside the level are not drawn; those of a class of the level that is not drawn
// (the node budget) are not drawn either: the page lists such classes below the picture.
import type { ElementDefinition } from 'cytoscape';
import type { Row } from './data/loader';

/** The rows of one package shard. */
export interface Shard {
  classes: Row[];
  edges: Row[];
  external: Row[];
  /** The class dependencies of the classes of the package (the class-dependencies shard), to classes of any package. */
  dependencies?: Row[];
}

/** The unfolded boxes by id; a box without classes of its own has an empty shard. */
export type Unfolded = ReadonlyMap<string, Shard>;

const OUT = 'out';
const IN = 'in';

const num = (value: unknown) => Number(value) || 0;
const text = (value: unknown) => String(value ?? '');

/** Whether [name] is [root] or lies below it. */
export const under = (name: string, root: string) => name === root || name.startsWith(`${root}.`);

/** Whether a package row is drawn as an unfolded box: it is in [unfolded] and holds something (else it stays a plain box). */
export function isUnfoldedBox(n: Row, unfolded: Unfolded): boolean {
  const shard = unfolded.get(text(n.id));
  return shard !== undefined && (num(n.children) + num(n.ownClasses) > 0 || shard.classes.length > 0);
}

/** A line with its count as the label and the width that follows it. */
export const line = (id: string, source: string, target: string, label: number, cyclic: boolean, extra: string[] = []): ElementDefinition => ({
  group: 'edges',
  data: { id, source, target, label: String(label), width: Math.min(8, 1.5 + Math.log10(Math.max(label, 1)) * 2) },
  classes: [...extra, cyclic ? 'cycle' : ''].filter(Boolean).join(' ')
});

/** What stands for a package in the picture: a folded box, or its own classes (it is open), or nothing (outside the level). */
type Stands = { box: string } | { open: true } | undefined;

interface End {
  /** The id of the node in the picture: a class or a box. */
  id: string;
  /** The package the node sits directly in: the package of a class, the parent of a box. */
  container: string;
}

const rowKey = (cls: string, pkg: string, direction: string) => `${cls}\u0000${pkg}\u0000${direction}`;

/**
 * The lines of the picture of [level] with the packages in [unfolded] unfolded (the level counts as unfolded, its shard is
 * the one of its drawn classes). [pairs] holds every package dependency (from, to, classes, cyclic), the shards hold the
 * dependencies of their classes.
 */
export function drawnLines(nodes: Row[], pairs: Row[], level: string, unfolded: Unfolded): ElementDefinition[] {
  const byId = new Map(nodes.map((n) => [text(n.id), n]));
  const chainOf = (id: string): string[] => {
    const path: string[] = [];
    for (let p: string | undefined = id; p; p = text(byId.get(p)?.parent)) path.unshift(p);
    return path;
  };
  const inLevel = (id: string) => level === '' || under(id, level);
  const below = (id: string) => chainOf(id).filter((p) => level === '' || (p !== level && under(p, level)));
  const isOpenBox = (id: string) => id === level || (byId.has(id) && isUnfoldedBox(byId.get(id)!, unfolded));

  /** Where [pkg] stands: the first package not unfolded on the way down from the level, or its own classes. */
  const stands = (pkg: string): Stands => {
    if (!inLevel(pkg) || (pkg !== level && !byId.has(pkg))) return undefined;
    for (const p of below(pkg)) if (!isOpenBox(p)) return { box: p };
    return { open: true };
  };

  // the classes that are drawn: those of the shards of open packages
  const packageOf = new Map<string, string>();
  unfolded.forEach((shard, pkg) => {
    if (stands(pkg) && 'open' in stands(pkg)!) shard.classes.forEach((c) => packageOf.set(text(c.class), pkg));
  });
  const classEnd = (cls: string): End => ({ id: cls, container: packageOf.get(cls)! });
  const boxEnd = (box: string): End => ({ id: box, container: text(byId.get(box)?.parent) });

  // a line is internal when its two ends are siblings: they sit directly in the same unfolded package, which is not the
  // level. A line between a package and its sub-package, or between packages with other parents, is not internal.
  const inside = (a: End, b: End) => a.container === b.container && a.container !== level && isOpenBox(a.container);
  const result: ElementDefinition[] = [];
  const add = (id: string, from: End, to: End, count: number, cyclic: boolean, extra: string[]) =>
    result.push(line(id, from.id, to.id, count, cyclic, [...extra, inside(from, to) ? 'internal' : ''].filter(Boolean)));

  // class -> class: a dependency between two drawn classes of two packages; what it covers is not counted again below
  const spent = new Map<string, number>();
  const take = (key: string) => spent.set(key, (spent.get(key) ?? 0) + 1);
  unfolded.forEach((shard, pkg) => (shard.dependencies ?? []).forEach((d) => {
    const from = text(d.from);
    const to = text(d.to);
    if (packageOf.get(from) !== pkg || !packageOf.has(to) || packageOf.get(to) === pkg) return;
    take(rowKey(from, packageOf.get(to)!, OUT));
    take(rowKey(to, pkg, IN));
    const type = text(d.type);
    const classes = ['class-edge', d.cyclic === true ? 'cycle' : ''].filter(Boolean);
    const a = classEnd(from);
    const b = classEnd(to);
    result.push({
      group: 'edges',
      data: { id: `${from}>${to}>${type}`, source: from, target: to, type },
      classes: [...classes, inside(a, b) ? 'internal' : ''].filter(Boolean).join(' ')
    });
  }));

  // class -> box and box -> class: the rows of the shards of the drawn classes, added up per class and box
  const crossing = new Map<string, { from: End; to: End; count: number; cyclic: boolean; id: string }>();
  const cross = (key: string, id: string, from: End, to: End, count: number, cyclic: boolean) => {
    const found = crossing.get(key);
    if (found) {
      found.count += count;
      found.cyclic = found.cyclic || cyclic;
    } else {
      crossing.set(key, { from, to, count, cyclic, id });
    }
  };
  unfolded.forEach((shard, pkg) => shard.external.forEach((r) => {
    const cls = text(r.class);
    if (packageOf.get(cls) !== pkg) return;
    const other = text(r.package);
    const direction = text(r.direction);
    const left = num(r.classes) - (spent.get(rowKey(cls, other, direction)) ?? 0);
    const where = stands(other);
    if (left <= 0 || !where) return;
    const cyclic = r.cyclic === true;
    if ('box' in where) {
      const box = where.box;
      if (direction === OUT) cross(`${cls}>${box}`, `x:${cls}>${box}`, classEnd(cls), boxEnd(box), left, cyclic);
      else if (direction === IN) cross(`${box}>${cls}`, `x:${box}>${cls}`, boxEnd(box), classEnd(cls), left, cyclic);
    } else if (direction === OUT && other !== level) {
      // an open package whose class is not drawn: the rest stays on the package, nothing is lost silently
      cross(`${cls}>${other}`, `x:${cls}>${other}`, classEnd(cls), boxEnd(other), left, cyclic);
    }
  }));
  crossing.forEach((c) => add(c.id, c.from, c.to, c.count, c.cyclic, ['cross']));

  // box -> box: the package dependencies of two packages that both stand as a box, added up per pair of boxes
  const boxes = new Map<string, { from: string; to: string; count: number; cyclic: boolean }>();
  pairs.forEach((p) => {
    const a = stands(text(p.from));
    const b = stands(text(p.to));
    if (!a || !b || !('box' in a) || !('box' in b) || a.box === b.box) return;
    const key = `${a.box}>${b.box}`;
    const found = boxes.get(key) ?? { from: a.box, to: b.box, count: 0, cyclic: false };
    found.count += num(p.classes);
    found.cyclic = found.cyclic || p.cyclic === true;
    boxes.set(key, found);
  });
  boxes.forEach((b, key) => add(key, boxEnd(b.from), boxEnd(b.to), b.count, b.cyclic, []));
  return result;
}
