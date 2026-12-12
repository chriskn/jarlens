import { describe, expect, it } from 'vitest';
import {
  ancestorsOf, CLASS_LIMIT, childrenOf, classElements, classNote, levelNote, orderClasses, packageElements, packageOfClass, pathOf, startId
} from '../src/graph';

const node = (id: string, parent: string, extra: Record<string, unknown> = {}) => ({
  id, package: id, label: id.slice(id.lastIndexOf('.') + 1), parent, children: 0, ownClasses: 1, classes: 1, violations: 0, tangle: false,
  ca: 1, ce: 2, instability: 0.5, x: 0, y: 0, width: 0, height: 0, ...extra
});

const NODES = [
  node('app', '', { children: 2 }),
  node('app.web', 'app'),
  node('app.core', 'app', { children: 1 }),
  node('app.core.util', 'app.core', { tangle: true, violations: 4, classes: 7 })
];

describe('the tree of packages', () => {
  it('lists the packages below one package, the top of the tree for the empty name', () => {
    expect(childrenOf(NODES, '').map((n) => n.id)).toEqual(['app']);
    expect(childrenOf(NODES, 'app').map((n) => n.id)).toEqual(['app.web', 'app.core']);
    expect(childrenOf(NODES, 'app.web')).toEqual([]);
  });

  it('gives the path from the top down to a package', () => {
    expect(pathOf(NODES, 'app.core.util').map((n) => n.id)).toEqual(['app', 'app.core', 'app.core.util']);
    expect(pathOf(NODES, '')).toEqual([]);
    expect(pathOf(NODES, 'nothing')).toEqual([]);
  });

  it('starts inside a single top package, since one box says nothing', () => {
    expect(startId(NODES)).toBe('app');
    expect(startId([node('a', ''), node('b', '')])).toBe('');
    expect(startId([node('only', '')])).toBe('');
  });

  it('knows the package of a class, a nested one included, and the packages a name lies in', () => {
    expect(packageOfClass('a.b.C$D')).toBe('a.b');
    expect(packageOfClass('Main')).toBe('');
    expect(ancestorsOf('a.b.c')).toEqual(['a', 'a.b', 'a.b.c']);
  });
});

describe('the boxes of a level', () => {
  const children = childrenOf(NODES, 'app');
  const edges = [
    { from: 'app.web', to: 'app.core', classes: 12, cyclic: false },
    { from: 'app.core', to: 'app.web', classes: 3, cyclic: true },
    { from: 'app.web', to: 'elsewhere', classes: 1, cyclic: false }
  ];
  const elements = packageElements(children, edges);

  it('has a box per package, marked when it opens and when a tangle is inside', () => {
    const boxes = elements.filter((e) => e.group === 'nodes');
    expect(boxes.map((b) => b.data.id)).toEqual(['app.web', 'app.core']);
    expect(boxes[1].classes).toContain('opens');
    expect(boxes[1].data.label).toContain('▸');
    expect(boxes[0].data.label).not.toContain('▸');
  });

  it('has an arrow per dependency between two boxes of the level, labelled with its class count', () => {
    const lines = elements.filter((e) => e.group === 'edges');
    expect(lines.map((l) => l.data.label)).toEqual(['12', '3']);
    expect(lines[1].classes).toBe('cycle');
  });

  it('says what it shows and what it does not draw', () => {
    expect(levelNote(children, edges, 0)).toBe('2 packages and 2 dependencies; the number on a dependency is the class dependencies behind it.');
    expect(levelNote(children, edges, 5)).toContain('5 classes of this package itself are not drawn here');
    expect(levelNote(children, edges, 1)).toContain('1 class of this package itself is not drawn here');
  });
});

describe('the classes of a package', () => {
  const cls = (name: string, extra: Record<string, unknown> = {}) => ({ class: name, label: name, kind: 'Class', ca: 0, ce: 0, violations: 0, tangle: false, ...extra });

  it('draws the tangle first, then the violations, then the coupling, then by name', () => {
    const order = orderClasses([
      cls('d', { ca: 9 }), cls('c', { violations: 2 }), cls('a'), cls('b', { tangle: true }), cls('e', { ca: 9 })
    ]).map((c) => c.class);
    expect(order).toEqual(['b', 'c', 'd', 'e', 'a']);
  });

  it('draws only the edges between drawn classes, with their type', () => {
    const elements = classElements([cls('a'), cls('b')], [
      { from: 'a', to: 'b', type: 'INHERITANCE', cyclic: false },
      { from: 'a', to: 'gone', type: 'DEPENDENCY', cyclic: false }
    ]);
    expect(elements.filter((e) => e.group === 'edges')).toHaveLength(1);
    expect(elements.find((e) => e.group === 'edges')!.data.type).toBe('INHERITANCE');
  });

  it('names a cut: how many are drawn, in what order, and where the others are', () => {
    expect(classNote(300, CLASS_LIMIT, 7)).toContain('150 of 300 classes drawn, tangles first');
    expect(classNote(40, 40, 0)).toBe('40 classes. Dependencies to other packages (0) are listed below, not drawn.');
  });
});
