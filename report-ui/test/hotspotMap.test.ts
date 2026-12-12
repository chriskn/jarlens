import { describe, expect, it } from 'vitest';
import { matrixRows, packageOfClass, subsystemCounts, subsystemDepth, subsystemOf, type SubsystemCount } from '../src/hotspotMap';
import { wholeJar } from '../src/hotspotOverview';
import type { HotspotKey } from '../src/hotspots';

describe('subsystems', () => {
  it('are the first segment below the root package, the root package itself is (root)', () => {
    expect(subsystemOf('org.acme.core.util', 'org.acme')).toBe('core');
    expect(subsystemOf('org.acme.core', 'org.acme')).toBe('core');
    expect(subsystemOf('org.acme', 'org.acme')).toBe('(root)');
    expect(subsystemOf('core.util', '')).toBe('core');
  });

  it('take a nested class to the package of its outer class', () => {
    expect(packageOfClass('org.acme.core.Outer$Inner')).toBe('org.acme.core');
    expect(packageOfClass('Plain')).toBe('');
  });

  it('count the entries of every list, the subsystem with the most first', () => {
    const lists = {
      complexAndWidelyUsed: [{ class: 'org.acme.core.A' }, { class: 'org.acme.io.B' }],
      dominantMethod: [{ class: 'org.acme.core.A' }], broadClasses: [],
      cycleHubs: [{ package: 'org.acme.core' }],
      zoneOfPain: [], mostDependent: [],
      topMethods: [{ class: 'org.acme.io.B' }]
    } as unknown as Record<HotspotKey, Record<string, unknown>[]>;

    const counts = subsystemCounts(lists, 'org.acme');

    expect(counts.map((c) => [c.subsystem, c.total])).toEqual([['core', 3], ['io', 2]]);
    expect(counts[0].counts).toMatchObject({ complexAndWidelyUsed: 1, dominantMethod: 1, cycleHubs: 1, topMethods: 0 });
  });
});

describe('the matrix', () => {
  const lists = {
    complexAndWidelyUsed: [{ class: 'a.One' }, { class: 'a.Two' }],
    dominantMethod: [{ class: 'a.Two' }, { class: 'a.Four' }]
  } as unknown as Record<HotspotKey, Record<string, unknown>[]>;

  it('lists the places in a list, the most lists first, then the best rank', () => {
    const rows = matrixRows(lists, 'class', ['complexAndWidelyUsed', 'dominantMethod']);

    expect(rows.map((r) => r.name)).toEqual(['a.Two', 'a.One', 'a.Four']);
    expect(rows[0]).toMatchObject({ marks: [true, true], count: 2 });
    expect(rows[1].marks).toEqual([true, false]);
    expect(rows[2].marks).toEqual([false, true]);
  });
});

describe('the subsystem depth', () => {
  it('goes one level deeper while the packages fall into too few parts', () => {
    const packages = ['org.hibernate', 'org.hibernate.dialect', 'org.hibernate.query.sqm', 'org.hibernate.sql', 'org.hibernate.type', 'org.hibernate.mapping'];

    expect(subsystemDepth(packages, 'org')).toBe(2);
    expect(subsystemOf('org.hibernate.query.sqm', 'org', 2)).toBe('hibernate.query');
  });

  it('stays at 1 when the first level already tells the parts apart', () => {
    expect(subsystemDepth(['a.b', 'a.c', 'a.d', 'a.e', 'a.f'], 'a')).toBe(1);
  });
});

describe('the bar of the whole JAR', () => {
  const counts = (n: number) => ({ cycleHubs: n, zoneOfPain: 0, mostDependent: 0, complexAndWidelyUsed: 1, dominantMethod: 0, broadClasses: 0, topMethods: 0 }) as SubsystemCount['counts'];
  it('sums every list over the subsystems and is empty without hotspots', () => {
    const [bar] = wholeJar([{ subsystem: 'a', total: 3, counts: counts(2) }, { subsystem: 'b', total: 5, counts: counts(4) }]);
    expect(bar.total).toBe(8);
    expect(bar.counts.cycleHubs).toBe(6);
    expect(bar.counts.complexAndWidelyUsed).toBe(2);
    expect(wholeJar([])).toEqual([]);
  });
});
