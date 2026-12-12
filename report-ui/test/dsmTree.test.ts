import { describe, expect, it } from 'vitest';
import { aggregate, buildFlatTree, buildTree, dependenciesByCell, leavesOf, outlineName, packageOfId, rowsOfNode, startExpansion, siblingDependencies, visibleRows, type ClassDep } from '../src/dsmTree';

const pkg = (name: string) => ({ name, level: 'package', kind: '', package: '', external: false });
const cls = (name: string, p: string) => ({ name, level: 'class', kind: 'Class', package: p, external: false });

const NODES = [
  pkg('org.app'), pkg('org.app.web'), pkg('org.app.core'), pkg('lib'),
  cls('org.app.Main', 'org.app'),
  cls('org.app.web.Ctl', 'org.app.web'), cls('org.app.web.Page', 'org.app.web'),
  cls('org.app.core.Svc', 'org.app.core'), cls('org.app.core.Repo', 'org.app.core'),
  cls('lib.Util', 'lib'),
  { name: 'java.util.List', level: 'external', kind: '', package: 'java.util', external: true }
];
const DEPS: ClassDep[] = [
  { from: 'org.app.Main', to: 'org.app.web.Ctl' },
  { from: 'org.app.web.Ctl', to: 'org.app.core.Svc' },
  { from: 'org.app.web.Page', to: 'org.app.core.Svc' },
  { from: 'org.app.core.Svc', to: 'org.app.core.Repo' },
  { from: 'org.app.core.Repo', to: 'lib.Util' },
  { from: 'org.app.core.Svc', to: 'lib.Util' }
];
const none = () => '';

describe('buildTree', () => {
  const tree = buildTree(NODES);

  it('nests a package under the package with the longest shorter name', () => {
    expect(tree.roots).toEqual(['lib', 'org.app']);
    expect(tree.nodes.get('org.app.web')!.parent).toBe('org.app');
    expect(tree.nodes.get('org.app')!.children).toEqual(['org.app.core', 'org.app.web', 'org.app.Main']);
  });

  it('counts the classes under a node and leaves out external classes', () => {
    expect(tree.nodes.get('org.app')!.size).toBe(5);
    expect(tree.nodes.has('java.util.List')).toBe(false);
  });

  it('does not treat a shared name prefix as a parent', () => {
    const t = buildTree([pkg('org.app'), pkg('org.apple')]);
    expect(t.roots).toEqual(['org.app', 'org.apple']);
  });

  it('restricts to packages, or to classes with their packages', () => {
    expect([...buildTree(NODES, { packages: ['org.app.web'] }).nodes.keys()]).toEqual(['org.app.web', 'org.app.web.Ctl', 'org.app.web.Page']);
    const only = buildTree(NODES, { classes: ['org.app.core.Svc', 'org.app.core.Repo'] });
    expect([...only.nodes.keys()]).toEqual(['org.app.core', 'org.app.core.Repo', 'org.app.core.Svc']);
  });
});

describe('buildTree with the own classes of a package grouped', () => {
  const tree = buildTree(NODES, {}, { groupOwnClasses: true });

  it('keeps the own classes of a package with sub-packages in one node of their own', () => {
    expect(tree.nodes.get('org.app')!.children).toEqual(['org.app.core', 'org.app.web', 'org.app#']);
    expect(tree.nodes.get('org.app#')).toMatchObject({ level: 'package', parent: 'org.app', children: ['org.app.Main'], size: 1 });
    expect(tree.nodes.get('org.app.Main')!.parent).toBe('org.app#');
  });

  it('leaves a package without sub-packages alone and counts every class once', () => {
    expect(tree.nodes.get('org.app.web')!.children).toEqual(['org.app.web.Ctl', 'org.app.web.Page']);
    expect(tree.nodes.has('org.app.web#')).toBe(false);
    expect(tree.nodes.get('org.app')!.size).toBe(5);
    expect(leavesOf(tree, 'org.app#')).toEqual(['org.app.Main']);
  });

  it('knows the package of such a node', () => {
    expect(packageOfId('org.app#')).toBe('org.app');
    expect(packageOfId('org.app')).toBe('org.app');
  });
});

