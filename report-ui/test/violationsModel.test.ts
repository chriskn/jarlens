import { describe, expect, it } from 'vitest';
import { COLUMN_ORDER, LEVELS, levelOf, pickView, severityCounts, tabs, typeChips, viewRows, type ViolationRow } from '../src/violationsModel';

const row = (over: Partial<ViolationRow>): ViolationRow => ({ type: 'GOD_CLASS', severity: 'LOW', package: 'a', class: null, method: null, ...over });
const pkg = (type: string, severity = 'LOW', name = 'a') => row({ type, severity, package: name });
const cls = (type: string, severity = 'LOW', name = 'a.C') => row({ type, severity, class: name, package: name.slice(0, name.lastIndexOf('.')) });
const method = (severity = 'LOW', name = 'm') => row({ type: 'HIGH_COMPLEXITY_METHOD', severity, class: 'a.C', method: name });

const rows = [
  pkg('CIRCULAR_DEPENDENCY', 'CRITICAL'), pkg('UNSTABLE_PACKAGE'), pkg('UNSTABLE_PACKAGE', 'MEDIUM', 'b'),
  cls('GOD_CLASS', 'HIGH'), cls('LOW_COHESION_CLASS'), cls('LOW_COHESION_CLASS', 'LOW', 'a.D'), cls('LOW_COHESION_CLASS', 'LOW', 'b.E'),
  method('MEDIUM')
];

describe('the level of a violation', () => {
  it('is the finest place that is named', () => {
    expect(levelOf(pkg('UNSTABLE_PACKAGE'))).toBe('packages');
    expect(levelOf(cls('GOD_CLASS'))).toBe('classes');
    expect(levelOf(method())).toBe('methods');
  });

  it('every row belongs to exactly one level', () => {
    const total = LEVELS.map((level) => viewRows(rows, level, undefined).length).reduce((a, b) => a + b, 0);
    expect(total).toBe(rows.length);
  });
});

describe('the tabs', () => {
  it('come as packages, classes, methods, with the count and the severities', () => {
    expect(tabs(rows).map((t) => [t.level, t.count])).toEqual([['packages', 3], ['classes', 4], ['methods', 1]]);
    expect(tabs(rows)[0].severities).toEqual({ CRITICAL: 1, HIGH: 0, MEDIUM: 1, LOW: 1 });
  });

  it('count a level without rows as zero', () => {
    expect(tabs([]).map((t) => t.count)).toEqual([0, 0, 0]);
  });

  it('severity counts follow the order of the weights', () => {
    expect(Object.keys(severityCounts(rows))).toEqual(['CRITICAL', 'HIGH', 'MEDIUM', 'LOW']);
  });
});

describe('the type chips of a level', () => {
  it('list the types by count, as the summary does, and start with All', () => {
    expect(typeChips(rows, 'classes')).toEqual([{ type: undefined, count: 4 }, { type: 'LOW_COHESION_CLASS', count: 3 }, { type: 'GOD_CLASS', count: 1 }]);
  });

  it('also list a level with one type, so every tab looks the same', () => {
    expect(typeChips(rows, 'methods')).toEqual([{ type: undefined, count: 1 }, { type: 'HIGH_COMPLEXITY_METHOD', count: 1 }]);
  });

  it('list none for a level without rows', () => {
    expect(typeChips([], 'methods')).toEqual([]);
  });

  it('a chip narrows the rows of the level', () => {
    expect(viewRows(rows, 'classes', 'GOD_CLASS')).toHaveLength(1);
    expect(viewRows(rows, 'classes', undefined)).toHaveLength(4);
  });
});

describe('the view a link opens', () => {
  it('starts on the first level that has rows, packages as usual', () => {
    expect(pickView(rows, {})).toEqual({ level: 'packages', type: undefined });
  });

  it('a type opens its level and chip', () => {
    expect(pickView(rows, { type: 'GOD_CLASS' })).toEqual({ level: 'classes', type: 'GOD_CLASS' });
    expect(pickView(rows, { type: 'HIGH_COMPLEXITY_METHOD' })).toEqual({ level: 'methods', type: 'HIGH_COMPLEXITY_METHOD' });
  });

  it('a class or method opens the level of its own', () => {
    expect(pickView(rows, { class: 'a.D' })).toEqual({ level: 'classes', type: undefined });
    expect(pickView(rows, { class: 'a.C', method: 'm' })).toEqual({ level: 'methods', type: undefined });
  });

  it('a package opens the first level with violations in it', () => {
    expect(pickView(rows, { pkg: 'b' })).toEqual({ level: 'packages', type: undefined });
    const onlyClass = rows.filter((r) => r.package !== 'b' || r.class);
    expect(pickView(onlyClass, { pkg: 'b' })).toEqual({ level: 'classes', type: undefined });
  });

  it('a severity opens the first level that has it', () => {
    expect(pickView(rows, { severity: 'HIGH' })).toEqual({ level: 'classes', type: undefined });
    expect(pickView(rows, { severity: 'CRITICAL' })).toEqual({ level: 'packages', type: undefined });
  });

  it('falls back to packages when nothing matches', () => {
    expect(pickView(rows, { pkg: 'zzz' })).toEqual({ level: 'packages', type: undefined });
  });
});

describe('the columns of a level', () => {
  it('start with the place that fits the level', () => {
    expect(COLUMN_ORDER.packages.slice(0, 2)).toEqual(['package', 'severity']);
    expect(COLUMN_ORDER.classes.slice(0, 2)).toEqual(['class', 'severity']);
    expect(COLUMN_ORDER.classes).not.toContain('package');
    expect(COLUMN_ORDER.methods.slice(0, 3)).toEqual(['class', 'method', 'severity']);
    expect(COLUMN_ORDER.methods).not.toContain('package');
  });
});
