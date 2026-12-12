import { describe, expect, it } from 'vitest';
import { fromModel, isActive, NO_CHOICE, passes, toggled, toModel } from '../src/enumFilter';

describe('the list filter', () => {
  it('lets every row through when nothing is chosen', () => {
    expect(isActive(NO_CHOICE)).toBe(false);
    expect(passes(NO_CHOICE, 'a')).toBe(true);
    expect(passes(NO_CHOICE, '')).toBe(true);
  });

  it('lets through the rows with one of the chosen values', () => {
    const choice = toggled(toggled(NO_CHOICE, 'HIGH'), 'MEDIUM');
    expect(passes(choice, 'HIGH')).toBe(true);
    expect(passes(choice, 'MEDIUM')).toBe(true);
    expect(passes(choice, 'LOW')).toBe(false);
    expect(passes(choice, null)).toBe(false);
  });

  it('takes a value out again when it is chosen twice', () => {
    expect(toggled(toggled(NO_CHOICE, 'a'), 'a')).toEqual(NO_CHOICE);
  });

  it('lets through the rows without a value together with the chosen values', () => {
    const choice = { values: ['a'], blank: true };
    expect(passes(choice, '')).toBe(true);
    expect(passes(choice, undefined)).toBe(true);
    expect(passes(choice, ['x'])).toBe(false);
    expect(passes(choice, 'a')).toBe(true);
  });

  it('writes one value as the text filter, the blank rows as blank, several as a set', () => {
    expect(toModel(NO_CHOICE)).toBeNull();
    expect(toModel({ values: ['a'], blank: false })).toEqual({ filterType: 'text', type: 'equals', filter: 'a' });
    expect(toModel({ values: [], blank: true })).toEqual({ filterType: 'text', type: 'blank' });
    expect(toModel({ values: ['a', 'b'], blank: true })).toEqual({ filterType: 'set', values: ['a', 'b'], blank: true });
  });

  it('reads back what it wrote, and the text filter a link sets', () => {
    for (const choice of [{ values: ['a'], blank: false }, { values: [], blank: true }, { values: ['a', 'b'], blank: true }]) {
      expect(fromModel(toModel(choice))).toEqual(choice);
    }
    expect(fromModel({ type: 'equals', filter: 'HIGH' })).toEqual({ values: ['HIGH'], blank: false });
    expect(fromModel(null)).toEqual(NO_CHOICE);
  });
});