describe('outlineName', () => {
  const tree = buildTree([...NODES, pkg('org.app.model.internal'), cls('org.app.model.internal.Dto', 'org.app.model.internal')], {}, { groupOwnClasses: true });

  it('names a node relative to its parent, so a skipped package level stays visible', () => {
    expect(outlineName(tree, 'org.app.model.internal')).toBe('model.internal');
    expect(outlineName(tree, 'org.app.web')).toBe('web');
    expect(outlineName(tree, 'org.app.web.Ctl')).toBe('Ctl');
    expect(outlineName(tree, 'org.app.model.internal.Dto')).toBe('Dto');
  });

  it('names a root in full and the node of own classes after its package', () => {
    expect(outlineName(tree, 'org.app')).toBe('org.app');
    expect(outlineName(tree, 'org.app#')).toBe('app (own)');
    expect(outlineName(tree, 'org.app.Main')).toBe('Main');
  });
});

describe('visibleRows and aggregate', () => {
  const tree = buildTree(NODES);
  const siblings = siblingDependencies(tree, DEPS);

  it('shows the roots when nothing is expanded, in dependency order', () => {
    expect(visibleRows(tree, new Set(), siblings, none)).toEqual(['org.app', 'lib']);
  });

  it('replaces an expanded node by its children, kept together', () => {
    const rows = visibleRows(tree, new Set(['org.app']), siblings, none);
    expect(rows).toEqual(['org.app.Main', 'org.app.web', 'org.app.core', 'lib']);
  });

  it('counts the class dependencies between the rows, none inside one row', () => {
    const rows = visibleRows(tree, new Set(['org.app']), siblings, none);
    const cells = aggregate(tree, rows, DEPS, none);
    const at = (from: string, to: string) => cells.find((c) => c.row === rows.indexOf(from) && c.col === rows.indexOf(to))?.count;
    expect(at('org.app.web', 'org.app.core')).toBe(2);
    expect(at('org.app.core', 'lib')).toBe(2);
    expect(at('org.app.Main', 'org.app.web')).toBe(1);
    expect(cells.every((c) => c.row !== c.col)).toBe(true);
  });

  it('puts every acyclic dependency on one side of the diagonal', () => {
    const rows = visibleRows(tree, new Set(['org.app']), siblings, none);
    expect(aggregate(tree, rows, DEPS, none).every((c) => c.col > c.row)).toBe(true);
  });

  it('marks cells of two rows in one tangle as cyclic, and keeps a tangle together', () => {
    const component = (id: string) => (id === 'org.app.web' || id === 'org.app.core' ? 'PKGSCC_001' : '');
    const deps = [...DEPS, { from: 'org.app.core.Repo', to: 'org.app.web.Page' }];
    const rows = visibleRows(tree, new Set(['org.app']), siblingDependencies(tree, deps), component);
    expect(Math.abs(rows.indexOf('org.app.web') - rows.indexOf('org.app.core'))).toBe(1);
    const cells = aggregate(tree, rows, deps, component);
    expect(cells.filter((c) => c.cyclic).length).toBe(2);
  });
});

describe('dependenciesByCell', () => {
  const tree = buildTree(NODES);
  const rows = ['lib', 'org.app.core', 'org.app.web'];

  it('files every class dependency under the cell of its two rows', () => {
    const byCell = dependenciesByCell(tree, rows, DEPS);
    expect(byCell.get(2 * 3 + 1)).toHaveLength(2); // web -> core: Ctl and Page depend on Svc
    expect(byCell.get(1 * 3 + 0)).toHaveLength(2); // core -> lib
  });

  it('has the same cells as aggregate, with the same counts', () => {
    const byCell = dependenciesByCell(tree, rows, DEPS);
    for (const cell of aggregate(tree, rows, DEPS, none)) {
      expect(byCell.get(cell.row * rows.length + cell.col)).toHaveLength(cell.count);
    }
    expect(byCell.size).toBe(aggregate(tree, rows, DEPS, none).length);
  });
});

