import { describe, expect, it } from 'vitest';
import { buildDsm, rankHeatmap } from '../src/viz';

describe('buildDsm', () => {
  const dep = (from: string, to: string, cyclic = false) => ({ from, to, cyclic });

  it('puts every dependency outside a tangle on one side of the diagonal', () => {
    const dsm = buildDsm(['c', 'a', 'b'], [dep('a', 'b'), dep('b', 'c'), dep('a', 'c')], () => '');
    expect(dsm.order).toEqual(['a', 'b', 'c']);
    expect(dsm.cells.every((c) => c.col > c.row)).toBe(true);
  });

  it('keeps a tangle together and marks its cells', () => {
    const tangle = new Set(['b', 'c']);
    const dsm = buildDsm(['a', 'b', 'c', 'd'], [dep('a', 'b'), dep('b', 'c', true), dep('c', 'b', true), dep('c', 'd')], (n) => (tangle.has(n) ? 'SCC' : ''));
    expect(dsm.order).toEqual(['a', 'b', 'c', 'd']);
    expect(dsm.cells.filter((c) => c.cyclic)).toHaveLength(2);
    expect(dsm.cells.filter((c) => c.col < c.row).map((c) => c.cyclic)).toEqual([true]);
  });

  it('cuts to the limit and drops dependencies on names that are cut or unknown', () => {
    const dsm = buildDsm(['a', 'b', 'c'], [dep('a', 'b'), dep('b', 'c'), dep('a', 'x')], () => '', 2);
    expect(dsm.order).toEqual(['a', 'b']);
    expect(dsm.cells).toHaveLength(1);
  });

  it('is stable for the same input', () => {
    const deps = [dep('b', 'a'), dep('d', 'c')];
    expect(buildDsm(['d', 'c', 'b', 'a'], deps, () => '').order).toEqual(buildDsm(['a', 'b', 'c', 'd'], deps, () => '').order);
  });
});

describe('rankHeatmap', () => {
  it('colours by rank, so an outlier does not wash out the rest', () => {
    const cells = rankHeatmap([{ m: 1 }, { m: 2 }, { m: 1000 }], ['m']);
    expect(cells.map((c) => c.norm)).toEqual([0, 0.5, 1]);
    expect(cells.map((c) => c.raw)).toEqual([1, 2, 1000]);
  });

  it('gives ties the average rank and treats missing values as 0', () => {
    const cells = rankHeatmap([{ m: 5 }, { m: 5 }, { m: null }], ['m']);
    expect(cells.map((c) => c.norm)).toEqual([0.75, 0.75, 0]);
  });

  it('handles a single row', () => {
    expect(rankHeatmap([{ m: 3 }], ['m'])[0].norm).toBe(0);
  });
});
