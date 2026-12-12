import type { ElementDefinition } from 'cytoscape';
import type { Row } from './data/loader';

/** The old report kept the most coupled classes of a package only; a package of thousands of classes is no picture. */
export const CLASSES_PER_PACKAGE = 50;

export const CYCLE_COLOR = '#9b59b6';

export interface GraphInput {
  nodes: Row[];
  packageDependencies: Row[];
  classDependencies: Row[];
  packages: Row[];
  classes: Row[];
}

const shortName = (name: string) => name.slice(name.lastIndexOf('.') + 1);
const num = (value: unknown) => Number(value) || 0;

/**
 * The elements of the hierarchical graph: a package is a compound node holding its classes. A package edge is the
 * package dependency (labelled with its class count); a class edge is a class dependency with its type, and it is a
 * cycle edge if the dependency of its two packages is part of a package tangle.
 */
export function buildElements(input: GraphInput): ElementDefinition[] {
  const packageRows = new Map(input.packages.map((p) => [String(p.package), p]));
  const classRows = new Map(input.classes.map((c) => [String(c.class), c]));
  const elements: ElementDefinition[] = [];

  const packageNames = input.nodes.filter((n) => n.level === 'package').map((n) => String(n.name));
  for (const name of packageNames) {
    const row = packageRows.get(name);
    const ca = num(row?.ca);
    const ce = num(row?.ce);
    elements.push({
      group: 'nodes',
      data: { id: name, label: name, coupling: ca + ce, title: `${name}\nCa: ${ca}, Ce: ${ce}, I: ${num(row?.instability)}`, isPackage: true },
      classes: 'package'
    });
  }
  const packages = new Set(packageNames);

  // classes per package, the most coupled first, cut to the limit
  const coupling = (name: string) => num(classRows.get(name)?.afferentCoupling) + num(classRows.get(name)?.efferentCoupling);
  const byPackage = new Map<string, string[]>();
  for (const n of input.nodes.filter((x) => x.level === 'class' && !x.external)) {
    const pkg = String(n.package);
    if (packages.has(pkg)) byPackage.set(pkg, [...(byPackage.get(pkg) ?? []), String(n.name)]);
  }
  const classes = new Set<string>();
  for (const [pkg, names] of byPackage) {
    for (const name of [...names].sort((a, b) => coupling(b) - coupling(a) || a.localeCompare(b)).slice(0, CLASSES_PER_PACKAGE)) {
      const row = classRows.get(name);
      classes.add(name);
      elements.push({
        group: 'nodes',
        data: {
          id: name, label: shortName(name), parent: pkg, coupling: coupling(name), isPackage: false,
          title: `${name}\nCa: ${num(row?.afferentCoupling)}, Ce: ${num(row?.efferentCoupling)}, I: ${num(row?.instability)}`
        },
        classes: 'class'
      });
    }
  }

  const cyclicPackagePairs = new Set<string>();
  for (const d of input.packageDependencies) {
    if (!packages.has(String(d.from)) || !packages.has(String(d.to))) continue;
    const cyclic = d.cyclic === true;
    if (cyclic) cyclicPackagePairs.add(`${d.from}|${d.to}`);
    elements.push({
      group: 'edges',
      data: { id: `${d.from}-${d.to}`, source: String(d.from), target: String(d.to), label: String(d.classes), isCycle: cyclic, width: cyclic ? 3 : 2, dependencyType: null },
      classes: 'package-edge'
    });
  }

  const packageOf = (cls: string) => String(classRows.get(cls)?.package ?? '');
  for (const d of input.classDependencies) {
    const from = String(d.from);
    const to = String(d.to);
    if (!classes.has(from) || !classes.has(to)) continue;
    const cycle = packageOf(from) !== packageOf(to) && cyclicPackagePairs.has(`${packageOf(from)}|${packageOf(to)}`);
    elements.push({
      group: 'edges',
      data: { id: `${from}-${to}`, source: from, target: to, isCycle: cycle, width: cycle ? 3 : 1.5, dependencyType: String(d.type) },
      classes: 'class-edge'
    });
  }
  return elements;
}

/**
 * The coupling a node needs to stay when only the top [percentage] percent are shown (at least one node stays);
 * 100 or more keeps everything.
 */
export function couplingThreshold(couplings: number[], percentage: number): number {
  if (couplings.length === 0 || percentage >= 100) return 0;
  const sorted = [...couplings].sort((a, b) => b - a);
  const keep = Math.max(1, Math.ceil(sorted.length * (percentage / 100)));
  return sorted[keep - 1] ?? 0;
}

export type LayoutName = 'dagre' | 'fcose' | 'cose' | 'breadthfirst' | 'circle' | 'grid';

/** The layout options by algorithm and node spacing, as the old sidebar passed them. */
export function layoutOptions(algorithm: LayoutName, spacing: number, animate: boolean, fit: boolean): Record<string, unknown> {
  const base = { name: algorithm, animate, animationDuration: 500, fit, padding: 30 };
  switch (algorithm) {
    case 'dagre':
      return { ...base, rankDir: 'TB', ranker: 'network-simplex', nodeSep: spacing, rankSep: spacing * 1.5, edgeSep: 10 };
    case 'fcose':
      return {
        ...base, quality: 'proof', randomize: false, nodeDimensionsIncludeLabels: true, idealEdgeLength: spacing, nodeRepulsion: spacing * 50,
        nestingFactor: 0.1, gravity: 0.25, numIter: 2500, tile: true, tilingPaddingVertical: 20, tilingPaddingHorizontal: 20,
        gravityRangeCompound: 1.5, gravityCompound: 1.0, gravityRange: 3.8
      };
    case 'cose':
      return { ...base, idealEdgeLength: spacing, nodeRepulsion: spacing * 50, nodeOverlap: 20, gravity: 1, numIter: 1000 };
    case 'breadthfirst':
      return { ...base, directed: true, spacingFactor: spacing / 100 };
    case 'circle':
      return { ...base, spacingFactor: spacing / 100 };
    default:
      return { ...base, spacingFactor: spacing / 100 };
  }
}

/** A big graph gets the cheaper hierarchical layout, as in the old report. */
export const LARGE_GRAPH = 1000;
export const defaultAlgorithm = (nodeCount: number): LayoutName => (nodeCount > LARGE_GRAPH ? 'dagre' : 'fcose');
