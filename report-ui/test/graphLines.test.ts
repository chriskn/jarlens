import type { ElementDefinition } from 'cytoscape';
import { describe, expect, it } from 'vitest';
import { drawnLines, type Shard } from '../src/graphLines';
import { levelWithUnfolded } from '../src/graphUnfold';

// The rule under test (graphLines.ts): a class dependency is drawn on exactly one line, between what stands for its two
// classes: the class when its package is open, else the folded box that holds it. These tests build the data the way the
// writer does (shard rows, class dependencies, the table of package pairs) from a list of class dependencies, and
// compare the picture with a count made directly from that list.

type Unit = [from: string, to: string];

interface World {
  nodes: Record<string, unknown>[];
  pairs: Record<string, unknown>[];
  /** The shard of a package: all its classes, its rows and class dependencies. */
  shard: (pkg: string, drawn?: (cls: string) => boolean) => Shard;
  packageOf: (cls: string) => string;
}

/** Packages by name with their own classes (a class is `<package>.<name>`); the parent of a package is the longest shorter one. */
function world(classesOf: Record<string, string[]>, units: Unit[]): World {
  const names = Object.keys(classesOf);
  const parentOf = (pkg: string) => names.filter((n) => pkg.startsWith(`${n}.`)).sort((a, b) => b.length - a.length)[0] ?? '';
  const nodes = names.map((id) => ({
    id, package: id, label: id.slice(id.lastIndexOf('.') + 1), parent: parentOf(id), children: names.filter((n) => parentOf(n) === id).length,
    ownClasses: classesOf[id].length, classes: classesOf[id].length, violations: 0, tangle: false, ca: 0, ce: 0, instability: 0, x: 0, y: 0
  }));
  const owner = new Map(names.flatMap((n) => classesOf[n].map((c): [string, string] => [`${n}.${c}`, n])));
  const packageOf = (cls: string) => owner.get(cls) ?? '';
  const counts = new Map<string, number>();
  units.forEach(([a, b]) => {
    const [pa, pb] = [packageOf(a), packageOf(b)];
    if (pa !== pb) counts.set(`${pa}>${pb}`, (counts.get(`${pa}>${pb}`) ?? 0) + 1);
  });
  const pairs = [...counts].map(([key, classes]) => ({ from: key.split('>')[0], to: key.split('>')[1], classes, cyclic: false }));
  const shard = (pkg: string, drawn: (cls: string) => boolean = () => true): Shard => {
    const rows = new Map<string, number>();
    const add = (key: string) => rows.set(key, (rows.get(key) ?? 0) + 1);
    units.forEach(([a, b]) => {
      const [pa, pb] = [packageOf(a), packageOf(b)];
      if (pa === pb) return;
      if (pa === pkg) add(`${a}|${pb}|out`);
      if (pb === pkg) add(`${b}|${pa}|in`);
    });
    return {
      classes: classesOf[pkg].map((c) => `${pkg}.${c}`).filter(drawn).map((cls, i) => ({ class: cls, label: cls.slice(pkg.length + 1), kind: 'class', x: i * 10, y: 0, ca: 0, ce: 0 })),
      edges: [],
      external: [...rows].map(([key, classes]) => {
        const [cls, other, direction] = key.split('|');
        return { class: cls, package: other, direction, classes, cyclic: false };
      }),
      dependencies: units.filter(([a, b]) => packageOf(a) === pkg && packageOf(b) !== pkg).map(([from, to]) => ({ from, to, type: 'DEPENDENCY', cyclic: false }))
    };
  };
  return { nodes, pairs, shard, packageOf };
}

/** The picture as `from>to` with the number of dependencies on it (a class to class line counts one). */
function counted(elements: ElementDefinition[]): Record<string, number> {
  const sums: Record<string, number> = {};
  elements.filter((e) => e.group === 'edges').forEach((e) => {
    const key = `${e.data.source}>${e.data.target}`;
    sums[key] = (sums[key] ?? 0) + (e.data.label === undefined ? 1 : Number(e.data.label));
  });
  return sums;
}

