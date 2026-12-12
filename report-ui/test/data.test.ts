import { readdirSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { runInNewContext } from 'node:vm';
import { describe, expect, it } from 'vitest';
import { COLUMNS, REVIEW_CANDIDATE_KEYS, type FileName } from '../src/data/columns';
import { DataError, guard, loadFile, loadRows } from '../src/data/loader';

const DATA = join(dirname(fileURLToPath(import.meta.url)), '..', 'dummy', 'data');

/** Runs a data file the way the browser does and returns the window it filled. */
function load(name: string): Window {
  const sandbox = { window: {} as Record<string, unknown> };
  runInNewContext(readFileSync(join(DATA, `${name}.js`), 'utf8'), sandbox);
  return sandbox.window as unknown as Window;
}

describe('dummy data', () => {
  for (const name of Object.keys(COLUMNS) as FileName[]) {
    it(`${name} has the columns of its JSON file, on every row`, () => {
      const rows = loadRows(name, COLUMNS[name].array, load(name));
      expect(rows.length).toBeGreaterThan(0);
      for (const row of rows) {
        expect(Object.keys(row)).toEqual([...COLUMNS[name].keys]);
      }
    });
  }

  it('has a file for every column list, scoring, summary and legend, and nothing else', () => {
    const files = readdirSync(DATA).map((f) => f.replace(/\.js$/, '')).sort();
    expect(files).toEqual([...Object.keys(COLUMNS), 'scoring', 'summary', 'legend'].sort());
  });

  it('has the size of the planned project', () => {
    expect(loadRows('packages', 'packages', load('packages'))).toHaveLength(6);
    expect(loadRows('classes', 'classes', load('classes'))).toHaveLength(30);
    expect(loadRows('violations', 'violations', load('violations'))).toHaveLength(12);
    expect(loadRows('methods', 'methods', load('methods')).length).toBeGreaterThanOrEqual(90);
  });

  it('refers to known components and classes', () => {
    const win = load('cycle-components');
    const ids = loadRows('cycle-components', 'components', win).map((c) => c.id);
    const classes = new Set(loadRows('classes', 'classes', load('classes')).map((c) => c.class));
    for (const m of loadRows('cycle-members', 'members', load('cycle-members'))) {
      expect(ids).toContain(m.component);
    }
    for (const d of loadRows('class-dependencies', 'dependencies', load('class-dependencies'))) {
      expect(classes.has(d.from)).toBe(true);
      expect(classes.has(d.to)).toBe(true);
    }
  });
});

describe('loader', () => {
  it('reports a missing file', () => {
    expect(() => loadFile('violations', {} as Window)).toThrow(DataError);
    expect(guard(() => loadFile('violations', {} as Window)).error).toContain('data/violations.js');
  });

  it('reports another schema version', () => {
    const win = { JARLENS: { violations: { schemaVersion: 2, violations: [] } } } as unknown as Window;
    expect(guard(() => loadFile('violations', win)).error).toContain('schema version 2');
  });

  it('reports a missing list', () => {
    const win = { JARLENS: { violations: { schemaVersion: 1 } } } as unknown as Window;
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
      expect([...grouped].sort()).toEqual([...COLUMNS[name].keys].sort());
    });
  }

  it('uses the metric categories of the registry for the metric columns', () => {
    const names = (file: string) => legend.groups[file].map(([n]) => n);
    expect(names('classes')).toEqual(expect.arrayContaining(['Size', 'Complexity', 'Coupling', 'Cohesion', 'Inheritance']));
    expect(legend.groups.classes.find(([n]) => n === 'Complexity')![1]).toContain('wmc');
  });
});

describe('review candidates of the summary', () => {
  const summary = loadFile('summary', load('summary')) as unknown as { reviewCandidates: Record<string, unknown>[]; reviewCandidateCounts: object; listDefinitions: { reviewCandidates: object } };

  it('have the keys of summary.json on every entry, ranked from 1', () => {
    expect(summary.reviewCandidates.length).toBeGreaterThan(0);
    summary.reviewCandidates.forEach((c, i) => {
      expect(Object.keys(c)).toEqual([...REVIEW_CANDIDATE_KEYS]);
      expect(c.rank).toBe(i + 1);
    });
  });

  it('come with their counts and the definition of the list', () => {
    expect(Object.keys(summary.reviewCandidateCounts)).toEqual(['dominantMethod', 'broad', 'both', 'droppedByHotspotFilter']);
    expect(summary.listDefinitions.reviewCandidates).toHaveProperty('order');
    expect(summary.listDefinitions.reviewCandidates).toHaveProperty('filter');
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
      'topMethods', 'largestClasses', 'cycleHubs', 'zoneOfPain', 'riskHotspots', 'mostDependent', 'distributions', 'listDefinitions']) {
      expect(summary, key).toHaveProperty(key);
    }
  });

  it('has a list definition for every top list, and ranks from 1', () => {
    const defs = summary.listDefinitions as Record<string, unknown>;
    for (const list of ['topMethods', 'largestClasses', 'reviewCandidates', 'cycleHubs', 'zoneOfPain', 'riskHotspots', 'mostDependent']) {
      expect(defs[list], list).toHaveProperty('order');
      (summary[list] as { rank: number }[]).forEach((row, i) => expect(row.rank).toBe(i + 1));
    }
  });

  it('uses the dependency types of the analysis', () => {
    const win = load('class-dependencies');
    const types = new Set(loadRows('class-dependencies', 'dependencies', win).map((d) => d.type));
    for (const t of types) expect(['DEPENDENCY', 'INHERITANCE', 'ANNOTATION', 'COMPOSITION']).toContain(t);
  });
});
