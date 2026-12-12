import { describe, expect, it } from 'vitest';
import { COLOURS, groupByPackage, SIZES, sizesFor, tiles } from '../src/treemapModel';

const size = (id: string) => SIZES.find((s) => s.id === id)!;
const colour = (id: string) => COLOURS.find((c) => c.id === id)!;

const classes = [
  { class: 'a.One', package: 'a', instructions: 50, methodCount: 3, afferentCoupling: 2, efferentCoupling: 4, wmc: 7, cbo: 6 },
  { class: 'a.Two', package: 'a', instructions: 200, methodCount: 9, afferentCoupling: 0, efferentCoupling: 1, wmc: 30, cbo: 1 },
  { class: 'b.Empty', package: 'b', instructions: 0, methodCount: 0, afferentCoupling: 0, efferentCoupling: 0, wmc: 0, cbo: 0 }
];
const packages = [
  { package: 'a', totalInstructions: 250, classes: 2, coupling: 7, maxWmc: 30, violations: 3 },
  { package: 'b', totalInstructions: 10, classes: 1, coupling: 0, maxWmc: 1, violations: 0 }
];

describe('treemap tiles', () => {
  it('sizes class tiles by the key of the chosen size and sorts the biggest first', () => {
    const { tiles: t } = tiles('classes', packages, classes, size('instructions'), colour('complexity'));
    expect(t.map((x) => [x.name, x.size, x.colour])).toEqual([['a.Two', 200, 30], ['a.One', 50, 7]]);
  });

  it('counts the tiles without area instead of dropping them silently', () => {
    expect(tiles('classes', packages, classes, size('instructions'), colour('complexity')).skipped).toBe(1);
  });

  it('adds Ca and Ce of a class for the coupling area and takes the coupling column of a package', () => {
    expect(tiles('classes', packages, classes, size('coupling'), colour('complexity')).tiles.map((x) => x.size)).toEqual([6, 1]);
    expect(tiles('packages', packages, classes, size('coupling'), colour('complexity')).tiles.map((x) => x.size)).toEqual([7]);
  });

  it('offers the areas that a level has', () => {
    expect(sizesFor('classes').map((s) => s.id)).toEqual(['instructions', 'members', 'coupling']);
    expect(sizesFor('packages').map((s) => s.id)).toEqual(['instructions', 'members', 'coupling']);
  });

  it('counts methods for classes and classes for packages', () => {
    expect(tiles('classes', packages, classes, size('members'), colour('coupling')).tiles.map((x) => x.size)).toEqual([9, 3]);
    expect(tiles('packages', packages, classes, size('members'), colour('coupling')).tiles.map((x) => x.size)).toEqual([2, 1]);
  });

  it('takes the colour from the key of the level', () => {
    expect(tiles('packages', packages, classes, size('instructions'), colour('complexity')).tiles.map((x) => x.colour)).toEqual([30, 1]);
    expect(tiles('classes', packages, classes, size('instructions'), colour('coupling')).tiles.map((x) => x.colour)).toEqual([1, 6]);
  });
});

describe('groupByPackage', () => {
  it('keeps the order of the first appearance of a package', () => {
    const groups = groupByPackage([{ package: 'b', n: 1 }, { package: 'a', n: 2 }, { package: 'b', n: 3 }]);
    expect(groups.map((g) => [g.name, g.children.map((c) => c.n)])).toEqual([['b', [1, 3]], ['a', [2]]]);
  });
});