const picture = (w: World, level: string, open: string[], drawn?: (cls: string) => boolean) =>
  levelWithUnfolded(w.nodes, w.pairs, level, new Map([level, ...open].map((pkg) => [pkg, w.shard(pkg, pkg === level ? drawn : undefined)])));

// ---- the nine states of two sibling packages -------------------------------------------------------------------

describe('two sibling packages, P and Q, each with a class and a sub-package with a class', () => {
  // all four dependencies between their classes
  const w = world(
    { app: ['Main'], 'app.p': ['p1'], 'app.p.s': ['ps'], 'app.q': ['q1'], 'app.q.s': ['qs'] },
    [['app.p.p1', 'app.q.q1'], ['app.p.p1', 'app.q.s.qs'], ['app.p.s.ps', 'app.q.q1'], ['app.p.s.ps', 'app.q.s.qs']]
  );
  // how a package is shown: folded (F), unfolded with its sub-package folded (U), unfolded with the sub-package unfolded (UU)
  const states: Record<string, string[]> = { F: [], U: ['p'], UU: ['p', 'p.s'] };
  const open = (state: string, pkg: string) => states[state].map((s) => s.replace(/^p/, pkg)).map((s) => `app.${s}`);

  // what each state of P and Q draws, written by hand: rep of p1 is P (F) or p1; rep of ps is P (F), P.s (U) or ps (UU)
  const expected: Record<string, Record<string, number>> = {
    'F F': { 'app.p>app.q': 4 },
    'F U': { 'app.p>app.q.q1': 2, 'app.p>app.q.s': 2 },
    'F UU': { 'app.p>app.q.q1': 2, 'app.p>app.q.s.qs': 2 },
    'U F': { 'app.p.p1>app.q': 2, 'app.p.s>app.q': 2 },
    'U U': { 'app.p.p1>app.q.q1': 1, 'app.p.p1>app.q.s': 1, 'app.p.s>app.q.q1': 1, 'app.p.s>app.q.s': 1 },
    'U UU': { 'app.p.p1>app.q.q1': 1, 'app.p.p1>app.q.s.qs': 1, 'app.p.s>app.q.q1': 1, 'app.p.s>app.q.s.qs': 1 },
    'UU F': { 'app.p.p1>app.q': 2, 'app.p.s.ps>app.q': 2 },
    'UU U': { 'app.p.p1>app.q.q1': 1, 'app.p.p1>app.q.s': 1, 'app.p.s.ps>app.q.q1': 1, 'app.p.s.ps>app.q.s': 1 },
    'UU UU': { 'app.p.p1>app.q.q1': 1, 'app.p.p1>app.q.s.qs': 1, 'app.p.s.ps>app.q.q1': 1, 'app.p.s.ps>app.q.s.qs': 1 }
  };

  Object.entries(expected).forEach(([key, lines]) => {
    const [p, q] = key.split(' ');
    it(`P ${p}, Q ${q}`, () => {
      expect(counted(picture(w, 'app', [...open(p, 'p'), ...open(q, 'q')]))).toEqual(lines);
    });
  });

  it('draws a class to class line in the style of its type, without a number', () => {
    const lines = picture(w, 'app', ['app.p', 'app.q']).filter((e) => e.data.id === 'app.p.p1>app.q.q1>DEPENDENCY');
    expect(lines).toHaveLength(1);
    expect(lines[0].data.label).toBeUndefined();
    expect(lines[0].classes).toContain('class-edge');
  });

  it('draws a line from a class to a box, and from a box to a class, with the number', () => {
    const lines = picture(w, 'app', ['app.p']).filter((e) => e.data.source === 'app.p.p1');
    expect(lines.map((e) => [e.data.id, e.data.label, e.classes])).toEqual([['x:app.p.p1>app.q', '2', 'cross']]);
  });
});

// ---- dependencies between a package and the packages inside it ------------------------------------------------------

