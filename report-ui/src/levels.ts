/**
 * One colour scale for the whole report: severity, grade and the value of a metric. A level is the name of a token
 * pair (`--level-<name>` and `--level-<name>-bg`) and of the CSS class `lv-<name>` of base.css.
 */
export type Level = 'critical' | 'high' | 'medium' | 'low' | 'good' | 'ok';

const SEVERITY: Record<string, Level> = { CRITICAL: 'critical', HIGH: 'high', MEDIUM: 'medium', LOW: 'low' };

/** Severity names in the order of their weight, the most severe first. */
export const SEVERITIES = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW'] as const;

/** A severity as it reads in a table, a chip or a chart: Critical, High, Medium, Low. The data keeps the upper case. */
export const severityName = (severity: string): string => severity.charAt(0).toUpperCase() + severity.slice(1).toLowerCase();

/** A text with severities in it (a rule of the thresholds) with the names in the form of [severityName]. */
export const withSeverityNames = (text: string): string => text.replace(/\b(CRITICAL|HIGH|MEDIUM|LOW)\b/g, severityName);

export const severityLevel = (severity: string): Level => SEVERITY[severity.toUpperCase()] ?? 'low';

/**
 * The level of a grade by its place among the grade bands of the run (scoring.js, best first): the best is ok, the worst
 * critical, a band in the better half good, any other medium. A grade that is no band is critical.
 */
export function gradeLevel(grade: string, bands: { label: string }[]): Level {
  const index = bands.findIndex((band) => band.label === grade);
  if (index < 0) {
    return 'critical';
  }
  if (index === 0) {
    return 'ok';
  }
  return index === bands.length - 1 ? 'critical' : index < (bands.length - 1) / 2 ? 'good' : 'medium';
}

/** The rank of a severity for sorting: 0 is the most severe, so ascending shows High before Low. */
export function bandRank(value: unknown): number | undefined {
  const text = String(value ?? '');
  const severity = SEVERITIES.indexOf(text.toUpperCase() as (typeof SEVERITIES)[number]);
  if (severity >= 0) {
    return severity;
  }
  return undefined;
}
