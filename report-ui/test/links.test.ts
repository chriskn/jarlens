import { describe, expect, it } from 'vitest';
import { link, parseParams, type LinkParams } from '../src/links';
import { compileRegex, matches } from '../src/regex';

describe('link helper', () => {
  it('builds a plain link and one with parameters', () => {
    expect(link('tangles')).toBe('tangles.html');
    expect(link('violations', { pkg: 'a.b' })).toBe('violations.html?pkg=a.b');
  });

  it('round-trips every parameter, also with special characters', () => {
    const params: LinkParams = { pkg: 'com.acme', class: 'com.acme.Outer$Inner', cycle: 'PKGSCC_001', focus: 'a b&c=d' };
    const url = link('graph', params);
    expect(parseParams(url.slice(url.indexOf('?')))).toEqual(params);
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

import { gradeLevel, nextBand, percentileRows, tangleLevel } from '../src/summary';

describe('summary helpers', () => {
  it('maps grades to colour levels', () => {
    expect(['Excellent', 'Good', 'Acceptable', 'Poor'].map(gradeLevel)).toEqual(['ok', 'low', 'medium', 'critical']);
  });

  it('colours a tangle share by the band of its health points', () => {
    expect(tangleLevel('package', 5)).toBe('ok');
    expect(tangleLevel('package', 50)).toBe('medium');
    expect(tangleLevel('package', 95)).toBe('critical');
    expect(tangleLevel('class', 25)).toBe('medium');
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

import { countViolations, methodKey } from '../src/violationCounts';

describe('violation counts and the method link', () => {
  const rows = [
    { package: 'a', class: 'a.X', method: 'run', descriptor: '()V', suppressed: false },
    { package: 'a', class: 'a.X', method: '', descriptor: '', suppressed: false },
    { package: 'a', class: 'a.Y', method: 'run', descriptor: '()V', suppressed: true },
    { package: 'b', class: '', method: '', descriptor: '', suppressed: false }
  ];

  it('counts per package, class and method, without the suppressed ones', () => {
    const counts = countViolations(rows);
    expect(counts.byPackage.get('a')).toBe(2);
    expect(counts.byPackage.get('b')).toBe(1);
    expect(counts.byClass.get('a.X')).toBe(2);
    expect(counts.byClass.has('a.Y')).toBe(false);
    expect(counts.byMethod.get(methodKey('a.X', 'run', '()V'))).toBe(1);
  });

  it('puts a class and a method into the link to the violations', () => {
    expect(link('violations', { class: 'a.X', method: 'run' })).toBe('violations.html?class=a.X&method=run');
    expect(parseParams('?class=a.X&method=run')).toEqual({ class: 'a.X', method: 'run' });
  });
});
