// A package that unfolds in place: its sub-packages and its classes appear inside it, as a compound node. This file
// builds the elements of such a picture from the level, the shards of the unfolded boxes and the node budget. It is pure:
// unfolding and folding is a new set of unfolded packages, and the picture is built again, so folding restores the level
// exactly.
import type { ElementDefinition } from 'cytoscape';
import type { Row } from './data/loader';
import { childrenOf, classLabel, NODE_HEIGHT, nodeWidth, packageNode } from './graph';
import { drawnLines, isUnfoldedBox, under, type Shard, type Unfolded } from './graphLines';

export type { Shard, Unfolded };

/** The width of a class node without one of its own, its height, and the room around the picture inside a box (the label sits in it). */
export const CLASS_WIDTH = 170;
export const CLASS_HEIGHT = 56; // every class the same height, so the rows stay aligned; room for the stereotype, a blank line and the name
export const BOX_PADDING = 36;
const GAP = 40;

// the button of a package that unfolds or folds: a small square at its top right corner, in the accent of tokens.css
const icon = (path: string) => `data:image/svg+xml;utf8,${encodeURIComponent(
  `<svg xmlns='http://www.w3.org/2000/svg' width='16' height='16'><rect x='.5' y='.5' width='15' height='15' rx='3' fill='white' stroke='#1a66cc'/><path d='${path}' stroke='#1a66cc' stroke-width='2'/></svg>`
)}`;
const PLUS = icon('M4 8h8M8 4v8');
const MINUS = icon('M4 8h8');
const EPSILON = 1;

const num = (value: unknown) => Number(value) || 0;
/** The width of a class node: the one the analysis wrote for its name, or the default of a report without. */
const classWidth = (c: Row): number => num(c.width) || CLASS_WIDTH;
const text = (value: unknown) => String(value ?? '');

interface Rect {
  id: string;
  x: number;
  y: number;
  w: number;
  h: number;
  /** The width of the box folded; what it grew is measured against it (the box itself when missing). */
  base?: number;
}

interface Content {
  w: number;
  h: number;
  /** The direct children of the box, centred on the box: its child boxes and its classes. */
  boxes: Rect[];
  classes: Rect[];
}

/** Packages that have something to unfold: packages below them or classes of their own. */
export const unfoldable = (n: Row): boolean => num(n.children) > 0 || num(n.ownClasses) > 0;

/** How many nodes unfolding [n] adds to the picture: its child boxes and its classes. */
export const unfoldCost = (n: Row): number => num(n.children) + num(n.ownClasses);

function bounds(rects: Rect[]) {
  if (rects.length === 0) return { x: 0, y: 0, w: 0, h: 0 };
  const left = Math.min(...rects.map((r) => r.x - r.w / 2));
  const right = Math.max(...rects.map((r) => r.x + r.w / 2));
  const top = Math.min(...rects.map((r) => r.y - r.h / 2));
  const bottom = Math.max(...rects.map((r) => r.y + r.h / 2));
  return { x: (left + right) / 2, y: (top + bottom) / 2, w: right - left, h: bottom - top };
}

/**
 * Pushes the neighbours of every unfolded box aside by what the box grew: to the right (below) of it by half the growth,
 * to the left (above) by minus half, so no box overlaps and the order of the level stays. [rects] hold the new sizes
 * and the old places; the result has the new places.
 */
export function pushAside(rects: Rect[], grown: Set<string>): Rect[] {
  const placed = rects.map((r) => ({ ...r }));
  const order = placed.filter((r) => grown.has(r.id)).sort((a, b) => a.y - b.y || a.x - b.x || a.id.localeCompare(b.id));
  for (const box of order) {
    const dw = box.w - (box.base ?? box.w);
    const dh = box.h - NODE_HEIGHT;
    for (const other of placed) {
      if (other === box) continue;
      if (other.x > box.x + EPSILON) other.x += Math.max(dw, 0) / 2;
      else if (other.x < box.x - EPSILON) other.x -= Math.max(dw, 0) / 2;
      if (other.y > box.y + EPSILON) other.y += Math.max(dh, 0) / 2;
      else if (other.y < box.y - EPSILON) other.y -= Math.max(dh, 0) / 2;
    }
  }
  return placed;
}

interface Context {
  nodes: Row[];
  unfolded: Unfolded;
}

/** The size of a box: the picture of a folded one, the room its content needs when it is unfolded. */
function sizeOf(n: Row, context: Context): { w: number; h: number; base: number } {
  const id = text(n.id);
  const base = nodeWidth(n);
  if (!context.unfolded.has(id)) return { w: base, h: NODE_HEIGHT, base };
  const content = contentOf(id, context);
  return { w: Math.max(base, content.w + 2 * BOX_PADDING), h: Math.max(NODE_HEIGHT, content.h + 2 * BOX_PADDING), base };
}

/** The child boxes of [parent] at their places from the analysis, with the neighbours of unfolded ones pushed aside. */
function levelBoxes(parent: string, context: Context): Rect[] {
  const rects = childrenOf(context.nodes, parent).map<Rect>((n) => ({
    id: text(n.id), x: num(n.x), y: num(n.y), ...sizeOf(n, context)
  }));
  return pushAside(rects, new Set(rects.filter((r) => context.unfolded.has(r.id)).map((r) => r.id)));
}

