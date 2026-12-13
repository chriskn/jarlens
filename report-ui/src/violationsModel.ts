import { SEVERITIES } from './levels';
import type { LinkParams } from './links';

/** The fields of a violation row that the Violations page reads. */
export interface ViolationRow {
  type: string;
  severity: string;
  package?: string | null;
  class?: string | null;
  method?: string | null;
  [key: string]: unknown;
}

export type ViolationLevel = 'packages' | 'classes' | 'methods';
/** From coarse to fine, the order of the tabs. */
export const LEVELS: readonly ViolationLevel[] = ['packages', 'classes', 'methods'];

export const LEVEL_LABEL: Record<ViolationLevel, string> = { packages: 'Packages', classes: 'Classes', methods: 'Methods' };

export const TYPE_LABEL: Record<string, string> = {
  GOD_CLASS: 'God class', HIGH_COMPLEXITY_METHOD: 'Complex method', LOW_COHESION_CLASS: 'Low cohesion class', CIRCULAR_DEPENDENCY: 'Circular dependency',
  UNSTABLE_PACKAGE: 'Unstable package', HIGH_COUPLING_CLASS: 'Highly coupled class', HIGH_COUPLING_PACKAGE: 'Highly coupled package'
};

/** The columns each tab starts with, in this order. The place comes first, then how bad and what, then the extras of the level. */
export const COLUMN_ORDER: Record<ViolationLevel, readonly string[]> = {
  packages: ['package', 'severity', 'metric', 'value', 'threshold', 'unit', 'title', 'tangleHubs', 'id'],
  classes: ['class', 'severity', 'metric', 'value', 'threshold', 'unit', 'classKind', 'suppressed', 'id'],
  methods: ['class', 'method', 'severity', 'metric', 'value', 'threshold', 'unit', 'id']
};

export const levelOf = (row: ViolationRow): ViolationLevel => (row.method ? 'methods' : row.class ? 'classes' : 'packages');

export interface Tab { level: ViolationLevel; count: number; severities: Record<string, number> }
export interface Chip { type: string | undefined; count: number }
export interface View { level: ViolationLevel; type: string | undefined }

export function severityCounts(rows: readonly ViolationRow[]): Record<string, number> {
  const counts: Record<string, number> = Object.fromEntries(SEVERITIES.map((s) => [s, 0]));
  for (const row of rows) {
    const key = row.severity.toUpperCase();
    if (key in counts) {
      counts[key] += 1;
    }
  }
  return counts;
}

export function viewRows(rows: readonly ViolationRow[], level: ViolationLevel, type: string | undefined): ViolationRow[] {
  return rows.filter((row) => levelOf(row) === level && (type === undefined || row.type === type));
}

export function tabs(rows: readonly ViolationRow[]): Tab[] {
  return LEVELS.map((level) => {
    const own = viewRows(rows, level, undefined);
    return { level, count: own.length, severities: severityCounts(own) };
  });
}

/** The chips of a level, All first, then the types by count (the order of the summary). A level without rows has none. */
export function typeChips(rows: readonly ViolationRow[], level: ViolationLevel): Chip[] {
  const own = viewRows(rows, level, undefined);
  const counts = new Map<string, number>();
  for (const row of own) {
    counts.set(row.type, (counts.get(row.type) ?? 0) + 1);
  }
  if (counts.size === 0) {
    return [];
  }
  const types = [...counts.entries()].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]));
  return [{ type: undefined, count: own.length }, ...types.map(([type, count]) => ({ type, count }))];
}

const fits = (row: ViolationRow, params: LinkParams) =>
  (!params.pkg || row.package === params.pkg) &&
  (!params.class || row.class === params.class) &&
  (!params.method || row.method === params.method) &&
  (!params.severity || row.severity === params.severity) &&
  (!params.type || row.type === params.type);

/** The tab and chip a link opens: the first level that has a row for it, packages when nothing fits. */
export function pickView(rows: readonly ViolationRow[], params: LinkParams): View {
  const hit = LEVELS.find((level) => viewRows(rows, level, undefined).some((row) => fits(row, params)));
  if (!hit) {
    return { level: 'packages', type: undefined };
  }
  const type = params.type && typeChips(rows, hit).some((c) => c.type === params.type) ? params.type : undefined;
  return { level: hit, type };
}
