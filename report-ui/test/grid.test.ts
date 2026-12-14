import { describe, expect, it } from 'vitest';
import { compareCells, fillWidth, shareWidth, widthOf } from '../src/cells';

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

describe('filling the width of a table', () => {
  const names = new Set(['package', 'class']);
  const cols = (...fields: string[]) => fields.map((field) => ({ field, width: 100 }));
  const flexed = (defs: ReturnType<typeof cols>) => fillWidth(defs, names).filter((c) => c.flex).map((c) => c.field);

  it('gives the room to the first name column only', () => {
    expect(flexed(cols('rank', 'package', 'class', 'ca'))).toEqual(['package']);
  });

  it('never makes the name column narrower than its content', () => {
    const out = fillWidth([{ field: 'class', width: 240 }], names);
    expect(out[0].minWidth).toBe(240);
  });

  it('skips a hidden name column and leaves a table without a name column alone', () => {
    expect(flexed([{ field: 'package', width: 1, hide: true } as never, ...cols('class')])).toEqual(['class']);
    expect(flexed(cols('rank', 'ca'))).toEqual([]);
  });

  it('does not change the other columns or the input', () => {
    const defs = cols('class', 'ca');
    const out = fillWidth(defs, names);
    expect(out[1]).toBe(defs[1]);
    expect(defs[0]).toEqual({ field: 'class', width: 100 });
  });
});

describe('columns that share the width', () => {
  const defs = [{ field: 'from', width: 300, flex: 1 }, { field: 'to', width: 200 }, { field: 'weight', width: 80 }];
  const out = shareWidth(defs, new Map([['from', 60], ['to', 30]]));

  it('take a part of the room as long as their longest name, at least 120 px', () => {
    expect(out.map((c) => [c.flex, c.minWidth])).toEqual([[60, 120], [30, 120], [undefined, undefined]]);
  });

  it('leave the other columns and the input alone', () => {
    expect(out[2]).toBe(defs[2]);
    expect(defs[0]).toEqual({ field: 'from', width: 300, flex: 1 });
  });

  it('give an empty column the smallest share', () => {
    expect(shareWidth([{ field: 'from' }], new Map([['from', 0]]))[0].flex).toBe(1);
  });
});
