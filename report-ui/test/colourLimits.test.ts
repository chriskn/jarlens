import { describe, expect, it } from 'vitest';
import { colourLimits } from '../src/colourSteps';

describe('colourLimits', () => {
  it('names the limits of the colours from the steps of the legend, the lower one first', () => {
    const steps = [{ op: 'gt', value: 100, color: 'HIGH' }, { op: 'gt', value: 50, color: 'MEDIUM' }, { op: 'else', color: 'LOW' }];
    expect(colourLimits(steps)).toBe('Medium > 50, High > 100');
  });

  it('writes real comparison signs and ranges', () => {
    const steps = [{ op: 'gte', value: 0.3, color: 'HIGH' }, { op: 'between', from: 2, to: 5, color: 'MEDIUM' }, { op: 'lte', value: 1, color: 'MEDIUM' }];
    expect(colourLimits(steps)).toBe('Medium ≤ 1, Medium 2 to 5, High ≥ 0.3');
  });

  it('is empty without steps or with only the else step', () => {
    expect(colourLimits(undefined)).toBe('');
    expect(colourLimits([{ op: 'else', color: 'LOW' }])).toBe('');
  });
});
