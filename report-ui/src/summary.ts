import { count, percent } from './format';
const LEVELS = ['ok', 'low', 'medium', 'high', 'critical'] as const;

/**
 * The colour of a tangle share: the band of its health points (from scoring.js, so the thresholds of the run) spread over
 * the levels, the best band is ok and the worst critical.
 */
export function tangleLevel(input: { matched: number; bands: unknown[] } | undefined): (typeof LEVELS)[number] {
  if (!input || input.bands.length < 2) {
    return LEVELS[0];
  }
  return LEVELS[Math.min(LEVELS.length - 1, Math.round((input.matched * (LEVELS.length - 1)) / (input.bands.length - 1)))];
}

interface Distribution {
  n: number; lowN: boolean; p50: { value: number } | null; p75: { value: number } | null; p90: { value: number } | null; max: number | null;
  limit: number | null; shareAbove: number | null;
}

/** A row of the distribution table: numbers as text, a missing limit as a dash. */
export function percentileRows(entries: { name: string; d: Distribution }[]) {
  const text = (v: number | null | undefined, suffix = '') => (v === null || v === undefined ? '-' : `${v}${suffix}`);
  return entries.map(({ name, d }) => ({
    name, n: count(d.n), lowN: d.lowN, p50: text(d.p50?.value), p75: text(d.p75?.value), p90: text(d.p90?.value), max: text(d.max),
    limit: text(d.limit), shareAbove: d.shareAbove === null || d.shareAbove === undefined ? '-' : percent(d.shareAbove)
  }));
}

interface ScoredInput { matched: number; points: number; bands: { rule: string; points: number }[] }

/** The nearest band above the measured one that gives more points, or null if the value is in the best band. */
export function nextBand(input: ScoredInput): { rule: string; gain: number } | null {
  for (let i = input.matched - 1; i >= 0; i--) {
    if (input.bands[i].points > input.points) {
      return { rule: input.bands[i].rule, gain: input.bands[i].points - input.points };
    }
  }
  return null;
}

export interface Percentile { value: number; lo?: number; hi?: number }

/** A bin of a histogram: the entities with a value from [from] to [to] (no upper end for null). */
export interface Bin { from: number; to: number | null; count: number }

/** The bins with the counts of one histogram, which come in the order of the bins. */
export const withCounts = (bins: { from: number; to: number | null }[], counts: number[]): Bin[] =>
  bins.map((bin, i) => ({ ...bin, count: counts[i] ?? 0 }));

/** The range of a bin as text: `0`, `3-4`, `200+`. */
export const binRange = (bin: Bin): string => (bin.to === null ? `${bin.from}+` : bin.to === bin.from ? `${bin.from}` : `${bin.from}-${bin.to}`);

/** The label under a bin: its lowest value, so the axis reads 0, 1, 2, 3, 5, 10, ... */
export const binLabel = (bin: Bin): string => String(bin.from);

/**
 * Where the limit lies along the bins, in percent of their width, or undefined if there are no bins. The values are whole
 * numbers and "above the limit" means more than the limit, so the line stands at limit + 1, inside the bin that holds it.
 */
export function limitPosition(bins: Bin[], limit: number): number | undefined {
  if (bins.length === 0) return undefined;
  const boundary = limit + 1;
  const index = bins.findIndex((b) => b.to === null || boundary <= b.to + 1);
  if (index === -1) return undefined;
  const bin = bins[index];
  const inside = bin.to === null ? 0 : Math.max(0, boundary - bin.from) / (bin.to + 1 - bin.from);
  return (100 * (index + inside)) / bins.length;
}
