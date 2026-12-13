import type { Row } from './data/loader';
import { limitOf } from './limits';

/** How a metric is spread: counts are skewed (log axis by default), ratios run from 0 to 1, other values are plain numbers. */
export type Scale = 'count' | 'ratio' | 'value';

/** [higherIsBetter]: a high value is the good end (TCC), so a colour scale runs the other way round. */
export interface Metric { key: string; group: string; scale: Scale; higherIsBetter?: boolean }

export const GROUPS = ['Size', 'Coupling', 'Complexity', 'Cohesion', 'Design', 'Structure', 'Violations'];

/** The package metrics a scatter plot can show, grouped as the Columns menu of the package table groups them; the names come from `labels.ts`. */
export const METRICS: Metric[] = [
  { key: 'totalInstructions', group: 'Size', scale: 'count' },
  { key: 'avgInstructions', group: 'Size', scale: 'count' },
  { key: 'maxInstructions', group: 'Size', scale: 'count' },
  { key: 'classes', group: 'Size', scale: 'count' },
  { key: 'ca', group: 'Coupling', scale: 'count' },
  { key: 'ce', group: 'Coupling', scale: 'count' },
  { key: 'coupling', group: 'Coupling', scale: 'count' },
  { key: 'instability', group: 'Coupling', scale: 'ratio' },
  { key: 'internalCoupling', group: 'Coupling', scale: 'count' },
  { key: 'avgWmc', group: 'Complexity', scale: 'value' },
  { key: 'maxWmc', group: 'Complexity', scale: 'count' },
  { key: 'maxMethodCc', group: 'Complexity', scale: 'count' },
  { key: 'avgLcom4', group: 'Cohesion', scale: 'value' },
  // the relational cohesion of a package is no ratio of 0 to 1: it goes above 1
  { key: 'relationalCohesion', group: 'Cohesion', scale: 'value' },
  { key: 'abstractness', group: 'Design', scale: 'ratio' },
  { key: 'distance', group: 'Design', scale: 'ratio' },
  { key: 'dataClassShare', group: 'Design', scale: 'ratio' },
  { key: 'violations', group: 'Violations', scale: 'count' },
  { key: 'cycles', group: 'Structure', scale: 'count' }
];

export const NONE = 'none';

export interface Choice { x: string; y: string; size: string; colour: string }
export type Preset = Choice & { id: string; label: string };

/** The questions that have an answer in a picture; picking one fills the four choices. */
export const PRESETS: Preset[] = [
  { id: 'main', label: 'Main sequence: Instability × Abstractness', x: 'instability', y: 'abstractness', size: 'classes', colour: 'distance' },
  { id: 'risk', label: 'Risk: Max WMC × Ca', x: 'maxWmc', y: 'ca', size: 'classes', colour: 'violations' },
  { id: 'size', label: 'God classes: Total Instructions × Max WMC', x: 'totalInstructions', y: 'maxWmc', size: 'classes', colour: 'maxWmc' }
];

export const scaleOf = (key: string, metrics: Metric[] = METRICS): Scale | undefined => metrics.find((m) => m.key === key)?.scale;

/** Counts start on a log axis, ratios and plain values on a linear one. */
export const defaultLog = (key: string, metrics: Metric[] = METRICS): boolean => scaleOf(key, metrics) === 'count';

/** What a scatter plot is made of: the things it draws (packages or classes), their metrics and the questions it offers. */
export interface ScatterModel {
  /** Plural noun for the help line and the notes: "packages", "classes". */
  noun: string;
  /** The key of the name of a row. */
  nameKey: string;
  metrics: Metric[];
  groups: string[];
  presets: Preset[];
  /** A value that is undefined for a row leaves the point out of the plot (counted) instead of counting as 0. */
  skipUndefined?: boolean;
  /** The limit drawn for a metric; undefined for none. */
  limitOf: (key: string, thresholds: Record<string, string> | undefined) => number | undefined;
  /** The kinds of the classes a "logic classes only" filter keeps; none means no such filter. */
  logicKinds?: string[];
}