describe('a package and its own sub-package', () => {
  const w = world(
    { app: ['Main'], 'app.p': ['p1'], 'app.p.s': ['ps'] },
    [['app.p.p1', 'app.p.s.ps'], ['app.p.s.ps', 'app.p.p1'], ['app.Main', 'app.p.s.ps']]
  );

  it('are lines inside the unfolded package while the sub-package is a box: the class and the box are siblings', () => {
    const lines = picture(w, 'app', ['app.p']).filter((e) => e.group === 'edges');
    expect(lines.map((e) => [e.data.source, e.data.target, e.data.label, e.classes].join(' ')).sort()).toEqual([
      'app.Main app.p.s 1 cross',
      'app.p.p1 app.p.s 1 cross internal',
      'app.p.s app.p.p1 1 cross internal'
    ]);
  });

  it('are class to class lines between packages once the sub-package is unfolded too, so no internal line', () => {
    const lines = picture(w, 'app', ['app.p', 'app.p.s']).filter((e) => e.group === 'edges');
    // the two classes lie in different packages (parent and child), they are no siblings
    expect(lines.filter((e) => String(e.classes).includes('internal'))).toEqual([]);
    expect(lines.map((e) => e.data.id).sort()).toEqual([
      'app.Main>app.p.s.ps>DEPENDENCY', 'app.p.p1>app.p.s.ps>DEPENDENCY', 'app.p.s.ps>app.p.p1>DEPENDENCY'
    ]);
  });

  it('ignores an unfolded sub-package whose parent is folded: the folded parent stands for everything inside', () => {
    // the sub-package is still in the set of unfolded packages after its parent was folded: it is not in the picture
    const lines = counted(picture(w, 'app', ['app.p.s']));
    expect(lines).toEqual({ 'app.Main>app.p': 1 });
  });
});

// ---- the lines that "Hide internal package dependencies" hides ---------------------------------------------------------

describe('internal lines: only those between siblings, two nodes that sit directly in the same unfolded package', () => {
  const w = world(
    { j: [], 'j.export': [], 'j.export.html': ['HtmlReportGenerator'], 'j.export.html.graph': ['GraphDataBuilderKt'], 'j.export.table': ['MetricText'] },
    [
      ['j.export.html.HtmlReportGenerator', 'j.export.html.graph.GraphDataBuilderKt'],
      ['j.export.html.HtmlReportGenerator', 'j.export.table.MetricText'],
      ['j.export.html.graph.GraphDataBuilderKt', 'j.export.table.MetricText']
    ]
  );
  const internal = (open: string[], level = 'j') =>
    picture(w, level, open).filter((e) => e.group === 'edges' && String(e.classes).includes('internal')).map((e) => `${e.data.source}>${e.data.target}`).sort();
  const all = (open: string[], level = 'j') => picture(w, level, open).filter((e) => e.group === 'edges').map((e) => `${e.data.source}>${e.data.target}`).sort();

  it('hides the line from a class to the sub-package beside it, and keeps the lines to a package elsewhere', () => {
    const open = ['j.export', 'j.export.html'];
    expect(internal(open)).toEqual(['j.export.html.HtmlReportGenerator>j.export.html.graph']);
    expect(all(open)).toEqual([
      'j.export.html.HtmlReportGenerator>j.export.html.graph', 'j.export.html.HtmlReportGenerator>j.export.table', 'j.export.html.graph>j.export.table'
    ]);
  });

  it('keeps every line of a class in a package and a class in its sub-package: parent and child are no siblings', () => {
    const open = ['j.export', 'j.export.html', 'j.export.html.graph', 'j.export.table'];
    expect(internal(open)).toEqual([]);
    expect(all(open)).toEqual([
      'j.export.html.HtmlReportGenerator>j.export.html.graph.GraphDataBuilderKt',
      'j.export.html.HtmlReportGenerator>j.export.table.MetricText',
      'j.export.html.graph.GraphDataBuilderKt>j.export.table.MetricText'
    ]);
  });

  it('hides the line between two sub-packages of one unfolded package, not between two packages of different parents', () => {
    const open = ['j.export'];
    expect(internal(open)).toEqual(['j.export.html>j.export.table']);
  });

  it('keeps the lines of the level: it is not an unfolded package', () => {
    expect(internal([], 'j.export')).toEqual([]);
    expect(all([], 'j.export')).toEqual(['j.export.html>j.export.table']);
  });
});

