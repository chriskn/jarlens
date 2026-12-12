import type { ElementDefinition } from 'cytoscape';
import { describe, expect, it } from 'vitest';
import { classLabel, NODE_HEIGHT, NODE_WIDTH, packageElements, stereotypeOf } from '../src/graph';
import { BOX_PADDING, CLASS_HEIGHT, CLASS_WIDTH, canUnfold, levelWithUnfolded, unfoldCost, planUnfoldAll, pushAside, type Shard } from '../src/graphUnfold';

const node = (id: string, x: number, y: number, extra: Record<string, unknown> = {}) => ({
  id, package: id, label: id.slice(id.lastIndexOf('.') + 1), parent: id.includes('.') ? id.slice(0, id.lastIndexOf('.')) : '', children: 0,
  ownClasses: 0, classes: 0, violations: 0, tangle: false, ca: 1, ce: 1, instability: 0.5, x, y, width: 0, height: 0, ...extra
});
const cls = (name: string, x: number, y: number) => ({ class: name, label: name, kind: 'class', ca: 1, ce: 1, violations: 0, tangle: false, x, y });
const row = (cls: string, pkg: string, direction: string, classes: number) => ({ class: cls, package: pkg, direction, classes, cyclic: false });

const NODES = [
  node('app', 0, 0, { children: 4 }),
  node('app.a', -200, 0, { children: 1, ownClasses: 2, classes: 5 }),
  node('app.a.sub', 0, 0, { ownClasses: 1, classes: 1, parent: 'app.a' }),
  node('app.b', 0, 0, { ownClasses: 1, classes: 1 }),
  node('app.c', 200, 0, { ownClasses: 0 }),
  node('app.d', 0, 118, { ownClasses: 1, classes: 1 })
];
const EDGES = [
  { from: 'app.a', to: 'app.b', classes: 5, cyclic: false },
  { from: 'app.b', to: 'app.c', classes: 2, cyclic: false },
  { from: 'app.c', to: 'app.a', classes: 1, cyclic: true },
  { from: 'app.a', to: 'app.d', classes: 3, cyclic: false }
];
// the package pairs of a picture without class dependencies of its own are its aggregated lines
const PAIRS = EDGES;
const SHARD_A: Shard = {
  classes: [cls('app.a.X', -100, 0), cls('app.a.Y', 100, 0)],
  edges: [{ from: 'app.a.X', to: 'app.a.Y', type: 'DEPENDENCY', cyclic: false }],
  external: [
    row('app.a.X', 'app.b', 'out', 3), row('app.a.Y', 'app.b', 'out', 1), row('app.a.X', 'app.d', 'out', 3),
    row('app.a.Y', 'app.c', 'in', 1), row('app.a.X', 'app.a.sub', 'out', 2)
  ]
};
const SHARD_SUB: Shard = { classes: [cls('app.a.sub.Q', 0, 0)], edges: [], external: [] };
const SHARD_B: Shard = { classes: [cls('app.b.Z', 0, 0)], edges: [], external: [row('app.b.Z', 'app.a', 'in', 3)] };

describe('a level is a composite: its packages and its own classes side by side', () => {
  const shard: Shard = {
    classes: [cls('app.Main', 0, 0)],
    edges: [],
    external: [row('app.Main', 'app.a', 'out', 4), row('app.Main', 'app.b', 'in', 2)]
  };
  const level = levelWithUnfolded(NODES, PAIRS, 'app', new Map([['app', shard]]));

  it('draws the packages and the classes at the top, none inside a box', () => {
    expect(level.filter((e) => e.group === 'nodes').map((e) => e.data.id).sort()).toEqual(['app.Main', 'app.a', 'app.b', 'app.c', 'app.d']);
    expect(level.every((e) => e.data.parent === undefined)).toBe(true);
  });

  it('draws the dependencies between a class and the packages in both directions, none as inside a box', () => {
    const lines = level.filter((e) => e.group === 'edges');
    expect(lines.map((e) => `${e.data.source}>${e.data.target}:${e.data.label}`)).toEqual(expect.arrayContaining(['app.Main>app.a:4', 'app.b>app.Main:2']));
    expect(lines.some((e) => (e.classes ?? '').includes('internal'))).toBe(false);
  });
});

const LEVEL_NODES = NODES.filter((n) => n.parent === 'app');
const unfold = (...entries: [string, Shard][]) => new Map(entries);
const build = (unfolded: Map<string, Shard>) => levelWithUnfolded(NODES, PAIRS, 'app', unfolded);
const nodesOf = (elements: ElementDefinition[]) => elements.filter((e) => e.group === 'nodes');
const edgesOf = (elements: ElementDefinition[]) => elements.filter((e) => e.group === 'edges');
const byId = (elements: ElementDefinition[], id: string) => elements.find((e) => e.data.id === id)!;
const ends = (e: ElementDefinition) => `${e.data.source}>${e.data.target}`;

