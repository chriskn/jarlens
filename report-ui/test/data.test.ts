import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { runInNewContext } from 'node:vm';
import { describe, expect, it } from 'vitest';
import { REVIEW_CANDIDATE_KEYS } from '../src/data/columns';
import { candidateRows, HOTSPOTS } from '../src/hotspots';
import { DEFAULT_COLUMNS } from '../src/metricsColumns';
import { columnKeys, DataError, guard, loadFile, loadManifest, loadRows, loadShardRows, shardOf } from '../src/data/loader';

// The data of the tests is the report of JarLens on its own classes, written by `./gradlew reportUiSample`.
const DATA = join(dirname(fileURLToPath(import.meta.url)), '..', 'sample', 'report', 'data');
if (!existsSync(DATA)) {
  throw new Error(`No sample data in ${DATA}: run ./gradlew reportUiSample first.`);
}

/** Runs a data file the way the browser does and returns the window it filled. */
function load(name: string): Window {
  const sandbox = { window: {} as Record<string, unknown> };
  runInNewContext(readFileSync(join(DATA, `${name}.js`), 'utf8'), sandbox);
  return sandbox.window as unknown as Window;
}

/** Every script of the sample in one window, as the browser has it after the page loaded them all. */
function loadAll(): Window {
  const sandbox = { window: {} as Record<string, unknown> };
  const walk = (dir: string, prefix: string): string[] =>
    readdirSync(join(DATA, dir)).flatMap((f) => (f.endsWith('.js') ? [`${prefix}${f.replace(/\.js$/, '')}`] : walk(join(dir, f), `${prefix}${f}/`)));
  for (const name of walk('', '')) {
    runInNewContext(readFileSync(join(DATA, `${name}.js`), 'utf8'), sandbox);
  }
  return sandbox.window as unknown as Window;
}

const TABLES: Record<string, string> = {
  violations: 'violations', packages: 'packages', classes: 'classes',
  tangles: 'tangles', 'tangle-members': 'tangleMembers', 'tangle-back-edges': 'tangleBackEdges',
  'package-dependencies': 'dependencies', nodes: 'nodes'
};

describe('sample data', () => {
  const all = loadAll();

  for (const [name, array] of Object.entries(TABLES)) {
    it(`${name}: every row has the columns of the legend, in its order`, () => {
      const rows = loadRows(name, array, all);
      const keys = columnKeys(name, all);
      for (const row of rows) {
        expect(Object.keys(row)).toEqual(keys);
      }
    });
  }

  for (const level of ['packages', 'classes', 'methods'] as const) {
    it(`${level}: every start column of the Metrics page is a column of the legend`, () => {
      const keys = new Set(columnKeys(level, all));
      expect(DEFAULT_COLUMNS[level].filter((k) => !keys.has(k))).toEqual([]);
    });
  }

  it('has the shards of the methods and the class dependencies, with the columns of the legend', () => {
    const manifest = loadManifest(all);
    expect(manifest.methods.length).toBeGreaterThan(0);
    for (const [entries, array, file] of [[manifest.methods, 'methods', 'methods'], [manifest.classDependencies, 'dependencies', 'class-dependencies']] as const) {
      const keys = columnKeys(file, all);
      for (const entry of entries) {
        let rows = 0;
        for (const key of entry.keys) {
          const part = loadRows(key, array, all);
          rows += part.length;
          part.forEach((row) => expect(Object.keys(row)).toEqual(keys));
        }
        expect(rows).toBe(entry.rows);
      }
    }
  });

  it('puts every class in the shard of its package, so the methods of a class are in one shard', async () => {
    const manifest = loadManifest(all);
    const classes = loadRows('classes', 'classes', all);
    const first = classes[0];
    const entry = shardOf(manifest.methods, String(first.package));
    if (entry) {
      const rows = await loadShardRows(entry.keys, 'methods', all);
      expect(rows.every((r) => r.package === first.package)).toBe(true);
    }
  });

  it('counts the violations of the rows: the column equals the unsuppressed rows of violations', () => {
    const violations = loadRows('violations', 'violations', all).filter((v) => !v.suppressed);
    for (const p of loadRows('packages', 'packages', all)) {
      expect(p.violations).toBe(violations.filter((v) => v.package === p.package).length);
    }
    for (const c of loadRows('classes', 'classes', all)) {
      expect(c.violations).toBe(violations.filter((v) => v.class === c.class).length);
    }
  });

  it('splits the violations of a place by severity: the four counts add up to the total', () => {
    const parts = ['violationsCritical', 'violationsHigh', 'violationsMedium', 'violationsLow'];
    for (const [file, array] of [['packages', 'packages'], ['classes', 'classes']] as const) {
      for (const row of loadRows(file, array, all)) {
        expect(parts.reduce((sum, key) => sum + Number(row[key]), 0)).toBe(row.violations);
      }
    }
  });

  it('has the files of the writer and nothing else at the top', () => {
    const files = [...new Set(readdirSync(DATA).map((f) => f.replace(/\.js$/, '')))].sort();
    expect(files).toEqual([...Object.keys(TABLES), 'class-dependencies', 'graph', 'legend', 'methods', 'scoring', 'shards', 'summary'].sort());
  });
});

