import { describe, expect, it } from 'vitest';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { relativeName } from '../src/cells';
import { stepColor } from '../src/colourSteps';
import { labelOf } from '../src/labels';
import { limitOf, limitSteps } from '../src/limits';

const THRESHOLDS = { weightedMethodsPerClass: '<= 100', instabilityPkg: '<= 0.8', cyclomaticComplexity: '<= 15' };

describe('limits', () => {
  it('reads the number of a threshold for the metric keys it limits', () => {
    expect(limitOf('wmc', THRESHOLDS)).toBe(100);
    expect(limitOf('maxWmc', THRESHOLDS)).toBe(100);
    expect(limitOf('instability', THRESHOLDS)).toBe(0.8);
    expect(limitOf('maxMethodCc', THRESHOLDS)).toBe(15);
  });

  it('has no limit for a metric without one or without thresholds', () => {
    expect(limitOf('classes', THRESHOLDS)).toBeUndefined();
    expect(limitOf('wmc', undefined)).toBeUndefined();
    expect(limitOf('cbo', THRESHOLDS)).toBeUndefined();
  });

  it('steps at half the limit, the limit and twice the limit', () => {
    const steps = limitSteps(10);
    expect(steps.map((s) => [s.gt, s.lte])).toEqual([[undefined, 5], [5, 10], [10, 20], [20, undefined]]);
  });
});

describe('labels', () => {
  it('uses plain words for known metrics and splits the capitals of the rest', () => {
    expect(labelOf('ca')).toBe('Ca');
    expect(labelOf('relationalCohesion')).toBe('Relational cohesion');
    expect(labelOf('someNewMetric')).toBe('Some new metric');
  });
});

describe('names relative to the root package', () => {
  it('cuts the root and its dot from a name below it, and leaves others alone', () => {
    expect(relativeName('org.acme.web.Page', 'org.acme')).toBe('web.Page');
    expect(relativeName('org.acmeish.Page', 'org.acme')).toBe('org.acmeish.Page');
    expect(relativeName('org.acme', 'org.acme')).toBe('org.acme');
    expect(relativeName('a.B', '')).toBe('a.B');
  });
});

describe('the colour steps of a metric', () => {
  const steps = [
    { op: 'gt', value: 15, color: 'HIGH' },
    { op: 'gt', value: 10, color: 'MEDIUM' },
    { op: 'else', color: 'LOW' }
  ];

  it('takes the first step that holds', () => {
    expect(stepColor(20, steps)).toBe('HIGH');
    expect(stepColor(12, steps)).toBe('MEDIUM');
    expect(stepColor(3, steps)).toBe('LOW');
  });

  it('knows ranges and equality', () => {
    expect(stepColor(5, [{ op: 'between', from: 1, to: 5, color: 'MEDIUM' }])).toBe('MEDIUM');
    expect(stepColor(6, [{ op: 'between', from: 1, to: 5, color: 'MEDIUM' }])).toBeUndefined();
    expect(stepColor(2, [{ op: 'eq', value: 2, color: 'HIGH' }])).toBe('HIGH');
  });
});

describe('the cycle colour', () => {
  const tokens = readFileSync(resolve(__dirname, '../src/styles/tokens.css'), 'utf8');
  const hex = (name: string) => new RegExp(`${name}:\\s*(#[0-9a-fA-F]{6})`).exec(tokens)?.[1] ?? '';
  const luminance = (color: string) => {
    const [r, g, b] = [1, 3, 5].map((i) => parseInt(color.slice(i, i + 2), 16) / 255)
      .map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
  };
  const contrast = (a: string, b: string) => {
    const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x);
    return (hi + 0.05) / (lo + 0.05);
  };

  it('is a token, violet, and not the colour of a Critical violation', () => {
    const cycle = hex('--cycle');
    expect(cycle).not.toBe('');
    expect(cycle).not.toBe(hex('--level-critical'));
    const [r, g, b] = [1, 3, 5].map((i) => parseInt(cycle.slice(i, i + 2), 16));
    expect(b).toBeGreaterThan(g);
    expect(r).toBeGreaterThan(g);
  });

  it('can be read on the white surface (3:1 for graphical objects)', () => {
    expect(contrast(hex('--cycle'), hex('--surface'))).toBeGreaterThanOrEqual(4.5);
  });
});
