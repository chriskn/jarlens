import { describe, expect, it } from 'vitest';
import { defaultLog, GROUPS, METRICS, plotPoints, PRESETS, strongest, trend, trendSegment } from '../src/scatterModel';

const packages = [
  { package: 'a', classes: 4, ca: 10, maxWmc: 80, instability: 0.2, abstractness: 0.5, violations: 3 },
  { package: 'b', classes: 1, ca: 0, maxWmc: 5, instability: 0.9, abstractness: 0, violations: 0 },
  { package: 'c', classes: 9, ca: 40, maxWmc: 30, instability: 0.5, abstractness: 0.25, violations: 1 }
];

describe('metrics and presets', () => {
  it('lists every metric once and names its group', () => {
    const keys = METRICS.map((m) => m.key);
    expect(new Set(keys).size).toBe(keys.length);
    expect(METRICS.every((m) => GROUPS.includes(m.group))).toBe(true);
  });

  it('builds every preset from listed metrics', () => {
    const keys = new Set(METRICS.map((m) => m.key));
    for (const p of PRESETS) {
      expect([p.x, p.y, p.size].every((k) => keys.has(k))).toBe(true);
      expect(p.colour === 'none' || keys.has(p.colour)).toBe(true);
    }
  });

  it('starts counts on a log axis and ratios and averages on a linear one', () => {
    expect(defaultLog('maxWmc')).toBe(true);
    expect(defaultLog('instability')).toBe(false);
    expect(defaultLog('relationalCohesion')).toBe(false);
  });

  it('does not treat package cohesion as a ratio of 0 to 1: its values go above 1', () => {
    expect(METRICS.find((m) => m.key === 'relationalCohesion')?.scale).toBe('value');
  });
});

describe('plotPoints', () => {
  it('takes the values of the four keys', () => {
    const { shown } = plotPoints(packages, { x: 'ca', y: 'maxWmc', size: 'classes', colour: 'violations' }, false, false);
    expect(shown.find((p) => p.name === 'a')).toEqual({ name: 'a', x: 10, y: 80, size: 4, colour: 3 });
  });

  it('counts the packages that a log axis cannot draw instead of dropping them silently', () => {
    const { shown, hidden } = plotPoints(packages, { x: 'ca', y: 'maxWmc', size: 'classes', colour: 'none' }, true, false);
    expect(shown.map((p) => p.name)).toEqual(['a', 'c']);
    expect(hidden).toBe(1);
  });

  it('keeps zeros on linear axes', () => {
    expect(plotPoints(packages, { x: 'ca', y: 'maxWmc', size: 'classes', colour: 'none' }, false, false).hidden).toBe(0);
  });

  it('gives a colour of 0 when no colour metric is chosen', () => {
    expect(plotPoints(packages, { x: 'ca', y: 'maxWmc', size: 'classes', colour: 'none' }, false, false).shown[0].colour).toBe(0);
  });
});

describe('strongest', () => {
  const { shown } = plotPoints(packages, { x: 'ca', y: 'maxWmc', size: 'classes', colour: 'none' }, false, false);

  it('names the points furthest out, as a share of the scale of each axis', () => {
    expect([...strongest(shown, 1, 40, 100)]).toEqual(['c']);
    expect([...strongest(shown, 2, 40, 100)]).toEqual(['c', 'a']);
  });

  it('names none for 0 and all for a big number', () => {
    expect(strongest(shown, 0, 1, 1).size).toBe(0);
    expect(strongest(shown, 99, 1, 1).size).toBe(3);
  });
});

describe('trend', () => {
  const line = (pts: [number, number][]) => pts.map(([x, y]) => ({ name: '', x, y, size: 1, colour: 0 }));

  it('fits a straight line through the points by least squares', () => {
    const t = trend(line([[0, 1], [1, 3], [2, 5]]))!;
    expect(t.slope).toBeCloseTo(2);
    expect(t.intercept).toBeCloseTo(1);
    expect(t.r2).toBeCloseTo(1);
  });

  it('reports how well the line fits', () => {
    expect(trend(line([[0, 0], [1, 1], [2, 0], [3, 1]]))!.r2).toBeLessThan(0.5);
  });

  it('has no trend for fewer than two points or no spread in x', () => {
    expect(trend(line([[1, 1]]))).toBeUndefined();
    expect(trend(line([[2, 1], [2, 5]]))).toBeUndefined();
  });

  it('has an r2 of 1 when y does not vary at all', () => {
    expect(trend(line([[0, 3], [1, 3], [2, 3]]))!.r2).toBe(1);
  });

  it('cuts the line to the range of the y axis', () => {
    const seg = trendSegment({ slope: 2, intercept: 0, r2: 1 }, 0, 1, 0, 1);
    expect(seg).toEqual([[0, 0], [0.5, 1]]);
  });

  it('keeps the x range when the line stays inside the y range', () => {
    expect(trendSegment({ slope: 1, intercept: 0, r2: 1 }, 0.2, 0.8, 0, 1)).toEqual([[0.2, 0.2], [0.8, 0.8]]);
  });

  it('has no segment when the line lies wholly outside the y range', () => {
    expect(trendSegment({ slope: 0, intercept: 5, r2: 0 }, 0, 1, 0, 1)).toBeUndefined();
  });
});