describe('loader', () => {
  it('reports a missing file', () => {
    expect(() => loadFile('violations', {} as Window)).toThrow(DataError);
    expect(guard(() => loadFile('violations', {} as Window)).error).toContain('data/violations.js');
  });

  it('reports another schema version, per file', () => {
    const win = { JARLENS: { violations: { schemaVersion: 4, violations: [] }, packages: { schemaVersion: 3, packages: [] } } } as unknown as Window;
    expect(guard(() => loadFile('violations', win)).error).toContain('schema version 4, this report reads version 3');
    expect(guard(() => loadFile('packages', win)).error).toContain('schema version 3, this report reads version 2');
  });

  it('reads the version the writer gives each file: 4 for summary, 3 for violations, 2 for the others', () => {
    const win = { JARLENS: { violations: { schemaVersion: 3 }, summary: { schemaVersion: 4 }, legend: { schemaVersion: 2 } } } as unknown as Window;
    for (const name of ['violations', 'summary', 'legend']) {
      expect(guard(() => loadFile(name, win)).error).toBeUndefined();
    }
  });

  it('reports a missing list', () => {
    const win = { JARLENS: { violations: { schemaVersion: 3 } } } as unknown as Window;
    expect(guard(() => loadRows('violations', 'violations', win)).error).toContain('"violations"');
  });

  it('does not swallow other errors', () => {
    expect(() => guard(() => { throw new TypeError('bug'); })).toThrow(TypeError);
  });
});

describe('column groups of the legend', () => {
  const legend = loadFile('legend', load('legend')) as unknown as { groups: Record<string, [string, string[]][]> };

  for (const name of ['violations', 'packages', 'classes', 'methods'] as const) {
    it(`${name}: every column is in exactly one group`, () => {
      const grouped = legend.groups[name].flatMap(([, keys]) => keys);
      // the violations columns are in no group: the page puts them into the group Violations
      const keys = columnKeys(name, load('legend')).filter((k) => !k.startsWith('violations'));
      expect([...grouped].sort()).toEqual([...keys].sort());
    });
  }

  it('uses the metric categories of the registry for the metric columns', () => {
    const names = (file: string) => legend.groups[file].map(([n]) => n);
    expect(names('classes')).toEqual(expect.arrayContaining(['Size', 'Complexity', 'Coupling', 'Cohesion', 'Inheritance']));
    expect(legend.groups.classes.find(([n]) => n === 'Complexity')![1]).toContain('wmc');
  });
});