// ---- what is outside the picture ---------------------------------------------------------------------------------------

describe('dependencies that cannot be drawn', () => {
  const w = world(
    { app: ['Main', 'Hidden'], 'app.p': ['p1'], lib: ['L'] },
    [['app.p.p1', 'lib.L'], ['lib.L', 'app.p.p1'], ['app.Main', 'app.p.p1'], ['app.Hidden', 'app.p.p1'], ['app.p.p1', 'app.Hidden']]
  );

  it('are those to and from a package outside the level', () => {
    const lines = counted(picture(w, 'app', ['app.p'], (cls) => cls !== 'app.Hidden'));
    expect(Object.keys(lines).some((k) => k.includes('lib'))).toBe(false);
  });

  it('are those of a class of the level that is not drawn, in both directions', () => {
    const lines = counted(picture(w, 'app', [], (cls) => cls !== 'app.Hidden'));
    expect(lines).toEqual({ 'app.Main>app.p': 1 });
  });

  it('are drawn once the class is drawn', () => {
    expect(counted(picture(w, 'app', []))).toEqual({ 'app.Main>app.p': 1, 'app.Hidden>app.p': 1, 'app.p>app.Hidden': 1 });
  });
});

// ---- every combination of unfolded and folded packages -----------------------------------------------------------------

