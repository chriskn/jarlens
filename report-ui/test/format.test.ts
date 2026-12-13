import { describe, expect, it } from 'vitest';
import { count, definition, percent, plural, rule } from '../src/format';

describe('format', () => {
  it('writes counts with a thousands separator', () => {
    expect(count(4712)).toBe('4,712');
    expect(count(7)).toBe('7');
  });

  it('writes a share with one decimal and no space', () => {
    expect(percent(68.74)).toBe('68.7%');
    expect(percent(95.1)).toBe('95.1%');
    expect(percent(3)).toBe('3.0%');
  });

  it('writes the plural of a noun, also of a word that ends in s', () => {
    expect(plural(1, 'class', 'classes')).toBe('1 class');
    expect(plural(18, 'class', 'classes')).toBe('18 classes');
    expect(plural(1, 'subpackage', 'subpackages')).toBe('1 subpackage');
    expect(plural(4712, 'package', 'packages')).toBe('4,712 packages');
  });

  it('writes the signs of a rule', () => {
    expect(rule('>= 30: HIGH')).toBe('≥ 30: HIGH');
    expect(rule('<= 10')).toBe('≤ 10');
    expect(rule('else')).toBe('otherwise');
    expect(rule('between 1.5 and 4')).toBe('between 1.5 and 4');
  });

  it('writes the signs of a definition, with the times sign for a product', () => {
    expect(definition('Impact desc (Impact = WMC x (1 + Ca)), Ca >= 3')).toBe('Impact desc (Impact = WMC × (1 + Ca)), Ca ≥ 3');
    expect(definition('max desc')).toBe('max desc');
  });
});
