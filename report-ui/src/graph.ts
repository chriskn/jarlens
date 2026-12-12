import type { ElementDefinition } from 'cytoscape';
import type { Row } from './data/loader';

/** The size of a package box; the JVM layout of graph.js places the boxes with these sizes. */
export const NODE_WIDTH = 160;
export const NODE_HEIGHT = 48;

/** From this many classes on, the classes are laid out by force instead of in layers. */
export const FORCE_LAYOUT_FROM = 40;

/** A package with more classes than this draws the most important ones first; the rest is listed, never dropped. */
export const CLASS_LIMIT = 150;
export const DRAW_MORE = 50;

export const CYCLE_COLOR = '#b3261e';

const num = (value: unknown) => Number(value) || 0;
const text = (value: unknown) => String(value ?? '');
const plural = (n: number, one: string, many = `${one}es`) => `${n} ${n === 1 ? one : many}`;

/** The packages directly below [id] (the empty id is the top of the tree), in the order of graph.js. */
export const childrenOf = (nodes: Row[], id: string): Row[] => nodes.filter((n) => text(n.parent) === id);

/** The packages from the top of the tree down to [id], [id] included; empty for the empty id. */
export function pathOf(nodes: Row[], id: string): Row[] {
  const byId = new Map(nodes.map((n) => [text(n.id), n]));
  const path: Row[] = [];
  for (let node = byId.get(id); node; node = byId.get(text(node.parent))) {
    path.unshift(node);
  }
  return path;
}

/**
 * Where the page starts: a JAR has one top package most of the time, and a picture of one box says nothing, so the
 * page opens inside the first package that has several children (or classes of its own).
 */
export function startId(nodes: Row[]): string {
  let id = '';
  for (;;) {
    const children = childrenOf(nodes, id);
    if (children.length !== 1 || num(children[0].children) === 0) {
      return id;
    }
    id = text(children[0].id);
  }
}

/** The package that holds a class: its name without the last segment (a nested class shares the package). */
export const packageOfClass = (name: string): string => name.slice(0, Math.max(name.lastIndexOf('.'), 0));

/** The packages a name lies in, from the top: `a.b.c` gives `a`, `a.b`, `a.b.c`. */
export function ancestorsOf(name: string): string[] {
  const parts = name.split('.');
  return parts.map((_, i) => parts.slice(0, i + 1).join('.'));
}

/** The box of a package: two lines (name, then classes and violations), the place from the JVM layout. */
function packageNode(n: Row): ElementDefinition {
  const classes = num(n.classes);
  const violations = num(n.violations);
  const opens = num(n.children) > 0;
  return {
    group: 'nodes',
    data: {
      id: text(n.id),
      label: `${text(n.label)}${opens ? ' ▸' : ''}\n${plural(classes, 'class')}${violations > 0 ? ` · ${plural(violations, 'violation', 'violations')}` : ''}`,
      opens,
      title: `${text(n.package)}\n${classes} classes, ${violations} violations, Ca ${num(n.ca)}, Ce ${num(n.ce)}, instability ${num(n.instability)}`
    },
    position: { x: num(n.x), y: num(n.y) },
    classes: ['package', n.tangle === true ? 'tangle' : '', opens ? 'opens' : ''].filter(Boolean).join(' ')
  };
}

/** The elements of one level: its packages as boxes and the dependencies between them, labelled with their class counts. */
export function packageElements(children: Row[], edges: Row[]): ElementDefinition[] {
  const ids = new Set(children.map((n) => text(n.id)));
  const lines = edges
    .filter((e) => ids.has(text(e.from)) && ids.has(text(e.to)))
    .map<ElementDefinition>((e) => ({
      group: 'edges',
      data: {
        id: `${text(e.from)}>${text(e.to)}`, source: text(e.from), target: text(e.to), label: String(num(e.classes)),
        width: Math.min(8, 1.5 + Math.log10(Math.max(num(e.classes), 1)) * 2)
      },
      classes: e.cyclic === true ? 'cycle' : ''
    }));
  return [...children.map(packageNode), ...lines];
}