export const packageModel: ScatterModel = { noun: 'packages', nameKey: 'package', metrics: METRICS, groups: GROUPS, presets: PRESETS, limitOf };

/** colour is NaN for a row whose colour metric is undefined: it is drawn grey, not as 0. */
export interface Point { name: string; x: number; y: number; size: number; colour: number }

const num = (row: Row, key: string) => Number(row[key]) || 0;
const defined = (row: Row, key: string) => row[key] !== null && row[key] !== undefined && row[key] !== '';

export interface PlotOptions { nameKey?: string; skipUndefined?: boolean }

/**
 * The points of the rows. A zero cannot be drawn on a log axis: those rows are counted in `hidden`, not dropped silently;
 * with `skipUndefined` a row whose X or Y is undefined is counted in `missing` the same way (an undefined size counts as 0,
 * an undefined colour as NaN). Without a colour metric the colour of every point is 0.
 */
export function plotPoints(rows: Row[], choice: Choice, logX: boolean, logY: boolean, options: PlotOptions = {}): { shown: Point[]; hidden: number; missing: number } {
  const { nameKey = 'package', skipUndefined = false } = options;
  const usable = skipUndefined ? rows.filter((r) => defined(r, choice.x) && defined(r, choice.y)) : rows;
  const all = usable.map((p) => ({
    name: String(p[nameKey]),
    x: num(p, choice.x),
    y: num(p, choice.y),
    size: num(p, choice.size),
    colour: choice.colour === NONE ? 0 : skipUndefined && !defined(p, choice.colour) ? Number.NaN : num(p, choice.colour)
  }));
  const shown = all.filter((p) => (!logX || p.x > 0) && (!logY || p.y > 0));
  return { shown, hidden: all.length - shown.length, missing: rows.length - usable.length };
}

/** The names of the `count` points furthest out: highest sum of both positions, each as a share of the scale of its axis. */
export function strongest(points: Point[], count: number, scaleX: number, scaleY: number): Set<string> {
  const reach = (p: Point) => p.x / scaleX + p.y / scaleY;
  return new Set([...points].sort((a, b) => reach(b) - reach(a)).slice(0, count).map((p) => p.name));
}

export interface Trend { slope: number; intercept: number; r2: number }

/** The least squares line through the points and how much of the spread of y it explains; none for fewer than two points or no spread in x. */
export function trend(points: Point[]): Trend | undefined {
  const n = points.length;
  if (n < 2) {
    return undefined;
  }
  const mx = points.reduce((s, p) => s + p.x, 0) / n;
  const my = points.reduce((s, p) => s + p.y, 0) / n;
  const sxx = points.reduce((s, p) => s + (p.x - mx) ** 2, 0);
  if (sxx === 0) {
    return undefined;
  }
  const sxy = points.reduce((s, p) => s + (p.x - mx) * (p.y - my), 0);
  const syy = points.reduce((s, p) => s + (p.y - my) ** 2, 0);
  const slope = sxy / sxx;
  return { slope, intercept: my - slope * mx, r2: syy === 0 ? 1 : (sxy * sxy) / (sxx * syy) };
}

/** The part of the trend line between xMin and xMax that lies inside the y range, or none. */
export function trendSegment(t: Trend, xMin: number, xMax: number, yLow: number, yHigh: number): [[number, number], [number, number]] | undefined {
  let from = xMin;
  let to = xMax;
  if (t.slope === 0) {
    if (t.intercept < yLow || t.intercept > yHigh) {
      return undefined;
    }
  } else {
    const a = (yLow - t.intercept) / t.slope;
    const b = (yHigh - t.intercept) / t.slope;
    from = Math.max(from, Math.min(a, b));
    to = Math.min(to, Math.max(a, b));
  }
  return from > to ? undefined : [[from, t.slope * from + t.intercept], [to, t.slope * to + t.intercept]];
}

/** A value as the chart shows it: whole numbers whole, others to three decimals. */
export const formatValue = (v: number): string => (Number.isNaN(v) ? 'undefined' : Number.isInteger(v) ? String(v) : String(Math.round(v * 1000) / 1000));
