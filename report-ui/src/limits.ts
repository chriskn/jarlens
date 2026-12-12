/** The threshold of summary.json that limits a metric key, so charts can use fixed colour steps instead of the data range. */
const LIMIT_KEYS: Record<string, string> = {
  wmc: 'weightedMethodsPerClass', maxWmc: 'weightedMethodsPerClass',
  cbo: 'couplingBetweenObjects',
  lcom4: 'lcom4', avgLcom4: 'lcom4',
  maxMethodCc: 'cyclomaticComplexity', cyclomaticComplexity: 'cyclomaticComplexity',
  instability: 'instabilityPkg'
};

/** The number of a threshold such as "<= 10"; undefined if the metric has no limit. */
export function limitOf(metric: string, thresholds: Record<string, string> | undefined): number | undefined {
  const text = thresholds?.[LIMIT_KEYS[metric] ?? ''];
  const value = text === undefined ? NaN : Number.parseFloat(text.replace(/^[<>=\s]+/, ''));
  return Number.isFinite(value) && value > 0 ? value : undefined;
}

/** The steps of a limit: fine up to half of it, within it, up to twice it, beyond. */
export function limitSteps(limit: number): { lte?: number; gt?: number; label: string }[] {
  const half = limit / 2;
  return [
    { lte: half, label: `up to ${half}` },
    { gt: half, lte: limit, label: `up to the limit ${limit}` },
    { gt: limit, lte: limit * 2, label: `over the limit, up to ${limit * 2}` },
    { gt: limit * 2, label: `over twice the limit` }
  ];
}
