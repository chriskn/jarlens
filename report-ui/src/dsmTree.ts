import type { Row } from './data/loader';
import { buildDsm } from './viz';

/**
 * The containment hierarchy of a Dependency Structure Matrix (as in Lattix): a package is the child of the package
 * with the longest shorter name, a class is the child of its package. Collapsed nodes are one row of the matrix; a
 * cell is the number of class dependencies between the classes under two rows.
 */
export interface TreeNode {
  id: string;
  level: 'package' | 'class';
  parent: string | null;
  children: string[];
  /** Classes under the node (1 for a class). */
  size: number;
}

export interface Tree {
  nodes: Map<string, TreeNode>;
  roots: string[];
}

export interface ClassDep { from: string; to: string; cyclic?: boolean }

export interface TreeFilter {
  /** Only these packages, with all their classes. */
  packages?: readonly string[];
  /** Only these classes, with the packages they are in. */
  classes?: readonly string[];
}

export interface TreeOptions {
  /**
   * A package with sub-packages keeps its own classes in one extra node `<package>#`, so that an expanded package
   * shows its sub-packages and one row for itself instead of every own class.
   */
  groupOwnClasses?: boolean;
}

/** The id of the node that holds the own classes of a package with sub-packages. */
export const ownClassesId = (pkg: string) => `${pkg}#`;
/** An id as the matrix shows it: the node of the own classes of a package says so. */
export const displayName = (id: string) => (id.endsWith('#') ? `${id.slice(0, -1)} (own)` : id);
/**
 * The name of a node in the outline: relative to its parent, so a package level that does not exist (`a.b` under `a`
 * when there is no `a.x`) is not cut off; a root is shown in full.
 */
export function outlineName(tree: Tree, id: string): string {
  const parent = tree.nodes.get(id)?.parent;
  if (id.endsWith('#')) return displayName(`${id.slice(id.slice(0, -1).lastIndexOf('.') + 1)}`);
  return parent ? id.slice(packageOfId(parent).length + 1) : id;
}

/** The package an id stands for: the package itself for the node of its own classes. */
export const packageOfId = (id: string) => (id.endsWith('#') ? id.slice(0, -1) : id);

export function buildTree(nodeRows: Row[], filter: TreeFilter = {}, options: TreeOptions = {}): Tree {
  const onlyPackages = filter.packages ? new Set(filter.packages) : undefined;
  const onlyClasses = filter.classes ? new Set(filter.classes) : undefined;
  const classRows = nodeRows.filter(
    (n) => n.level === 'class' && !n.external
      && (!onlyClasses || onlyClasses.has(String(n.name)))
      && (!onlyPackages || onlyPackages.has(String(n.package)))
  );
  const withClasses = new Set(classRows.map((c) => String(c.package)));
  const packageNames = nodeRows
    .filter((n) => n.level === 'package' && (onlyClasses ? withClasses.has(String(n.name)) : !onlyPackages || onlyPackages.has(String(n.name))))
    .map((n) => String(n.name))
    .sort();
  const names = new Set(packageNames);

  const nodes = new Map<string, TreeNode>();
  for (const name of packageNames) {
    nodes.set(name, { id: name, level: 'package', parent: null, children: [], size: 0 });
  }
  for (const name of packageNames) {
    // the longest shorter package name that ends at a dot boundary
    let cut = name.lastIndexOf('.');
    while (cut > 0 && !names.has(name.slice(0, cut))) cut = name.lastIndexOf('.', cut - 1);
    const parent = cut > 0 ? name.slice(0, cut) : null;
    nodes.get(name)!.parent = parent;
    if (parent) nodes.get(parent)!.children.push(name);
  }
  const withSubPackages = new Set(packageNames.filter((name) => nodes.get(name)!.children.length > 0));
  for (const c of classRows.sort((a, b) => String(a.name).localeCompare(String(b.name)))) {
    const id = String(c.name);
    const pkgId = String(c.package);
    if (!nodes.has(pkgId)) continue;
    const parent = options.groupOwnClasses && withSubPackages.has(pkgId) ? ownGroup(nodes, pkgId) : pkgId;
    nodes.set(id, { id, level: 'class', parent, children: [], size: 1 });
    nodes.get(parent)!.children.push(id);
    if (parent !== pkgId) nodes.get(parent)!.size++;
  }
  // sizes bottom-up: the longest names first
  for (const name of [...packageNames].sort((a, b) => b.length - a.length)) {
    const node = nodes.get(name)!;
    node.size = node.children.reduce((sum, child) => sum + nodes.get(child)!.size, 0);
  }
  const roots = packageNames.filter((n) => nodes.get(n)!.parent === null);
  return { nodes, roots };
}

/**
 * The classes alone, no packages: every shown class is a root, so the matrix is one flat list of classes (the package only
 * in the name). Names that are no class of the nodes, and external classes, are left out.
 */
export function buildFlatTree(nodeRows: Row[], classNames: readonly string[]): Tree {
  const wanted = new Set(classNames);
  const names = nodeRows
    .filter((n) => n.level === 'class' && !n.external && wanted.has(String(n.name)))
    .map((n) => String(n.name))
    .sort((a, b) => a.localeCompare(b));
  const nodes = new Map<string, TreeNode>(names.map((id) => [id, { id, level: 'class', parent: null, children: [], size: 1 }]));
  return { nodes, roots: names };
}

function ownGroup(nodes: Map<string, TreeNode>, pkgId: string): string {
  const id = ownClassesId(pkgId);
  if (!nodes.has(id)) {
    nodes.set(id, { id, level: 'package', parent: pkgId, children: [], size: 0 });
    nodes.get(pkgId)!.children.push(id);
  }
  return id;
}

