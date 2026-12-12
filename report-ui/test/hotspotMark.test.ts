import { describe, expect, it } from 'vitest';
import { clearMark, framedPackage, inScope, listsHolding, NO_MARK, scopeRows, toggleClass, toggleScope, type Mark, type Scope } from '../src/hotspotMark';

const P1: Scope = { kind: 'package', name: 'a.x' };
const P2: Scope = { kind: 'package', name: 'a.y' };
const S: Scope = { kind: 'subsystem', name: 'a.x' };
const CLASSES = ['a.x.C', 'a.x.sub.D', 'a.y.E', 'a.xx.F', 'a.x.C$Inner'];

interface Op { name: string; apply: (m: Mark) => Mark }
const OPS: Op[] = [
  ...[P1, P2, S].map((s) => ({ name: `scope ${s.kind} ${s.name}`, apply: (m: Mark) => toggleScope(m, s) })),
  ...CLASSES.map((c) => ({ name: `class ${c}`, apply: (m: Mark) => toggleClass(m, c) })),
  { name: 'clear', apply: clearMark }
];

/** Every mark reachable from "no mark" with at most [depth] clicks, with the clicks that led there. */
function reachable(depth: number): { mark: Mark; path: string[] }[] {
  let layer = [{ mark: NO_MARK, path: [] as string[] }];
  const all = [...layer];
  for (let i = 0; i < depth; i += 1) {
    layer = layer.flatMap(({ mark, path }) => OPS.map((op) => ({ mark: op.apply(mark), path: [...path, op.name] })));
    all.push(...layer);
  }
  return all;
}
const pkgOf = (c: string) => c.slice(0, c.lastIndexOf('.'));
const ROWS = CLASSES.map((c) => ({ class: c, package: pkgOf(c) }));

describe('the scope of a mark', () => {
  it('holds the package itself, and for a subsystem everything below it at a dot boundary', () => {
    expect(inScope(P1, 'a.x')).toBe(true);
    expect(inScope(P1, 'a.x.sub')).toBe(false);
    expect(inScope(S, 'a.x.sub')).toBe(true);
    expect(inScope(S, 'a.xx')).toBe(false);
    expect(inScope(undefined, 'anything')).toBe(true);
  });
});

describe('every sequence of up to three clicks', () => {
  const marks = reachable(3);

  it('never leaves a marked class outside the scope', () => {
    for (const { mark, path } of marks) {
      if (mark.cls && mark.scope) {
        expect(inScope(mark.scope, pkgOf(mark.cls)), path.join(' > ')).toBe(true);
      }
    }
  });

  it('shows exactly the places inside the scope on the levels the scope narrows, and all rows elsewhere', () => {
    for (const { mark, path } of marks) {
      for (const level of ['Packages', 'Classes', 'Methods'] as const) {
        const shown = scopeRows(level, ROWS, mark, (r) => r.package);
        const narrows = mark.scope && !(level === 'Packages' && mark.scope.kind === 'package');
        const expected = narrows ? ROWS.filter((r) => inScope(mark.scope, r.package)) : ROWS;
        expect(shown, `${level} after ${path.join(' > ')}`).toEqual(expected);
      }
    }
  });

  it('frames the marked package, else the package of the marked class', () => {
    for (const { mark, path } of marks) {
      const expected = mark.scope?.kind === 'package' ? mark.scope.name : mark.cls ? pkgOf(mark.cls) : undefined;
      expect(framedPackage(mark), path.join(' > ')).toBe(expected);
    }
  });

  it('removes a class mark with the same click and keeps the scope', () => {
    for (const { mark, path } of marks) {
      if (mark.cls) expect(toggleClass(mark, mark.cls), path.join(' > ')).toEqual({ scope: mark.scope });
    }
  });

  it('removes a scope with the same click and keeps the class', () => {
    for (const { mark, path } of marks) {
      if (mark.scope) expect(toggleScope(mark, mark.scope), path.join(' > ')).toEqual({ cls: mark.cls });
    }
  });

  it('marking a scope from no scope and clicking it again returns to the start', () => {
    for (const { mark, path } of marks.filter((m) => m.mark.scope === undefined && m.mark.cls === undefined)) {
      for (const s of [P1, P2, S]) expect(toggleScope(toggleScope(mark, s), s), path.join(' > ')).toEqual({ cls: undefined });
    }
  });
});

describe('a few clicks by hand', () => {
  it('keeps a class that lies in the new scope and drops one that does not', () => {
    const marked = toggleClass(NO_MARK, 'a.x.sub.D');
    expect(toggleScope(marked, S).cls).toBe('a.x.sub.D');
    expect(toggleScope(marked, P1).cls).toBeUndefined();
  });

  it('drops the scope when a class outside it is marked', () => {
    expect(toggleClass({ scope: P1 }, 'a.y.E')).toEqual({ scope: undefined, cls: 'a.y.E' });
  });

  it('treats a nested class as a class of the package of its outer class', () => {
    expect(toggleClass({ scope: P1 }, 'a.x.C$Inner').scope).toEqual(P1);
  });

  it('clear leaves no mark', () => {
    expect(clearMark()).toEqual({});
  });
});

describe('the lists that hold a mark', () => {
  const lists = [
    { key: 'pkgs', level: 'Packages' as const, rows: [{ package: 'a.x' }, { package: 'a.y' }] },
    { key: 'pkgsOther', level: 'Packages' as const, rows: [{ package: 'a.y' }] },
    { key: 'classes', level: 'Classes' as const, rows: [{ class: 'a.x.C' }, { class: 'a.y.E' }] },
    { key: 'classesOther', level: 'Classes' as const, rows: [{ class: 'a.y.E' }] },
    { key: 'methods', level: 'Methods' as const, rows: [{ class: 'a.x.sub.D' }] }
  ];
  const holding = (mark: Mark) => listsHolding(mark, lists);

  it('hold nothing when nothing is marked', () => {
    expect(holding(NO_MARK)).toEqual([]);
  });

  it('are the package lists of the package and the class lists of the class for a marked class', () => {
    expect(holding(toggleClass(NO_MARK, 'a.x.C'))).toEqual(['pkgs', 'classes']);
  });

  it('are the lists with a row in a marked package', () => {
    expect(holding(toggleScope(NO_MARK, P1))).toEqual(['pkgs', 'classes']);
  });

  it('include the sub-packages for a marked subsystem', () => {
    expect(holding(toggleScope(NO_MARK, S))).toEqual(['pkgs', 'classes', 'methods']);
  });

  it('hold no list that has nothing of the place', () => {
    expect(holding(toggleScope(NO_MARK, P2))).toEqual(['pkgs', 'pkgsOther', 'classes', 'classesOther']);
    expect(holding(toggleClass(NO_MARK, 'a.q.Z'))).toEqual([]);
  });
});