describe('rowsOfNode', () => {
  const tree = buildTree(NODES, {}, { groupOwnClasses: true });
  const rows = visibleRows(tree, new Set(['org.app']), new Map(), none); // org.app.core, org.app.web, org.app#, lib

  it('marks the row itself', () => {
    expect(rowsOfNode(tree, rows, 'org.app.web').map((i) => rows[i])).toEqual(['org.app.web']);
  });

  it('marks every row under an opened package', () => {
    expect(rowsOfNode(tree, rows, 'org.app').map((i) => rows[i]).sort()).toEqual(['org.app#', 'org.app.core', 'org.app.web']);
  });

  it('marks the row that holds a node folded into it', () => {
    expect(rowsOfNode(tree, rows, 'org.app.web.Ctl').map((i) => rows[i])).toEqual(['org.app.web']);
    expect(rowsOfNode(tree, rows, 'org.app.Main').map((i) => rows[i])).toEqual(['org.app#']);
  });

  it('marks nothing for an unknown id, and does not take a shared name prefix for a parent', () => {
    expect(rowsOfNode(tree, rows, 'nowhere')).toEqual([]);
    expect(rowsOfNode(buildTree([pkg('a'), pkg('ab')]), ['a', 'ab'], 'a')).toEqual([0]);
  });
});

describe('startExpansion', () => {
  it('opens a single root, so the matrix starts with its sub-packages and its own classes', () => {
    const tree = buildTree([pkg('a'), pkg('a.x'), pkg('a.y'), pkg('a.y.z'), cls('a.A', 'a')], {}, { groupOwnClasses: true });
    expect([...startExpansion(tree)]).toEqual(['a']);
    expect(visibleRows(tree, startExpansion(tree), new Map(), none).sort()).toEqual(['a#', 'a.x', 'a.y']);
  });

  it('leaves several roots closed: the top package level is the rows', () => {
    const tree = buildTree(NODES, {}, { groupOwnClasses: true });
    expect(startExpansion(tree).size).toBe(0);
    expect(visibleRows(tree, startExpansion(tree), new Map(), none).sort()).toEqual(['lib', 'org.app']);
  });

  it('is empty for an empty tree and for a root without children', () => {
    expect(startExpansion(buildTree([])).size).toBe(0);
    expect(startExpansion(buildTree([pkg('solo')])).size).toBe(0);
  });
});

describe('buildFlatTree', () => {
  const shown = ['org.app.web.Page', 'org.app.core.Svc', 'org.app.core.Repo', 'java.util.List', 'missing.Gone'];
  const tree = buildFlatTree(NODES, shown);

  it('makes every shown class a root and leaves out packages, external classes and unknown names', () => {
    expect(tree.roots).toEqual(['org.app.core.Repo', 'org.app.core.Svc', 'org.app.web.Page']);
    expect([...tree.nodes.keys()].sort()).toEqual([...tree.roots].sort());
    expect(tree.nodes.get('org.app.core.Svc')).toEqual({ id: 'org.app.core.Svc', level: 'class', parent: null, children: [], size: 1 });
  });

  it('counts only the dependencies between two shown classes', () => {
    const rows = visibleRows(tree, new Set(), siblingDependencies(tree, DEPS), none);
    expect(rows).toHaveLength(3);
    const cells = aggregate(tree, rows, DEPS, none).map((c) => [rows[c.row], rows[c.col]]);
    expect(cells).toEqual(expect.arrayContaining([['org.app.web.Page', 'org.app.core.Svc'], ['org.app.core.Svc', 'org.app.core.Repo']]));
    expect(cells).toHaveLength(2);
  });

  it('has nothing to open', () => {
    expect(startExpansion(tree).size).toBe(0);
  });
});
