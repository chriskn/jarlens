import { describe, expect, it } from 'vitest';
import { buildElements, CLASSES_PER_PACKAGE, couplingThreshold, defaultAlgorithm, layoutOptions } from '../src/graph';

const pkg = (name: string) => ({ name, level: 'package', kind: '', package: '', external: false });
const cls = (name: string, p: string) => ({ name, level: 'class', kind: 'Class', package: p, external: false });

const INPUT = {
  nodes: [pkg('a'), pkg('b'), cls('a.X', 'a'), cls('a.Y', 'a'), cls('b.Z', 'b'), { name: 'ext.E', level: 'external', kind: '', package: 'ext', external: true }],
  packages: [{ package: 'a', ca: 1, ce: 2, instability: 0.7 }, { package: 'b', ca: 2, ce: 1, instability: 0.3 }],
  classes: [
    { class: 'a.X', package: 'a', afferentCoupling: 5, efferentCoupling: 1, instability: 0.2 },
    { class: 'a.Y', package: 'a', afferentCoupling: 0, efferentCoupling: 1, instability: 1 },
    { class: 'b.Z', package: 'b', afferentCoupling: 1, efferentCoupling: 1, instability: 0.5 }
  ],
  packageDependencies: [{ from: 'a', to: 'b', classes: 2, cyclic: true }, { from: 'b', to: 'a', classes: 1, cyclic: true }, { from: 'a', to: 'ext', classes: 1, cyclic: false }],
  classDependencies: [
    { from: 'a.X', to: 'b.Z', type: 'INHERITANCE' }, { from: 'b.Z', to: 'a.Y', type: 'DEPENDENCY' },
    { from: 'a.X', to: 'a.Y', type: 'COMPOSITION' }, { from: 'a.X', to: 'ext.E', type: 'DEPENDENCY' }
  ]
};

describe('buildElements', () => {
  const elements = buildElements(INPUT);
  const node = (id: string) => elements.find((e) => e.group === 'nodes' && e.data.id === id)!;
  const edges = elements.filter((e) => e.group === 'edges');

  it('makes a package a compound node of its classes, without external classes', () => {
    expect(node('a.X').data.parent).toBe('a');
    expect(node('a').classes).toBe('package');
    expect(elements.some((e) => e.data.id === 'ext.E')).toBe(false);
  });

  it('takes the coupling as Ca + Ce and the label of a class as its short name', () => {
    expect(node('a').data.coupling).toBe(3);
    expect(node('a.X').data.coupling).toBe(6);
    expect(node('a.X').data.label).toBe('X');
  });

  it('labels a package edge with its class count and marks tangle edges, drops edges to unknown nodes', () => {
    const edge = edges.find((e) => e.data.id === 'a-b')!;
    expect(edge.data).toMatchObject({ label: '2', isCycle: true, width: 3 });
    expect(edge.classes).toBe('package-edge');
    expect(edges.some((e) => e.data.target === 'ext' || e.data.target === 'ext.E')).toBe(false);
  });

  it('types a class edge and marks it a cycle only across the packages of a tangle', () => {
    const across = edges.find((e) => e.data.id === 'a.X-b.Z')!;
    const within = edges.find((e) => e.data.id === 'a.X-a.Y')!;
    expect(across.data).toMatchObject({ dependencyType: 'INHERITANCE', isCycle: true });
    expect(within.data.isCycle).toBe(false);
    expect(across.classes).toBe('class-edge');
  });

  it('keeps only the most coupled classes of a package', () => {
    const many = Array.from({ length: CLASSES_PER_PACKAGE + 5 }, (_, i) => cls(`a.C${i}`, 'a'));
    const out = buildElements({ ...INPUT, nodes: [pkg('a'), ...many], classes: many.map((c, i) => ({ class: c.name, package: 'a', afferentCoupling: i, efferentCoupling: 0 })) });
    const kept = out.filter((e) => e.classes === 'class');
    expect(kept).toHaveLength(CLASSES_PER_PACKAGE);
    expect(kept.some((e) => e.data.id === 'a.C54')).toBe(true);
    expect(kept.some((e) => e.data.id === 'a.C0')).toBe(false);
  });
});

describe('couplingThreshold', () => {
  const values = [10, 8, 6, 4, 2];

  it('keeps everything at 100 percent and at least one node otherwise', () => {
    expect(couplingThreshold(values, 100)).toBe(0);
    expect(couplingThreshold(values, 1)).toBe(10);
  });

  it('finds the coupling of the last node that stays', () => {
    expect(couplingThreshold(values, 40)).toBe(8);
    expect(couplingThreshold(values, 60)).toBe(6);
    expect(couplingThreshold([], 10)).toBe(0);
  });
});

describe('layouts', () => {
  it('scales the options of an algorithm with the node spacing', () => {
    expect(layoutOptions('dagre', 100, false, true)).toMatchObject({ name: 'dagre', nodeSep: 100, rankSep: 150, fit: true });
    expect(layoutOptions('fcose', 150, true, false)).toMatchObject({ idealEdgeLength: 150, nodeRepulsion: 7500, animate: true });
    expect(layoutOptions('grid', 200, false, true)).toMatchObject({ spacingFactor: 2 });
  });

  it('uses the hierarchical layout for a big graph', () => {
    expect(defaultAlgorithm(30)).toBe('fcose');
    expect(defaultAlgorithm(1001)).toBe('dagre');
  });
});