describe('the consistency check: every set of unfolded packages draws every dependency once', () => {
  const classesOf = {
    app: ['Main', 'Hidden'], 'app.a': ['X', 'Y'], 'app.a.sub': ['Q'], 'app.a.sub.deep': ['R'],
    'app.b': ['Z'], 'app.b.kid': ['K'], 'app.c': ['V'], 'app.d': [], 'app.d.e': ['E'], lib: ['L']
  };
  const units: Unit[] = [
    ['app.a.X', 'app.b.Z'], ['app.a.Y', 'app.b.Z'], ['app.a.X', 'app.b.kid.K'], ['app.a.sub.Q', 'app.b.Z'], ['app.a.sub.deep.R', 'app.b.kid.K'],
    ['app.b.kid.K', 'app.a.sub.deep.R'], ['app.b.Z', 'app.a.X'], ['app.a.X', 'app.a.sub.Q'], ['app.a.sub.Q', 'app.a.X'],
    ['app.a.X', 'app.a.sub.deep.R'], ['app.a.sub.deep.R', 'app.a.Y'], ['app.a.sub.Q', 'app.a.sub.deep.R'], ['app.a.sub.deep.R', 'app.a.sub.Q'],
    ['app.c.V', 'app.a.sub.Q'], ['app.a.Y', 'app.c.V'], ['app.c.V', 'app.d.e.E'], ['app.d.e.E', 'app.b.kid.K'], ['app.b.kid.K', 'app.b.Z'],
    ['app.b.Z', 'app.b.kid.K'], ['app.Main', 'app.a.sub.deep.R'], ['app.Main', 'app.d.e.E'], ['app.d.e.E', 'app.Main'],
    ['app.a.sub.deep.R', 'app.Main'], ['app.Hidden', 'app.a.X'], ['app.b.Z', 'app.Hidden'], ['app.a.X', 'lib.L'], ['lib.L', 'app.b.kid.K'],
    ['app.Main', 'app.c.V'], ['app.c.V', 'app.Main']
  ] as Unit[];
  const w = world(classesOf, units);
  const level = 'app';
  const unfoldable = ['app.a', 'app.a.sub', 'app.a.sub.deep', 'app.b', 'app.b.kid', 'app.c', 'app.d', 'app.d.e'];

  /** The package a node sits directly in: the package of a class, the parent of a box. */
  const containerOf = (end: { id: string; pkg: string; box: boolean }) => (end.box ? end.pkg.slice(0, end.pkg.lastIndexOf('.')) : end.pkg);

  /** The oracle: what stands for a class, from the list of unfolded packages alone. */
  function stands(cls: string, open: Set<string>, drawn: (c: string) => boolean): { id: string; pkg: string; box: boolean } | undefined {
    const pkg = w.packageOf(cls);
    if (pkg !== level && !pkg.startsWith(`${level}.`)) return undefined;
    const path = pkg === level ? [] : pkg.slice(level.length + 1).split('.').map((_, i, all) => `${level}.${all.slice(0, i + 1).join('.')}`);
    for (const p of path) if (!open.has(p)) return { id: p, pkg: p, box: true };
    return drawn(cls) ? { id: cls, pkg, box: false } : undefined;
  }

  const drawnVariants: [string, (c: string) => boolean][] = [['all drawn', () => true], ['Hidden not drawn', (c) => c !== 'app.Hidden']];
  for (const [name, drawn] of drawnVariants) {
    it(`holds for all ${2 ** unfoldable.length} sets of unfolded packages, ${name}`, () => {
      for (let mask = 0; mask < 2 ** unfoldable.length; mask++) {
        const open = new Set(unfoldable.filter((_, i) => (mask >> i) & 1));
        const elements = picture(w, level, [...open], drawn);
        const where = `unfolded: ${[...open].join(', ') || 'none'}`;

        // expected from the list of dependencies
        const expected: Record<string, number> = {};
        const inside: Record<string, boolean> = {};
        units.forEach(([a, b]) => {
          if (w.packageOf(a) === w.packageOf(b)) return;
          const [from, to] = [stands(a, open, drawn), stands(b, open, drawn)];
          if (!from || !to || from.id === to.id) return;
          expected[`${from.id}>${to.id}`] = (expected[`${from.id}>${to.id}`] ?? 0) + 1;
          // an internal line joins two siblings: both sit directly in the same package, and that is not the level
          inside[`${from.id}>${to.id}`] = containerOf(from) === containerOf(to) && containerOf(from) !== level;
        });

        expect(counted(elements), where).toEqual(expected);

        const lines = elements.filter((e) => e.group === 'edges');
        const ids = lines.map((e) => e.data.id);
        expect(new Set(ids).size, `${where}: one line per id`).toBe(ids.length);
        const nodeIds = new Set(elements.filter((e) => e.group === 'nodes').map((e) => e.data.id));
        lines.forEach((e) => {
          expect(nodeIds.has(e.data.source), `${where}: ${e.data.id} starts at a node`).toBe(true);
          expect(nodeIds.has(e.data.target), `${where}: ${e.data.id} ends at a node`).toBe(true);
          expect(String(e.classes).includes('internal'), `${where}: ${e.data.id} inside`).toBe(inside[`${e.data.source}>${e.data.target}`]);
        });
        // no line joins a node with the box it lies in
        const parentOf = new Map(elements.filter((e) => e.group === 'nodes').map((e) => [e.data.id, e.data.parent]));
        lines.forEach((e) => {
          expect(parentOf.get(e.data.source), `${where}: ${e.data.id}`).not.toBe(e.data.target);
          expect(parentOf.get(e.data.target), `${where}: ${e.data.id}`).not.toBe(e.data.source);
        });
      }
    });
  }

  it('draws the same lines when nothing is unfolded as the table of package pairs says', () => {
    const folded = counted(drawnLines(w.nodes, w.pairs, level, new Map([[level, w.shard(level)]])));
    expect(folded['app.a>app.b']).toBe(w.pairs.filter((p) => String(p.from).startsWith('app.a') && String(p.to).startsWith('app.b')).reduce((s, p) => s + Number(p.classes), 0));
  });
});
