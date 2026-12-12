import { describe, expect, it } from 'vitest';
import { relativeName, stepColor } from '../src/cells';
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