/** The classes in the order they are drawn: tangle first, then violations, then coupling, then name. */
export function orderClasses(classes: Row[]): Row[] {
  const coupling = (c: Row) => num(c.ca) + num(c.ce);
  return [...classes].sort((a, b) =>
    Number(b.tangle === true) - Number(a.tangle === true)
    || num(b.violations) - num(a.violations)
    || coupling(b) - coupling(a)
    || text(a.class).localeCompare(text(b.class)));
}

/** The elements of the classes of one package: the classes drawn and the dependencies between those. */
export function classElements(drawn: Row[], edges: Row[]): ElementDefinition[] {
  const ids = new Set(drawn.map((c) => text(c.class)));
  const boxes = drawn.map<ElementDefinition>((c) => ({
    group: 'nodes',
    data: {
      id: text(c.class), label: text(c.label), kind: text(c.kind),
      title: `${text(c.class)}\n${text(c.kind)}, ${num(c.violations)} violations, Ca ${num(c.ca)}, Ce ${num(c.ce)}, instability ${num(c.instability)}`
    },
    classes: ['class', c.tangle === true ? 'tangle' : '', num(c.violations) > 0 ? 'violations' : ''].filter(Boolean).join(' ')
  }));
  const lines = edges
    .filter((e) => ids.has(text(e.from)) && ids.has(text(e.to)))
    .map<ElementDefinition>((e) => ({
      group: 'edges',
      data: { id: `${text(e.from)}>${text(e.to)}>${text(e.type)}`, source: text(e.from), target: text(e.to), type: text(e.type) },
      classes: ['class-edge', e.cyclic === true ? 'cycle' : ''].filter(Boolean).join(' ')
    }));
  return [...boxes, ...lines];
}

/** What a level shows and what it does not draw: said in a line above the picture. */
export function levelNote(children: Row[], edges: Row[], ownClasses: number): string {
  const ids = new Set(children.map((n) => text(n.id)));
  const lines = edges.filter((e) => ids.has(text(e.from)) && ids.has(text(e.to))).length;
  const base = `${plural(children.length, 'package', 'packages')} and ${plural(lines, 'dependency', 'dependencies')}; the number on a dependency is the class dependencies behind it.`;
  return ownClasses > 0 ? `${base} ${plural(ownClasses, 'class')} of this package itself ${ownClasses === 1 ? 'is' : 'are'} not drawn here.` : base;
}

/** What the class view of a package shows and what it does not draw. */
export function classNote(total: number, drawn: number, external: number): string {
  const part = drawn < total ? `${drawn} of ${total} classes drawn, tangles first, then violations, then coupling; the others are listed below.` : plural(total, 'class') + '.';
  return `${part} Dependencies to other packages (${external}) are listed below, not drawn.`;
}

/** The layout of a package's classes: layered, as there is no position from the JVM for them. */
export function classLayout(count = 0): Record<string, unknown> {
  // many classes in layers are one very wide row around a hub; a force layout spreads them
  if (count > FORCE_LAYOUT_FROM) {
    return { name: 'cose', fit: true, padding: 30, animate: false, randomize: false, nodeRepulsion: () => 400000, idealEdgeLength: () => 170, nodeOverlap: 40, numIter: 1000, gravity: 0.2, componentSpacing: 100, nestingFactor: 1 };
  }
  return { name: 'dagre', rankDir: 'TB', ranker: 'network-simplex', nodeSep: 30, rankSep: 70, edgeSep: 10, fit: true, padding: 30, animate: false };
}

/** The layout of a level: the boxes stand where the JVM put them. */
export const presetLayout = (): Record<string, unknown> => ({ name: 'preset', fit: true, padding: 40, animate: false });