describe('the class lists of the summary', () => {
  const summary = loadFile('summary', load('summary')) as unknown as Record<'dominantMethod' | 'broadClasses', Record<string, unknown>[]> & { reviewCandidateCounts: object; listDefinitions: Record<string, object> };

  for (const key of ['dominantMethod', 'broadClasses'] as const) {
    it(`${key} has the keys of summary.json on every entry, ranked from 1, and a definition`, () => {
      expect(summary[key].length).toBeGreaterThan(0);
      summary[key].forEach((c, i) => {
        expect(Object.keys(c)).toEqual([...REVIEW_CANDIDATE_KEYS]);
        expect(c.rank).toBe(i + 1);
      });
      expect(summary.listDefinitions[key]).toHaveProperty('order');
      expect(summary.listDefinitions[key]).toHaveProperty('filter');
    });
  }

  it('come with their counts before the cut', () => {
    expect(Object.keys(summary.reviewCandidateCounts)).toEqual(['dominantMethod', 'broadClasses', 'droppedAsFlatSwitch']);
  });
});

describe('scoring', () => {
  type Input = { id: string; value: number; points: number; maxPoints: number; matched: number; bands: { rule: string; points: number }[] };
  type Component = { id: string; score: number; grade: string; maxPoints: number; inputs: Input[] };
  const scoring = loadFile('scoring', load('scoring')) as unknown as {
    overall: { score: number; grade: string }; gradeBands: { rule: string; label: string }[]; components: Component[];
  };
  const summary = loadFile('summary', load('summary')) as unknown as { health: Record<string, number> };

  it('has the four health scores of the registry, each worth at most 100 points', () => {
    expect(scoring.components.map((c) => c.id)).toEqual(['couplingHealth', 'complexityHealth', 'cohesionHealth', 'designQualityHealth']);
    for (const c of scoring.components) expect(c.maxPoints).toBe(100);
  });

  it('adds up: a score is the sum of its points, the overall score is their rounded average', () => {
    for (const c of scoring.components) {
      expect(c.score).toBe(c.inputs.reduce((sum, i) => sum + i.points, 0));
    }
    expect(scoring.overall.score).toBe(Math.round(scoring.components.reduce((s, c) => s + c.score, 0) / 4));
  });

  it('points are those of the matched band, never above the best band', () => {
    for (const i of scoring.components.flatMap((c) => c.inputs)) {
      expect(i.bands[i.matched].points).toBe(i.points);
      expect(i.points).toBeLessThanOrEqual(i.maxPoints);
      expect(i.maxPoints).toBe(Math.max(...i.bands.map((b) => b.points)));
    }
  });

  it('agrees with the health of the summary and names a grade for every score', () => {
    expect(summary.health.overallHealth).toBe(scoring.overall.score);
    for (const c of scoring.components) expect(summary.health[c.id]).toBe(c.score);
    const labels = scoring.gradeBands.map((g) => g.label);
    expect(labels).toEqual(['Excellent', 'Good', 'Acceptable', 'Poor']);
    expect(labels).toContain(scoring.overall.grade);
  });
});

