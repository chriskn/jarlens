import type { ElementDefinition } from 'cytoscape';
import type { Row } from './data/loader';
import { graphBudget } from './graphBudget';
import type { Item, Link } from './graphFilters';

/** The smallest size of a package box (its width grows with its label, see `nodeWidth`); the JVM layout of graph.js places the boxes with these sizes. */
export const NODE_WIDTH = 160;
export const NODE_HEIGHT = 84;

const num = (value: unknown) => Number(value) || 0;

/** The width of the box of a package: the one the analysis wrote for its label, or the minimum for a report without. */
export const nodeWidth = (n: Row): number => num(n.nodeWidth) || NODE_WIDTH;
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

/** The box of a package: three lines (name, classes, sub-packages), the place from the JVM layout. */
/** The stereotype above a class name, UML style, by the kind the analysis wrote; every kind has one. The widths come from `LabelWidth.stereotype`. */
const STEREOTYPES: Record<string, string> = {
  Interface: 'interface', Abstract: 'abstract class', Enum: 'enum', Annotation: 'annotation', Record: 'record', Object: 'object', DataClass: 'data class', Companion: 'companion object',
  Class: 'class', FileFacade: 'file facade', Synthetic: 'synthetic class'
};
export const stereotypeOf = (kind: string): string | undefined => STEREOTYPES[kind];

/** The text of a class node: the stereotype in `<< >>` on its own line above the name. */
export const classLabel = (name: string, kind: string): string => {
  const stereotype = stereotypeOf(kind);
  return stereotype ? `<<${stereotype}>>\n\n${name}` : name;
};

export function packageNode(n: Row): ElementDefinition {
  const classes = num(n.classes);
  const violations = num(n.violations);
  return {
    group: 'nodes',
    data: {
      id: text(n.id),
      label: `${text(n.label)}\n\n${plural(classes, 'class')}\n${plural(num(n.children), 'subpackage', 'subpackages')}`,
      width: nodeWidth(n),
      name: text(n.label),
      score: num(n.ca) + num(n.ce),
      title: `${text(n.package)}\n${classes} classes, ${violations} violations, Ca ${num(n.ca)}, Ce ${num(n.ce)}, instability ${num(n.instability)}`
    },
    position: { x: num(n.x), y: num(n.y) },
    classes: ['package', n.tangle === true ? 'tangle' : ''].filter(Boolean).join(' ')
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

/**
 * How many classes of a level are drawn first: what is left of the node budget after its packages, or up to a class
 * that is asked for (a link from another page); the rest is listed, never dropped.
 */
export function initialDrawCount(total: number, boxes: number, wanted = -1): number {
  return Math.min(total, Math.max(graphBudget() - boxes, wanted + 1, 0));
}

/** The nodes of a picture as items for the filters: score Ca + Ce, the box a node sits in, `isolated` where the shard says so. */
export const itemsOf = (elements: ElementDefinition[]): Item[] =>
  elements.filter((e) => e.group === 'nodes').map((e) => ({
    id: text(e.data.id), score: num(e.data.score), label: text(e.data.name), parent: e.data.parent ? text(e.data.parent) : undefined,
    isolated: e.data.isolated === undefined ? undefined : e.data.isolated === true,
    kind: String(e.classes ?? '').split(' ').includes('class') ? 'class' : 'package'
  }));

/** The dependencies of a picture as links between the ids of the filters. */
export const linksOfElements = (elements: ElementDefinition[]): Link[] =>
  elements.filter((e) => e.group === 'edges').map((e) => ({ source: text(e.data.source), target: text(e.data.target) }));

/** What a level does not draw, said in a line above the picture; empty when everything is drawn. */
export function levelNote(classes: number, drawn: number): string {
  return drawn < classes
    ? `${drawn} of ${classes} classes are drawn, tangles first, then violations, then coupling. The others are listed below.`
    : '';
}

/** The layout of a level: the boxes stand where the JVM put them. */
export const presetLayout = (): Record<string, unknown> => ({ name: 'preset', fit: true, padding: 40, animate: false });

/** The layouts the panel offers; `bounded` ones cost more than linear time and run only within the node budget. */
export const LAYOUTS = [
  { name: 'preset', label: 'Preset (from the analysis)', bounded: false },
  { name: 'dagre', label: 'Dagre (layers)', bounded: true },
  { name: 'fcose', label: 'fCoSE (force)', bounded: true },
  { name: 'cose', label: 'CoSE (force)', bounded: true },
  { name: 'breadthfirst', label: 'Breadthfirst', bounded: false },
  { name: 'circle', label: 'Circle', bounded: false },
  { name: 'grid', label: 'Grid', bounded: false }
] as const;

export type LayoutName = (typeof LAYOUTS)[number]['name'];

/** A browser layout runs within the node budget, unless it is linear; the picture's own places always can. */
export function layoutAllowed(name: string, visibleNodes: number): boolean {
  const layout = LAYOUTS.find((l) => l.name === name);
  return layout !== undefined && (!layout.bounded || visibleNodes <= graphBudget());
}

/** Why a layout is not offered, or empty. */
export const layoutReason = (name: string, visibleNodes: number): string =>
  layoutAllowed(name, visibleNodes) ? '' : `up to ${graphBudget()} nodes (${visibleNodes} shown)`;

/** The options of a browser layout; [spacing] widens (above 1) or tightens (below 1) the distances. */
export function layoutOptions(name: string, spacing = 1): Record<string, unknown> {
  const common = { fit: true, padding: 30, animate: false };
  switch (name) {
    case 'dagre':
      return { ...common, name, rankDir: 'TB', ranker: 'network-simplex', nodeSep: 30 * spacing, rankSep: 70 * spacing, edgeSep: 10 };
    case 'fcose':
      return {
        ...common, name, quality: 'default', randomize: true, nodeDimensionsIncludeLabels: true, idealEdgeLength: 150 * spacing,
        nodeRepulsion: 8000 * spacing, gravity: 0.25, numIter: 2500, tile: true, tilingPaddingVertical: 20, tilingPaddingHorizontal: 20
      };
    case 'cose':
      return {
        ...common, name, randomize: false, nodeRepulsion: () => 400000 * spacing, idealEdgeLength: () => 170 * spacing, nodeOverlap: 40,
        numIter: 1000, gravity: 0.2, componentSpacing: 100 * spacing
      };
    case 'breadthfirst':
      return { ...common, name, directed: true, spacingFactor: spacing };
    case 'circle':
    case 'grid':
      return { ...common, name, spacingFactor: spacing };
    default:
      return { ...common, name: 'preset' };
  }
}