/** The rectangle of a box at the top of the picture: a folded one by its size, an unfolded one by what it holds. */
function rect(elements: ElementDefinition[], id: string) {
  const element = byId(elements, id);
  if (element.position) return { x: element.position.x, y: element.position.y, w: NODE_WIDTH, h: NODE_HEIGHT };
  const kids = nodesOf(elements).filter((n) => n.data.parent === id);
  const left = Math.min(...kids.map((k) => k.position!.x - (k.classes?.includes('class') ? Number(k.data.width) : NODE_WIDTH) / 2));
  const right = Math.max(...kids.map((k) => k.position!.x + (k.classes?.includes('class') ? Number(k.data.width) : NODE_WIDTH) / 2));
  const top = Math.min(...kids.map((k) => k.position!.y - (k.classes?.includes('class') ? CLASS_HEIGHT : NODE_HEIGHT) / 2));
  const bottom = Math.max(...kids.map((k) => k.position!.y + (k.classes?.includes('class') ? CLASS_HEIGHT : NODE_HEIGHT) / 2));
  return { x: (left + right) / 2, y: (top + bottom) / 2, w: right - left + 2 * BOX_PADDING, h: bottom - top + 2 * BOX_PADDING };
}

const overlap = (a: ReturnType<typeof rect>, b: ReturnType<typeof rect>) =>
  Math.abs(a.x - b.x) < (a.w + b.w) / 2 - 0.5 && Math.abs(a.y - b.y) < (a.h + b.h) / 2 - 0.5;

describe('a level with nothing unfolded', () => {
  it('is the picture of the analysis: the same boxes, places and lines', () => {
    const folded = build(new Map());
    const plain = packageElements(LEVEL_NODES, EDGES);
    expect(nodesOf(folded).map((n) => [n.data.id, n.position])).toEqual(nodesOf(plain).map((n) => [n.data.id, n.position]));
    expect(edgesOf(folded).map((e) => [e.data.id, e.data.label])).toEqual(edgesOf(plain).map((e) => [e.data.id, e.data.label]));
  });

  it('marks the packages that can unfold', () => {
    const folded = build(new Map());
    expect(nodesOf(folded).map((n) => [n.data.id, n.data.unfoldable])).toEqual([
      ['app.a', true], ['app.b', true], ['app.c', false], ['app.d', true]
    ]);
  });
});