describe('summary of the index', () => {
  const summary = loadFile('summary', load('summary')) as unknown as Record<string, unknown>;

  it('has every section of summary.json the pages read', () => {
    for (const key of ['provenance', 'thresholds', 'size', 'health', 'judgmentInputs', 'violationsByType', 'violationsBySeverity', 'classesByKind',
      'topMethods', 'cycleHubs', 'zoneOfPain', 'complexAndWidelyUsed', 'mostDependent', 'distributions', 'listDefinitions']) {
      expect(summary, key).toHaveProperty(key);
    }
  });

  it('has a list definition for every top list, and ranks from 1', () => {
    const defs = summary.listDefinitions as Record<string, unknown>;
    for (const list of ['topMethods', 'dominantMethod', 'broadClasses', 'cycleHubs', 'zoneOfPain', 'complexAndWidelyUsed', 'mostDependent']) {
      expect(defs[list], list).toHaveProperty('order');
      (summary[list] as { rank: number }[]).forEach((row, i) => expect(row.rank).toBe(i + 1));
    }
  });

  it('has rows for every column of every hotspot list, and a definition', () => {
    const defs = summary.listDefinitions as Record<string, unknown>;
    for (const list of HOTSPOTS) {
      const raw = summary[list.key] as Record<string, unknown>[];
      const rows = list.key === 'dominantMethod' || list.key === 'broadClasses' ? candidateRows(raw as never) : raw;
      expect(defs[list.key], list.key).toHaveProperty('filter');
      expect(rows.length, list.key).toBeGreaterThan(0);
      for (const column of list.columns) {
        expect(rows[0], `${list.key}.${column.key}`).toHaveProperty(column.key);
      }
    }
  });

  // the key name is the method name of the list Most complex methods, shown as Method, no column of the model
  it('names the columns of every hotspot list as the model does, wherever the legend knows the key', () => {
    const legend = loadFile('legend', loadAll()) as unknown as { files: { columns: { key: string; label?: string }[] }[] };
    const names = new Map(legend.files.flatMap((f) => f.columns).filter((c) => c.label).map((c) => [c.key, c.label]));
    for (const list of HOTSPOTS) {
      for (const column of list.columns.filter((c) => c.key !== 'name' && names.has(c.key))) {
        expect(column.label, `${list.key}.${column.key}`).toBe(names.get(column.key));
      }
    }
  });

  it('uses the dependency types of the analysis', () => {
    const manifest = loadManifest(load('shards'));
    const win = loadAll();
    const types = new Set(manifest.classDependencies.flatMap((e) => e.keys).flatMap((k) => loadRows(k, 'dependencies', win)).map((d) => d.type));
    for (const t of types) expect(['DEPENDENCY', 'INHERITANCE', 'ANNOTATION', 'COMPOSITION']).toContain(t);
  });
});

describe('shards', () => {
  const manifest = { schemaVersion: 2, methods: [{ package: 'a', rows: 2, keys: ['methods/0', 'methods/0-1'] }], classDependencies: [], graph: [] };

  it('finds the entry of a package', () => {
    const win = { JARLENS: { shards: manifest } } as unknown as Window;
    expect(shardOf(loadManifest(win).methods, 'a')?.keys).toEqual(['methods/0', 'methods/0-1']);
    expect(shardOf(loadManifest(win).methods, 'b')).toBeUndefined();
  });

  /** A document whose scripts "load" the way the browser would: the file runs and sets its data, or fails. */
  function fakeDocument(win: { JARLENS: Record<string, unknown> }, files: Record<string, unknown>) {
    const added: string[] = [];
    const doc = {
      createElement: () => ({ src: '', onload: () => undefined, onerror: () => undefined }),
      head: {
        appendChild(script: { src: string; onload: () => void; onerror: () => void }) {
          const key = script.src.replace(/^data\//, '').replace(/\.js$/, '');
          added.push(key);
          if (key in files) {
            win.JARLENS[key] = files[key];
            script.onload();
          } else {
            script.onerror();
          }
        }
      }
    } as unknown as Document;
    return { doc, added };
  }

  it('loads the rows of the shards of a package, once', async () => {
    const win = { JARLENS: {} as Record<string, unknown> };
    const { doc, added } = fakeDocument(win, {
      'methods/0': { schemaVersion: 2, methods: [{ method: 'a' }] },
      'methods/0-1': { schemaVersion: 2, methods: [{ method: 'b' }] }
    });
    const source = win as unknown as Window;

    expect(await loadShardRows(['methods/0', 'methods/0-1'], 'methods', source, doc)).toEqual([{ method: 'a' }, { method: 'b' }]);
    await loadShardRows(['methods/0'], 'methods', source, doc);
    expect(added).toEqual(['methods/0', 'methods/0-1']);
  });

  it('names a shard that did not load, and a shard without its list', async () => {
    const win = { JARLENS: {} as Record<string, unknown> };
    const { doc } = fakeDocument(win, { 'methods/1': { schemaVersion: 2 } });
    const source = win as unknown as Window;

    await expect(loadShardRows(['methods/9'], 'methods', source, doc)).rejects.toThrow('data/methods/9.js was not found');
    await expect(loadShardRows(['methods/1'], 'methods', source, doc)).rejects.toThrow('has no list "methods"');
  });
});
