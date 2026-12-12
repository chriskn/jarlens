import { describe, expect, it } from 'vitest';
import { compareCells, widthOf } from '../src/cells';

const sorted = (values: unknown[], descending: boolean) => {
  // the grid reverses the result of a descending sort itself
  const sign = descending ? -1 : 1;
  return [...values].sort((a, b) => sign * compareCells(a, b, descending));
};

describe('sorting a column', () => {
  it('puts empty cells last in both directions', () => {
    const values = [3, null, 1, '', 2, undefined, []];
    expect(sorted(values, false).slice(0, 3)).toEqual([1, 2, 3]);
    expect(sorted(values, true).slice(0, 3)).toEqual([3, 2, 1]);
    expect(sorted(values, false).slice(3).every((v) => v === null || v === undefined || v === '' || Array.isArray(v))).toBe(true);
    expect(sorted(values, true).slice(3).every((v) => v === null || v === undefined || v === '' || Array.isArray(v))).toBe(true);
  });

  it('sorts a severity from the most severe down, or the other way round', () => {
    const values = ['LOW', 'CRITICAL', 'MEDIUM', 'HIGH'];
    expect(sorted(values, false)).toEqual(['CRITICAL', 'HIGH', 'MEDIUM', 'LOW']);
    expect(sorted(values, true)).toEqual(['LOW', 'MEDIUM', 'HIGH', 'CRITICAL']);
  });

  it('sorts numbers inside text by value and ignores case', () => {
    expect(sorted(['a10', 'a9', 'B1'], false)).toEqual(['a9', 'a10', 'B1']);
  });
});

describe('the width of a column', () => {
  it('fits the widest cell, the header at least', () => {
    expect(widthOf('Id', ['a', 'bb'], false)).toBeGreaterThanOrEqual(60);
    // a header wraps at its spaces: two short words are no wider than the longer one
    expect(widthOf('Violations Critical', ['1'], false)).toBe(widthOf('Violations', ['1'], false));
    expect(widthOf('Package', ['x'.repeat(40)], false)).toBeGreaterThan(widthOf('Package', ['x'.repeat(10)], false));
  });

  it('stops at 100 characters', () => {
    expect(widthOf('Name', ['x'.repeat(100)], true)).toBe(widthOf('Name', ['x'.repeat(500)], true));
  });
});
