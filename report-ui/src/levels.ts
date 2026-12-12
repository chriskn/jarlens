/**
 * One colour scale for the whole report: severity, grade and the value of a metric. A level is the name of a token
 * pair (`--level-<name>` and `--level-<name>-bg`) and of the CSS class `lv-<name>` of base.css.
 */
export type Level = 'critical' | 'high' | 'medium' | 'low' | 'good' | 'ok';

const SEVERITY: Record<string, Level> = { CRITICAL: 'critical', HIGH: 'high', MEDIUM: 'medium', LOW: 'low' };
const GRADE: Record<string, Level> = { Excellent: 'ok', Good: 'good', Acceptable: 'medium', Poor: 'critical' };

/** Severity names in the order of their weight, the most severe first. */
export const SEVERITIES = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW'] as const;

export const severityLevel = (severity: string): Level => SEVERITY[severity.toUpperCase()] ?? 'low';
export const gradeLevel = (grade: string): Level => GRADE[grade] ?? 'critical';

/** The rank of a band value for sorting: 0 is the most severe or best band, so ascending shows High before Low. */
export function bandRank(value: unknown): number | undefined {
  const text = String(value ?? '');
  const severity = SEVERITIES.indexOf(text.toUpperCase() as (typeof SEVERITIES)[number]);
  if (severity >= 0) {
    return severity;
  }
  const grade = Object.keys(GRADE).indexOf(text);
  return grade >= 0 ? grade : undefined;
}