describe('unfolding a package in place', () => {
  const unfolded = build(unfold(['app.a', SHARD_A]));

  it('holds its classes and its child boxes as children of the box', () => {
    const inside = nodesOf(unfolded).filter((n) => n.data.parent === 'app.a').map((n) => n.data.id).sort();
    expect(inside).toEqual(['app.a.X', 'app.a.Y', 'app.a.sub']);
    expect(byId(unfolded, 'app.a').position).toBeUndefined();
    expect(byId(unfolded, 'app.a').classes).toContain('unfolded');
    expect(byId(unfolded, 'app.a').data.isUnfolded).toBe(true);
  });

  it('puts the child boxes above the classes, the classes as the picture of the analysis placed them', () => {
    const sub = byId(unfolded, 'app.a.sub').position!;
    const x = byId(unfolded, 'app.a.X').position!;
    const y = byId(unfolded, 'app.a.Y').position!;
    expect(sub.y).toBeLessThan(x.y);
    expect(x.y).toBe(y.y);
    expect(y.x - x.x).toBe(200);
  });

  it('pushes the neighbours aside so that no two boxes overlap, and keeps their order', () => {
    const ids = ['app.a', 'app.b', 'app.c', 'app.d'];
    ids.forEach((a) => ids.filter((b) => b > a).forEach((b) => expect(overlap(rect(unfolded, a), rect(unfolded, b))).toBe(false)));
    expect(byId(unfolded, 'app.b').position!.x).toBeGreaterThan(0);
    expect(byId(unfolded, 'app.d').position!.y).toBeGreaterThan(118);
    expect(byId(unfolded, 'app.c').position!.x).toBeGreaterThan(byId(unfolded, 'app.b').position!.x);
  });

  it('draws a dependency of a folded package on an unfolded one to the class that is depended on', () => {
    const toA = edgesOf(unfolded).filter((e) => e.data.target.startsWith('app.a') || e.data.source === 'app.c');
    const fromC = toA.filter((e) => e.data.source === 'app.c');
    expect(fromC.map((e) => [e.data.target, e.data.label, e.classes])).toEqual([['app.a.Y', '1', 'cross']]);
  });

  it('draws the dependencies of the classes on the child boxes and the dependencies inside', () => {
    const own = edgesOf(unfolded).find((e) => e.data.id === 'x:app.a.X>app.a.sub')!;
    expect(ends(own)).toBe('app.a.X>app.a.sub');
    expect(own.data.label).toBe('2');
    const internal = edgesOf(unfolded).find((e) => e.data.id === 'app.a.X>app.a.Y>DEPENDENCY')!;
    expect(internal.classes).toContain('internal');
  });

  it('keeps every node once, and the edges have both ends in the picture', () => {
    const ids = nodesOf(unfolded).map((n) => n.data.id);
    expect(new Set(ids).size).toBe(ids.length);
    edgesOf(unfolded).forEach((e) => {
      expect(ids).toContain(e.data.source);
      expect(ids).toContain(e.data.target);
    });
    const edgeIds = edgesOf(unfolded).map((e) => e.data.id);
    expect(new Set(edgeIds).size).toBe(edgeIds.length);
  });

  it('restores the folded picture exactly when the package is folded', () => {
    const folded = build(new Map());
    expect(build(unfold(['app.a', SHARD_A], ['app.b', SHARD_B]))).not.toEqual(folded);
    expect(build(new Map())).toEqual(folded);
    const refolded = build(unfold(['app.a', SHARD_A]));
    expect(refolded).toEqual(unfolded);
  });

  it('unfolds a child package inside the unfolded package, in its own compound', () => {
    const nested = build(unfold(['app.a', SHARD_A], ['app.a.sub', SHARD_SUB]));
    expect(byId(nested, 'app.a.sub.Q').data.parent).toBe('app.a.sub');
    expect(byId(nested, 'app.a.sub').data.parent).toBe('app.a');
    expect(byId(nested, 'app.a.sub').position).toBeUndefined();
    const q = byId(nested, 'app.a.sub.Q').position!;
    const x = byId(nested, 'app.a.X').position!;
    expect(q.y).toBeLessThan(x.y);
  });

  it('a box that holds nothing stays a plain box', () => {
    const plain = build(unfold(['app.c', { classes: [], edges: [], external: [] }]));
    expect(byId(plain, 'app.c').position).toEqual({ x: 200, y: 0 });
  });
});

describe('push aside', () => {
  const rects = [
    { id: 'o', x: 0, y: 0, w: 400, h: 248, base: NODE_WIDTH },
    { id: 'r', x: 200, y: 0, w: NODE_WIDTH, h: NODE_HEIGHT },
    { id: 'l', x: -200, y: 0, w: NODE_WIDTH, h: NODE_HEIGHT },
    { id: 'u', x: 0, y: -118, w: NODE_WIDTH, h: NODE_HEIGHT },
    { id: 'dr', x: 200, y: 118, w: NODE_WIDTH, h: NODE_HEIGHT }
  ];
  const pushed = pushAside(rects, new Set(['o']));
  const at = (id: string) => pushed.find((r) => r.id === id)!;

  it('moves what lies right and left by half the growth, above and below likewise', () => {
    expect(at('r').x).toBe(200 + (400 - NODE_WIDTH) / 2);
    expect(at('l').x).toBe(-200 - (400 - NODE_WIDTH) / 2);
    expect(at('u').y).toBe(-118 - (248 - NODE_HEIGHT) / 2);
    expect(at('dr')).toMatchObject({ x: 200 + (400 - NODE_WIDTH) / 2, y: 118 + (248 - NODE_HEIGHT) / 2 });
    expect(at('o')).toMatchObject({ x: 0, y: 0 });
  });

  it('does not move what stays in the column or the row of the box in the other direction', () => {
    expect(at('r').y).toBe(0);
    expect(at('u').x).toBe(0);
  });
});

describe('the node budget', () => {
  it('counts what an unfolding adds: child boxes and classes', () => {
    expect(unfoldCost(NODES[1])).toBe(3);
    expect(unfoldCost(NODES[4])).toBe(0);
  });

  it('allows an unfolding up to the budget', () => {
    expect(canUnfold(10, 5, 15)).toBe(true);
    expect(canUnfold(10, 6, 15)).toBe(false);
  });

  it('unfolds what fits, one after the other, and counts the rest', () => {
    const plan = planUnfoldAll([{ id: 'a', cost: 6 }, { id: 'b', cost: 6 }, { id: 'c', cost: 2 }], 4, 14);
    expect(plan).toEqual({ unfold: ['a', 'c'], skipped: 1 });
    expect(planUnfoldAll([], 4, 14)).toEqual({ unfold: [], skipped: 0 });
  });
});

const dep = (from: string, to: string, type = 'DEPENDENCY') => ({ from, to, type, cyclic: false });

