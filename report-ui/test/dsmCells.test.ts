import { describe, expect, it } from 'vitest';
import { cellKind, cellsByPair, contrast, internalOf, parseColor, strength, textOn } from '../src/dsmCells';
import type { MatrixCell } from '../src/dsmTree';

describe('cellKind', () => {
  it('is the diagonal on the diagonal, also inside a tangle', () => {
    expect(cellKind(3, 3, false)).toBe('diagonal');
    expect(cellKind(3, 3, true)).toBe('diagonal');
  });

  it('is a tangle on either side of the diagonal', () => {
    expect(cellKind(1, 4, true)).toBe('tangle');
    expect(cellKind(4, 1, true)).toBe('tangle');
  });

  it('is forward above the diagonal and backward below it when no tangle is involved', () => {
    expect(cellKind(1, 4, false)).toBe('forward');
    expect(cellKind(4, 1, false)).toBe('backward');
  });
});

describe('strength', () => {
  it('scales the count to the strongest cell between a floor and 1', () => {
    expect(strength(10, 10)).toBe(1);
    expect(strength(1, 10)).toBeGreaterThan(0.1);
    expect(strength(1, 10)).toBeLessThan(strength(5, 10));
  });

  it('lifts the weak cells: one dependency among hundreds stays clearly visible', () => {
    expect(strength(1, 500)).toBeGreaterThanOrEqual(0.5);
  });

  it('survives an empty matrix', () => {
    expect(strength(0, 0)).toBeGreaterThan(0);
  });
});

describe('internalOf', () => {
  it('reads the internal coupling of packages and classes by their names', () => {
    const map = internalOf(
      [{ package: 'a.b', internalCoupling: 7 }, { package: 'a.c' }],
      [{ class: 'a.b.X', internalCoupling: 3 }]
    );
    expect(map.get('a.b')).toBe(7);
    expect(map.get('a.b.X')).toBe(3);
    expect(map.has('a.c')).toBe(false);
  });
});

describe('cellsByPair', () => {
  it('finds a cell by its row and column', () => {
    const cells: MatrixCell[] = [{ row: 1, col: 2, count: 4, cyclic: false }];
    const index = cellsByPair(cells, 5);
    expect(index.get(1 * 5 + 2)?.count).toBe(4);
    expect(index.get(2 * 5 + 1)).toBeUndefined();
  });
});

describe('parseColor', () => {
  it('reads hex colors in both lengths and rgb()', () => {
    expect(parseColor('#8e44ad')).toEqual([0x8e, 0x44, 0xad]);
    expect(parseColor('#fff')).toEqual([255, 255, 255]);
    expect(parseColor('rgb(10, 20, 30)')).toEqual([10, 20, 30]);
  });

  it('gives nothing for what it cannot read', () => {
    expect(parseColor('')).toBeUndefined();
    expect(parseColor('var(--x)')).toBeUndefined();
  });
});

describe('contrast', () => {
  it('is 21 for black on white, 1 for equal colors, and does not depend on the order', () => {
    expect(contrast([0, 0, 0], [255, 255, 255])).toBeCloseTo(21);
    expect(contrast([9, 9, 9], [9, 9, 9])).toBeCloseTo(1);
    expect(contrast([255, 255, 255], [0, 0, 0])).toBeCloseTo(21);
  });
});

describe('textOn', () => {
  const light = '#ffffff';
  const dark = '#14171c';

  it('takes light text on a dark cell and dark text on a light one', () => {
    expect(textOn([0x8e, 0x44, 0xad], light, dark)).toBe(light);
    expect(textOn([0xea, 0xf0, 0xfd], light, dark)).toBe(dark);
  });

  it('reaches 4.5 : 1 on every solid cell color of the report, in both themes', () => {
    for (const bg of [[0x8e, 0x44, 0xad], [0x1f, 0x7a, 0x45], [0xb3, 0x26, 0x1e], [0x25, 0x57, 0xd6], [0xc9, 0xa0, 0xdc]] as const) {
      const text = parseColor(textOn([...bg], light, dark))!;
      expect(contrast(text, [...bg])).toBeGreaterThanOrEqual(4.5);
    }
  });
});
