import { describe, expect, it } from 'vitest';
import { bundledPackages, missingFromNotice, renderNotice, type Lockfile } from '../scripts/notice';

const lock: Lockfile = {
  packages: {
    '': { name: 'jarlens-report-ui' },
    'node_modules/vue': { version: '3.5.47', license: 'MIT' },
    'node_modules/@vue/shared': { version: '3.5.47', license: 'MIT' },
    'node_modules/echarts': { version: '6.1.0', license: 'Apache-2.0' },
    'node_modules/vitest': { version: '4.1.12', license: 'MIT', dev: true },
    'node_modules/fsevents': { version: '2.3.3', license: 'MIT', dev: true, optional: true },
    'node_modules/esbuild': { version: '0.25.0', license: 'MIT', devOptional: true },
    'node_modules/vite/node_modules/rollup': { version: '4.0.0', license: 'MIT', dev: true },
    'node_modules/dagre/node_modules/lodash': { version: '4.17.21', license: 'MIT' },
    'node_modules/nolicense': { version: '1.0.0' }
  }
};

describe('the packages a report bundles', () => {
  it('are the production packages of the lockfile, not the ones of the build and the tests', () => {
    const names = bundledPackages(lock).map((p) => p.name);
    expect(names).toContain('vue');
    expect(names).toContain('echarts');
    expect(names).not.toContain('vitest');
    expect(names).not.toContain('fsevents');
    expect(names).not.toContain('esbuild');
    expect(names).not.toContain('rollup');
  });

  it('keep the scope of a name and the name of a nested package, sorted without regard to case', () => {
    const names = bundledPackages(lock).map((p) => p.name);
    expect(names).toContain('@vue/shared');
    expect(names).toContain('lodash');
    expect(names).toEqual([...names].sort((a, b) => a.localeCompare(b, 'en', { sensitivity: 'base' })));
  });

  it('say so when a package has no licence in the lockfile', () => {
    expect(bundledPackages(lock).find((p) => p.name === 'nolicense')?.license).toBe('unknown');
  });

  it('are listed once, also when two versions are installed', () => {
    const two: Lockfile = { packages: { 'node_modules/a': { version: '1.0.0', license: 'MIT' }, 'node_modules/b/node_modules/a': { version: '2.0.0', license: 'MIT' } } };
    expect(bundledPackages(two).map((p) => `${p.name}@${p.version}`)).toEqual(['a@1.0.0', 'a@2.0.0']);
  });
});

describe('the NOTICE', () => {
  const packages = bundledPackages(lock);
  const text = renderNotice(packages);

  it('names every bundled package with its version and licence', () => {
    expect(text).toContain('vue 3.5.47');
    expect(text).toContain('Apache-2.0');
    expect(missingFromNotice(text, packages)).toEqual([]);
  });

  it('is found incomplete when a package is missing', () => {
    expect(missingFromNotice(text.replace('echarts', 'echart5'), packages)).toEqual(['echarts']);
  });

  it('does not name a package of the build', () => {
    expect(text).not.toContain('vitest');
  });
});
