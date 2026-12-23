import { describe, expect, it } from 'vitest';
import { dependenciesToCut, fromPackages, levelTabs, openingLevel, tangleTitle } from '../src/tanglesModel';

const t = (over: Record<string, unknown>) => ({ id: 'X', level: 'class', size: 2, cycles: 1, backEdgeTotal: 1, backEdgeClassDependencies: 1, parentChildOnly: false, ...over });
const classTangle = t({ id: 'CLSSCC_001', level: 'class', size: 4712, cycles: 43852, backEdgeTotal: 2879 });
const packageTangle = t({ id: 'PKGSCC_001', level: 'package', size: 371, cycles: 5440, backEdgeTotal: 1055, backEdgeClassDependencies: 5534 });

describe('the level tabs', () => {
  it('come as packages, then classes, with their counts', () => {
    expect(levelTabs([classTangle, t({ id: 'CLSSCC_002' }), packageTangle])).toEqual([
      { level: 'package', label: 'Packages', count: 1 },
      { level: 'class', label: 'Classes', count: 2 }
    ]);
  });

  it('have no tab for a level without tangles', () => {
    expect(levelTabs([classTangle]).map((x) => x.level)).toEqual(['class']);
    expect(levelTabs([])).toEqual([]);
  });
});

describe('the opening level', () => {
  const tangles = [classTangle, packageTangle];

  it('is the level of the linked tangle', () => {
    expect(openingLevel(tangles, 'CLSSCC_001')).toBe('class');
    expect(openingLevel(tangles, 'PKGSCC_001')).toBe('package');
  });

  it('is the first tab without a link or for an unknown one', () => {
    expect(openingLevel(tangles, undefined)).toBe('package');
    expect(openingLevel(tangles, 'NOPE')).toBe('package');
    expect(openingLevel([classTangle], undefined)).toBe('class');
  });

  it('is undefined without tangles', () => {
    expect(openingLevel([], undefined)).toBeUndefined();
  });
});

describe('the title of a tangle', () => {
  it('names the id, the members, the cycles and the dependencies to cut, for packages with the class dependencies', () => {
    expect(tangleTitle(classTangle)).toBe('CLSSCC_001: 4,712 classes, 43,852 cycles, 2,879 dependencies to cut');
    expect(tangleTitle(packageTangle)).toBe('PKGSCC_001: 371 packages, 5,440 cycles, 1,055 dependencies to cut (5,534 class dependencies)');
  });

  it('uses the singular for one', () => {
    expect(tangleTitle(t({ id: 'A', size: 1, cycles: 1, backEdgeTotal: 1 }))).toBe('A: 1 class, 1 cycle, 1 dependency to cut');
    expect(tangleTitle(t({ id: 'P', level: 'package', size: 1, cycles: 1, backEdgeTotal: 1 }))).toBe('P: 1 package, 1 cycle, 1 dependency to cut (1 class dependency)');
  });

  it('says parent and child only', () => {
    expect(tangleTitle(t({ id: 'A', size: 15, cycles: 3, backEdgeTotal: 11, parentChildOnly: true }))).toBe('A: 15 classes, 3 cycles, 11 dependencies to cut, parent and child only');
    expect(tangleTitle(t({ id: 'P', level: 'package', size: 2, cycles: 1, parentChildOnly: true }))).toBe('P: 2 packages, 1 cycle, 1 dependency to cut (1 class dependency), parent and child only');
  });

  it('shows the class dependencies of a package tangle also when both numbers are equal', () => {
    expect(tangleTitle(t({ id: 'P', level: 'package', size: 2, cycles: 1, backEdgeTotal: 3, backEdgeClassDependencies: 3 }))).toBe('P: 2 packages, 1 cycle, 3 dependencies to cut (3 class dependencies)');
  });
});

describe('the dependencies to cut', () => {
  const packageOf = new Map([['a.A', 'a'], ['a.B', 'a'], ['b.C', 'b'], ['c.D', 'c']]);
  const dependencies = [
    { from: 'a.A', to: 'b.C', type: 'USE', weight: 1 },
    { from: 'a.B', to: 'b.C', type: 'INHERITANCE', weight: 2 },
    { from: 'b.C', to: 'a.A', type: 'USE', weight: 1 },
    { from: 'a.A', to: 'c.D', type: 'USE', weight: 1 }
  ];

  it('are for a class tangle the class dependency of each listed back edge', () => {
    const edges = [{ from: 'b.C', to: 'a.A' }, { from: 'a.A', to: 'b.C' }];
    expect(dependenciesToCut('class', edges, dependencies, packageOf)).toEqual([dependencies[2], dependencies[0]]);
  });

  it('are for a package tangle all class dependencies behind a listed back edge, in the order of the edges', () => {
    const edges = [{ from: 'a', to: 'b' }, { from: 'b', to: 'a' }];
    expect(dependenciesToCut('package', edges, dependencies, packageOf)).toEqual([dependencies[0], dependencies[1], dependencies[2]]);
  });

  it('are none without a class dependency', () => {
    expect(dependenciesToCut('class', [{ from: 'x', to: 'y' }], dependencies, packageOf)).toEqual([]);
    expect(dependenciesToCut('package', [], dependencies, packageOf)).toEqual([]);
  });
});

describe('the packages whose shards the table needs', () => {
  const packageOf = new Map([['a.A', 'a'], ['b.C', 'b']]);

  it('are for a package tangle the from packages of the edges', () => {
    expect(fromPackages('package', [{ from: 'a', to: 'b' }, { from: 'a', to: 'c' }, { from: 'b', to: 'a' }], packageOf)).toEqual(['a', 'b']);
  });

  it('are for a class tangle the packages of the from classes', () => {
    expect(fromPackages('class', [{ from: 'a.A', to: 'b.C' }, { from: 'b.C', to: 'a.A' }, { from: 'a.A', to: 'b.C' }], packageOf)).toEqual(['a', 'b']);
  });
});
