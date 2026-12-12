import { describe, expect, it } from 'vitest';
import { shorten } from '../src/names';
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
    expect(labelOf('ca')).toBe('Depended on by');
    expect(labelOf('afferentCoupling')).toBe('Depended on by');
    expect(labelOf('someNewMetric')).toBe('Some new metric');
  });
});

describe('shorten', () => {
  it('keeps a short name and cuts a long one in the middle, keeping the end', () => {
    expect(shorten('com.acme.Order')).toBe('com.acme.Order');
    const long = `com.acme.${'very.long.'.repeat(8)}OrderService`;
    const cut = shorten(long);
    expect(cut).toHaveLength(52);
    expect(cut).toContain('…');
    expect(cut.endsWith('OrderService')).toBe(true);
    expect(cut.startsWith('com.acme.')).toBe(true);
  });
});
