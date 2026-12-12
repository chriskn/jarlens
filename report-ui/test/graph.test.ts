import { describe, expect, it } from 'vitest';
import {
  ancestorsOf, childrenOf, levelNote, orderClasses, packageElements, packageNode, packageOfClass, pathOf, startId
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

  it('has a box per package, marked when a tangle is inside, and not by its sub-packages', () => {
    const boxes = elements.filter((e) => e.group === 'nodes');
    expect(boxes.map((b) => b.data.id)).toEqual(['app.web', 'app.core']);
    expect(boxes[1].classes).toBe('package');
    expect(boxes[1].data.label).not.toContain('▸');
    expect(boxes[0].data.label).not.toContain('▸');
  });

  it('has an arrow per dependency between two boxes of the level, labelled with its class count', () => {
    const lines = elements.filter((e) => e.group === 'edges');
    expect(lines.map((l) => l.data.label)).toEqual(['12', '3']);
    expect(lines[1].classes).toBe('cycle');
  });

  it('says what it does not draw, and nothing when all is drawn', () => {
    expect(levelNote(0, 0)).toBe('');
    expect(levelNote(5, 5)).toBe('');
    expect(levelNote(300, 150)).toContain('150 of 300 classes are drawn, tangles first')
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
});

describe('the label of a package box', () => {
  const pkg = (extra: Record<string, unknown>) => packageNode({ id: 'app.a', package: 'app.a', label: 'a', ca: 0, ce: 0, violations: 0, instability: 0, ...extra });

  it('has the name, then the classes, then the sub-packages', () => {
    expect(pkg({ classes: 12, children: 3 }).data.label).toBe('a\n\n12 classes\n3 subpackages');
  });

  it('counts one of each in the singular, and shows none as 0', () => {
    expect(pkg({ classes: 1, children: 1 }).data.label).toBe('a\n\n1 class\n1 subpackage');
    expect(pkg({ classes: 4, children: 0 }).data.label).toBe('a\n\n4 classes\n0 subpackages');
  });
});
