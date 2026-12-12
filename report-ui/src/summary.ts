/** The colour level of a grade of the health scores (Excellent to Poor). */
export function gradeLevel(grade: string): 'ok' | 'low' | 'medium' | 'critical' {
  switch (grade) {
    case 'Excellent': return 'ok';
    case 'Good': return 'low';
    case 'Acceptable': return 'medium';
    default: return 'critical';
  }
}

// The limits of the health points of the tangle shares (default-thresholds.yaml, jarPackageComponentPercent and
// jarClassTanglePercent); the bar takes the colour of the band the share falls in.
const TANGLE_LIMITS = { package: [10, 40, 60, 80], class: [10, 20, 35, 50] } as const;
const LEVELS = ['ok', 'low', 'medium', 'high', 'critical'] as const;

export function tangleLevel(level: 'package' | 'class', percent: number): (typeof LEVELS)[number] {
  const index = TANGLE_LIMITS[level].findIndex((limit) => percent < limit);
  return LEVELS[index === -1 ? LEVELS.length - 1 : index];
}

interface Distribution {
  n: number; lowN: boolean; p50: { value: number }; p75: { value: number }; p90: { value: number }; max: number;
  limit: number | null; shareAbove: number | null;
}

/** A row of the distribution table: numbers as text, a missing limit as a dash. */
export function percentileRows(entries: { name: string; d: Distribution }[]) {
  const text = (v: number | null | undefined, suffix = '') => (v === null || v === undefined ? '-' : `${v}${suffix}`);
  return entries.map(({ name, d }) => ({
    name, n: d.n, lowN: d.lowN, p50: text(d.p50.value), p75: text(d.p75.value), p90: text(d.p90.value), max: text(d.max),
    limit: text(d.limit), shareAbove: text(d.shareAbove, ' %')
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