/** The classes under a node. */
export function leavesOf(tree: Tree, id: string): string[] {
  const node = tree.nodes.get(id);
  if (!node) return [];
  if (node.level === 'class') return [id];
  return node.children.flatMap((child) => leavesOf(tree, child));
}

function chainOf(tree: Tree, id: string): string[] {
  const chain: string[] = [];
  for (let node = tree.nodes.get(id); node; node = node.parent ? tree.nodes.get(node.parent) : undefined) {
    chain.unshift(node.id);
  }
  return chain;
}

/**
 * Every dependency, filed under the parent of the two siblings it connects (the lowest common ancestor; '' for two
 * roots). The order of the children of a node only needs the dependencies filed under it.
 */
export function siblingDependencies(tree: Tree, deps: ClassDep[]): Map<string, { from: string; to: string; cyclic: boolean }[]> {
  const byParent = new Map<string, { from: string; to: string; cyclic: boolean }[]>();
  const chains = new Map<string, string[]>();
  const chain = (id: string) => chains.get(id) ?? chains.set(id, chainOf(tree, id)).get(id)!;
  for (const d of deps) {
    const a = chain(d.from);
    const b = chain(d.to);
    if (a.length === 0 || b.length === 0) continue;
    let i = 0;
    while (i < a.length && i < b.length && a[i] === b[i]) i++;
    if (i >= a.length || i >= b.length) continue; // one contains the other: no matrix cell
    const key = i === 0 ? '' : a[i - 1];
    const entry = { from: a[i], to: b[i], cyclic: d.cyclic === true };
    const list = byParent.get(key);
    if (list) list.push(entry);
    else byParent.set(key, [entry]);
  }
  return byParent;
}

/**
 * The rows of the matrix: the roots, where a node in [expanded] is replaced by its children. Siblings are ordered by
 * their dependencies (a tangle stays together, everything else points one way), so the order is stable and the
 * hierarchy stays contiguous.
 */
export function visibleRows(
  tree: Tree,
  expanded: ReadonlySet<string>,
  siblingDeps: Map<string, { from: string; to: string; cyclic: boolean }[]>,
  componentOf: (id: string) => string
): string[] {
  const ordered = (parent: string, ids: string[]) =>
    buildDsm(ids, siblingDeps.get(parent) ?? [], componentOf).order;
  const walk = (id: string): string[] => {
    const node = tree.nodes.get(id)!;
    if (!expanded.has(id) || node.children.length === 0) return [id];
    return ordered(id, node.children).flatMap(walk);
  };
  return ordered('', tree.roots).flatMap(walk);
}

export interface MatrixCell { col: number; row: number; count: number; cyclic: boolean }

/** The cells between the rows: each dependency counts for the rows that hold its two classes. */
export function aggregate(
  tree: Tree,
  rows: string[],
  deps: ClassDep[],
  componentOf: (id: string) => string
): MatrixCell[] {
  const rowOfLeaf = new Map<string, number>();
  rows.forEach((id, index) => leavesOf(tree, id).forEach((leaf) => rowOfLeaf.set(leaf, index)));
  const cells = new Map<string, MatrixCell>();
  for (const d of deps) {
    const row = rowOfLeaf.get(d.from);
    const col = rowOfLeaf.get(d.to);
    if (row === undefined || col === undefined || row === col) continue;
    const key = `${row}|${col}`;
    const cell = cells.get(key) ?? { col, row, count: 0, cyclic: false };
    cell.count++;
    cell.cyclic ||= d.cyclic === true;
    cells.set(key, cell);
  }
  // two rows in the same tangle are a cyclic cell, also when the dependencies below are no class tangle
  for (const cell of cells.values()) {
    const a = componentOf(rows[cell.row]);
    cell.cyclic ||= a !== '' && a === componentOf(rows[cell.col]);
  }
  return [...cells.values()];
}

/**
 * The rows that stand for a node of the outline: the row itself, every row under an opened package, or the row that
 * holds the node folded into it. Indices into [rows].
 */
export function rowsOfNode(tree: Tree, rows: string[], id: string): number[] {
  if (!tree.nodes.has(id)) return [];
  const chain = (of: string) => chainOf(tree, of);
  const wanted = chain(id);
  return rows.flatMap((row, index) => {
    const other = chain(row);
    const shorter = Math.min(wanted.length, other.length);
    return wanted.slice(0, shorter).every((part, i) => part === other[i]) ? [index] : [];
  });
}

/** The class dependencies behind every cell, by `row * rows.length + col`; one pass instead of one per hover. */
export function dependenciesByCell(tree: Tree, rows: string[], deps: ClassDep[]): Map<number, ClassDep[]> {
  const rowOfLeaf = new Map<string, number>();
  rows.forEach((id, index) => leavesOf(tree, id).forEach((leaf) => rowOfLeaf.set(leaf, index)));
  const byCell = new Map<number, ClassDep[]>();
  for (const d of deps) {
    const row = rowOfLeaf.get(d.from);
    const col = rowOfLeaf.get(d.to);
    if (row === undefined || col === undefined || row === col) continue;
    const key = row * rows.length + col;
    const list = byCell.get(key);
    if (list) list.push(d);
    else byCell.set(key, [d]);
  }
  return byCell;
}

/**
 * What is open when the matrix loads: the top package level. A single root is opened into its sub-packages and its own
 * classes (one row each); several roots are the rows themselves.
 */
export function startExpansion(tree: Tree): Set<string> {
  const [only] = tree.roots;
  return tree.roots.length === 1 && tree.nodes.get(only)!.children.length > 0 ? new Set([only]) : new Set();
}