describe('a dependency between two classes that are both shown connects the classes', () => {
  const a: Shard = { ...SHARD_A, dependencies: [dep('app.a.X', 'app.b.Z'), dep('app.a.X', 'app.b.NotShown')] };
  const b: Shard = { ...SHARD_B, external: [row('app.b.Z', 'app.a', 'in', 3)] };
  const both = build(unfold(['app.a', a], ['app.b', b]));

  it('draws a line from the class to the class, in the style of its type', () => {
    const line = byId(both, 'app.a.X>app.b.Z>DEPENDENCY');
    expect([line.data.source, line.data.target, line.data.type]).toEqual(['app.a.X', 'app.b.Z', 'DEPENDENCY']);
    expect(line.classes).toContain('class-edge');
  });

  it('leaves a dependency on a class that is not shown on the package', () => {
    expect(edgesOf(both).some((e) => e.data.target === 'app.b.NotShown')).toBe(false);
    expect(byId(both, 'x:app.a.X>app.b').data.label).toBe('2');
  });

});

describe('a class of the level and a class in an unfolded package', () => {
  const level: Shard = {
    classes: [cls('app.Main', 0, 0)], edges: [],
    external: [row('app.Main', 'app.a', 'out', 4)],
    dependencies: [dep('app.Main', 'app.a.X', 'INHERITANCE')]
  };
  const picture = levelWithUnfolded(NODES, PAIRS, 'app', new Map([['app', level], ['app.a', SHARD_A]]));

  it('are connected to each other, and the line to the package keeps the rest', () => {
    const line = picture.find((e) => e.data.id === 'app.Main>app.a.X>INHERITANCE')!;
    expect([line.data.source, line.data.target]).toEqual(['app.Main', 'app.a.X']);
    expect(picture.find((e) => e.data.id === 'x:app.Main>app.a')!.data.label).toBe('3');
  });
});

describe('the width of a class node', () => {
  const wide = (name: string, width?: number, x = 0) => ({ ...cls(name, x, 0), ...(width === undefined ? {} : { width }) });
  const shard: Shard = { classes: [wide('app.Main', 300), wide('app.Other')], edges: [], external: [] };
  const picture = levelWithUnfolded(NODES, PAIRS, 'app', new Map([['app', shard]]));

  it('is the width the analysis wrote for its name', () => {
    expect(byId(picture, 'app.Main').data.width).toBe(300);
  });

  it('is the default width in a report without one', () => {
    expect(byId(picture, 'app.Other').data.width).toBe(CLASS_WIDTH);
  });

  it('is what an unfolded package makes room for', () => {
    const small = build(unfold(['app.c', { classes: [wide('app.c.A', 100)], edges: [], external: [] }]));
    const big = build(unfold(['app.c', { classes: [wide('app.c.A', 500)], edges: [], external: [] }]));
    const room = (elements: ElementDefinition[]) => rect(elements, 'app.c').w;
    expect(room(big) - room(small)).toBe(400);
  });
});

describe('the level before and after its classes are loaded', () => {
  const at = (elements: ElementDefinition[], id: string) => elements.find((e) => e.data.id === id)?.position;
  const before = levelWithUnfolded(NODES, PAIRS, 'app', new Map([['app', { classes: [], edges: [], external: [] }]]));
  const after = levelWithUnfolded(NODES, PAIRS, 'app', new Map([['app', { classes: [cls('app.Main', 0, 0)], edges: [], external: [] }]]));

  // why the page draws a level only once its shard is loaded: the packages move when the classes arrive
  it('puts the packages elsewhere once the classes of the level are there', () => {
    expect(at(before, 'app.a')).not.toEqual(at(after, 'app.a'));
  });
});

describe('the stereotype of a class', () => {
  it('stands in << >> on its own line above the name', () => {
    expect(classLabel('Session', 'Interface')).toBe('<<interface>>\n\nSession');
    expect(classLabel('Mode', 'Enum')).toBe('<<enum>>\n\nMode');
  });
  it('exists for every kind the analysis writes, a plain class included', () => {
    const kinds = ['Annotation', 'Interface', 'Enum', 'Record', 'FileFacade', 'Synthetic', 'Companion', 'Object', 'DataClass', 'Abstract', 'Class'];
    kinds.forEach((kind) => expect(stereotypeOf(kind)).toBeDefined());
    expect(classLabel('Plain', 'Class')).toBe('<<class>>\n\nPlain');
    expect(classLabel('FooKt', 'FileFacade')).toBe('<<file facade>>\n\nFooKt');
    expect(classLabel('Data', 'DataClass')).toBe('<<data class>>\n\nData');
  });
  it('leaves a name alone when the kind is not known', () => {
    expect(classLabel('Odd', 'Unheard')).toBe('Odd');
  });
});
