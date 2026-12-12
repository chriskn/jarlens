import { describe, expect, it } from 'vitest';
import { aggregate, buildTree, dependenciesOfCell, siblingDependencies, visibleRows, type ClassDep } from '../src/dsmTree';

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

  it('lists the class dependencies behind a cell', () => {
    const rows = visibleRows(tree, new Set(['org.app']), siblings, none);
    const behind = dependenciesOfCell(tree, rows, DEPS, rows.indexOf('org.app.web'), rows.indexOf('org.app.core'));
    expect(behind.map((d) => d.from).sort()).toEqual(['org.app.web.Ctl', 'org.app.web.Page']);
  });
});
