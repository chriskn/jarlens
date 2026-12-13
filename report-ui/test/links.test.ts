import { describe, expect, it } from 'vitest';
import { link, parseParams, type LinkParams } from '../src/links';
import { compileRegex, matches } from '../src/regex';

describe('link helper', () => {
  it('builds a plain link and one with parameters', () => {
    expect(link('tangles')).toBe('tangles.html');
    expect(link('violations', { pkg: 'a.b' })).toBe('violations.html?pkg=a.b');
  });

  it('round-trips every parameter, also with special characters', () => {
    const params: LinkParams = { pkg: 'com.acme', class: 'com.acme.Outer$Inner', tangle: 'PKGSCC_001', focus: 'a b&c=d' };
    const url = link('graph', params);
    expect(parseParams(url.slice(url.indexOf('?')))).toEqual(params);
  });

  it('reads the old parameter cycle as the id of a tangle', () => {
    expect(parseParams('?cycle=PKGSCC_001')).toEqual({ tangle: 'PKGSCC_001' });
    expect(parseParams('?cycle=a&tangle=b')).toEqual({ tangle: 'b' });
  });

  it('leaves out empty parameters', () => {
    expect(link('metrics', { pkg: '' })).toBe('metrics.html');
    expect(parseParams('')).toEqual({});
  });
});

describe('regex filter', () => {
  it('passes everything without text', () => {
    expect(matches(compileRegex('').regex, 'x')).toBe(true);
  });

  it('matches case-insensitively and treats null as empty', () => {
    const { regex } = compileRegex('^com\\.acme');
    expect(matches(regex, 'COM.ACME.shop')).toBe(true);
    expect(matches(regex, 'org.acme')).toBe(false);
    expect(matches(regex, null)).toBe(false);
  });

  it('flags text that is no regex', () => {
    expect(compileRegex('(').error).toBe(true);
  });
});

describe('link helper, filters of the violations page', () => {
  it('carries the violation type and severity', () => {
    const url = link('violations', { type: 'GOD_CLASS', severity: 'HIGH' });
    expect(url).toBe('violations.html?type=GOD_CLASS&severity=HIGH');
    expect(parseParams(url.slice(url.indexOf('?')))).toEqual({ type: 'GOD_CLASS', severity: 'HIGH' });
  });
});

import { bandRank, gradeLevel, severityLevel } from '../src/levels';
import { nextBand, percentileRows, tangleLevel } from '../src/summary';

describe('summary helpers', () => {
  it('maps grades to colour levels', () => {
    const bands = ['Excellent', 'Good', 'Acceptable', 'Poor'].map((label) => ({ label }));
    expect(bands.map((band) => gradeLevel(band.label, bands))).toEqual(['ok', 'good', 'medium', 'critical']);
  });

  it('colours a grade by its place among the grade bands of the run, whatever the labels are', () => {
    const renamed = ['A', 'B', 'C', 'D', 'E'].map((label) => ({ label }));
    expect(renamed.map((band) => gradeLevel(band.label, renamed))).toEqual(['ok', 'good', 'medium', 'medium', 'critical']);
    expect(gradeLevel('unknown', renamed)).toBe('critical');
  });

  it('maps severities to levels and ranks the most severe band first', () => {
    expect(['CRITICAL', 'HIGH', 'MEDIUM', 'LOW'].map(severityLevel)).toEqual(['critical', 'high', 'medium', 'low']);
    expect(['HIGH', 'LOW', 'CRITICAL', 'MEDIUM'].sort((a, b) => bandRank(a)! - bandRank(b)!)).toEqual(['CRITICAL', 'HIGH', 'MEDIUM', 'LOW']);
    expect(bandRank('something else')).toBeUndefined();
  });

  it('colours a tangle share by the band of its health points', () => {
    const bands = [1, 2, 3, 4, 5].map((points) => ({ rule: '', points }));
    expect([0, 1, 2, 3, 4].map((matched) => tangleLevel({ matched, bands }))).toEqual(['ok', 'low', 'medium', 'high', 'critical']);
    expect(tangleLevel({ matched: 1, bands: bands.slice(0, 3) })).toBe('medium');
    expect(tangleLevel(undefined)).toBe('ok');
  });

  it('finds the next band that gives more points', () => {
    const bands = [{ rule: '< 5', points: 30 }, { rule: '< 10', points: 25 }, { rule: '< 15', points: 15 }, { rule: 'else', points: 5 }];
    expect(nextBand({ bands, matched: 3, points: 5 })).toEqual({ rule: '< 15', gain: 10 });
    expect(nextBand({ bands, matched: 0, points: 30 })).toBeNull();
  });

  it('shows missing numbers as a dash', () => {
    const d = { n: 3, lowN: true, p50: { value: 1 }, p75: { value: 2 }, p90: { value: 3 }, max: 9, limit: null, shareAbove: null };
    expect(percentileRows([{ name: 'x', d }])[0]).toMatchObject({ limit: '-', shareAbove: '-', max: '9', lowN: true });
  });
});