/** What an unfolded box holds: the picture of its child boxes above the picture of its classes, centred as a whole. */
function contentOf(id: string, context: Context): Content {
  const shard = context.unfolded.get(id);
  const boxes = levelBoxes(id, context);
  const classes = (shard?.classes ?? []).map<Rect>((c) => ({ id: text(c.class), x: num(c.x), y: num(c.y), w: classWidth(c), h: CLASS_HEIGHT }));
  const top = bounds(boxes);
  const bottom = bounds(classes);
  const both = boxes.length > 0 && classes.length > 0;
  const h = top.h + (both ? GAP : 0) + bottom.h;
  const w = Math.max(top.w, bottom.w);
  const topShift = -h / 2 + top.h / 2;
  const bottomShift = h / 2 - bottom.h / 2;
  return {
    w,
    h,
    boxes: boxes.map((r) => ({ ...r, x: r.x - top.x, y: r.y - top.y + topShift })),
    classes: classes.map((r) => ({ ...r, x: r.x - bottom.x, y: r.y - bottom.y + bottomShift }))
  };
}

/** Everything inside an unfolded box: its boxes (unfolded ones recursively), its classes and their dependencies. */
function emitInside(id: string, cx: number, cy: number, context: Context, out: ElementDefinition[], parent = id) {
  const content = contentOf(id, context);
  const byId = new Map(context.nodes.map((n) => [text(n.id), n]));
  content.boxes.forEach((r) => emitBox(byId.get(r.id)!, cx + r.x, cy + r.y, parent, context, out));
  const shard = context.unfolded.get(id);
  const placed = new Set(content.classes.map((r) => r.id));
  (shard?.classes ?? []).forEach((c) => {
    const r = content.classes.find((k) => k.id === text(c.class))!;
    out.push({
      group: 'nodes',
      data: {
        id: text(c.class), ...(parent ? { parent } : {}), label: classLabel(text(c.label), text(c.kind)), name: text(c.label), kind: text(c.kind), score: num(c.ca) + num(c.ce), width: classWidth(c),
        ...(c.isolated === undefined ? {} : { isolated: c.isolated === true }),
        title: `${text(c.class)}\n${text(c.kind)}, ${num(c.violations)} violations, Ca ${num(c.ca)}, Ce ${num(c.ce)}, instability ${num(c.instability)}`
      },
      position: { x: cx + r.x, y: cy + r.y },
      classes: ['class', c.tangle === true ? 'tangle' : '', num(c.violations) > 0 ? 'violations' : ''].filter(Boolean).join(' ')
    });
  });
  (shard?.edges ?? []).filter((e) => placed.has(text(e.from)) && placed.has(text(e.to))).forEach((e) => {
    out.push({
      group: 'edges',
      data: { id: `${text(e.from)}>${text(e.to)}>${text(e.type)}`, source: text(e.from), target: text(e.to), type: text(e.type) },
      classes: ['class-edge', parent ? 'internal' : '', e.cyclic === true ? 'cycle' : ''].filter(Boolean).join(' ')
    });
  });
}

function emitBox(n: Row, cx: number, cy: number, parent: string, context: Context, out: ElementDefinition[]) {
  const id = text(n.id);
  const element = packageNode(n);
  // a package that is unfolded but holds nothing stays a plain box
  const unfold = isUnfoldedBox(n, context.unfolded);
  element.data.unfoldable = unfoldable(n);
  element.data.isUnfolded = unfold;
  if (unfoldable(n)) element.data.icon = unfold ? MINUS : PLUS;
  if (parent) element.data.parent = parent;
  if (unfold) {
    delete element.position;
    element.data.label = text(n.label);
    element.classes = `${element.classes ?? ''} unfolded`.trim();
    out.push(element);
    emitInside(id, cx, cy, context, out);
  } else {
    element.position = { x: cx, y: cy };
    out.push(element);
  }
}

/**
 * The picture of [level] with the packages in [unfolded] unfolded. With nothing unfolded it is the picture of the
 * analysis: the same places and the aggregated lines. The lines follow the rule of `graphLines.ts`.
 */
export function levelWithUnfolded(nodes: Row[], pairs: Row[], level: string, unfolded: Unfolded): ElementDefinition[] {
  const context: Context = { nodes, unfolded };
  const out: ElementDefinition[] = [];
  const byId = new Map(nodes.map((n) => [text(n.id), n]));
  if (unfolded.has(level)) {
    // the level is a package like any other: its sub-packages (above) and its own classes (below) are siblings in one
    // picture, with no box around them
    emitInside(level, 0, 0, context, out, '');
  } else {
    levelBoxes(level, context).forEach((r) => emitBox(byId.get(r.id)!, r.x, r.y, '', context, out));
  }
  out.push(...drawnLines(nodes, pairs, level, unfolded));
  return out;
}

/** Whether unfolding a package that adds [cost] nodes to a picture of [shown] nodes stays within [budget]. */
export const canUnfold = (shown: number, cost: number, budget: number): boolean => shown + cost <= budget;

/**
 * Which of the [candidates] (in the order given) fit when unfolded one after the other; the others are counted, not
 * unfolded ("N of M unfolded").
 */
export function planUnfoldAll(candidates: { id: string; cost: number }[], shown: number, budget: number): { unfold: string[]; skipped: number } {
  let used = shown;
  const unfold: string[] = [];
  candidates.forEach((c) => {
    if (canUnfold(used, c.cost, budget)) {
      unfold.push(c.id);
      used += c.cost;
    }
  });
  return { unfold, skipped: candidates.length - unfold.length };
}