describe('the link to the violations of a method', () => {
  it('puts a class and a method into the link to the violations', () => {
    expect(link('violations', { class: 'a.X', method: 'run' })).toBe('violations.html?class=a.X&method=run');
    expect(parseParams('?class=a.X&method=run')).toEqual({ class: 'a.X', method: 'run' });
  });
});

describe('a distribution without percentiles', () => {
  it('shows every missing percentile as a dash instead of failing (the method CC of a JAR without methods)', () => {
    const d = { n: 0, lowN: true, p50: null, p75: null, p90: null, max: null, limit: 15, shareAbove: null };
    expect(percentileRows([{ name: 'x', d }])[0]).toMatchObject({ p50: '-', p75: '-', p90: '-', max: '-', limit: '15' });
  });
});

import { formatTime } from '../src/time';

describe('the time format', () => {
  it('shows date and time to the second', () => {
    expect(formatTime('2026-12-06T18:30:42.455051800')).toBe('2026-12-06 18:30:42');
    expect(formatTime('not a time')).toBe('not a time');
  });
});
import { binLabel, binRange, limitPosition, type Bin } from '../src/summary';

const BINS: Bin[] = [
  { from: 0, to: 0, count: 0 }, { from: 1, to: 1, count: 4 }, { from: 2, to: 2, count: 1 }, { from: 3, to: 4, count: 2 },
  { from: 5, to: 9, count: 3 }, { from: 10, to: 14, count: 1 }, { from: 15, to: null, count: 1 }
];

describe('the histogram of a distribution', () => {
  it('names a bin by its range and labels the axis with its lowest value', () => {
    expect(binRange(BINS[1])).toBe('1');
    expect(binRange(BINS[3])).toBe('3-4');
    expect(binRange(BINS[6])).toBe('15+');
    expect(binLabel(BINS[4])).toBe('5');
  });

  it('puts the limit at the boundary above it: more than 9 starts at 10, the start of its bin', () => {
    expect(limitPosition(BINS, 9)).toBeCloseTo((100 * 5) / 7);
  });

  it('puts a limit inside a bin in proportion, and one in the open bin at its start', () => {
    expect(limitPosition(BINS, 11)).toBeCloseTo((100 * (5 + 2 / 5)) / 7);
    expect(limitPosition(BINS, 40)).toBeCloseTo((100 * 6) / 7);
  });

  it('has no place for a limit without bins', () => {
    expect(limitPosition([], 10)).toBeUndefined();
  });
});

import { withCounts } from '../src/summary';

describe('the counts of a histogram', () => {
  it('belong to the bins in their order, and a missing count is 0', () => {
    expect(withCounts([{ from: 0, to: 0 }, { from: 1, to: null }], [3])).toEqual([{ from: 0, to: 0, count: 3 }, { from: 1, to: null, count: 0 }]);
  });
});
