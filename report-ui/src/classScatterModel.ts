import type { Row } from './data/loader';
import { limitOf } from './limits';
import type { Metric, Preset, ScatterModel } from './scatterModel';

export const CLASS_GROUPS = ['Size', 'Coupling', 'Complexity', 'Cohesion', 'Design', 'Findings'];

/** The class metrics a scatter plot can show, grouped as the Columns menu of the class table groups them; the names come from `labels.ts`. */
export const CLASS_METRICS: Metric[] = [
  { key: 'instructions', group: 'Size', scale: 'count' },
  { key: 'methodCount', group: 'Size', scale: 'count' },
  { key: 'publicMethods', group: 'Size', scale: 'count' },
  { key: 'afferentCoupling', group: 'Coupling', scale: 'count' },
  { key: 'efferentCoupling', group: 'Coupling', scale: 'count' },
  { key: 'cbo', group: 'Coupling', scale: 'count' },
  { key: 'rfc', group: 'Coupling', scale: 'count' },
  { key: 'instability', group: 'Coupling', scale: 'ratio' },
  { key: 'internalCoupling', group: 'Coupling', scale: 'count' },
  { key: 'atfd', group: 'Coupling', scale: 'count' },
  { key: 'wmc', group: 'Complexity', scale: 'count' },
  { key: 'avgMethodCc', group: 'Complexity', scale: 'value' },
  { key: 'maxMethodCc', group: 'Complexity', scale: 'count' },
  { key: 'maxLocals', group: 'Complexity', scale: 'count' },
  { key: 'maxParams', group: 'Complexity', scale: 'count' },
  { key: 'lcom4', group: 'Cohesion', scale: 'count' },
  { key: 'tcc', group: 'Cohesion', scale: 'ratio', higherIsBetter: true },
  { key: 'dit', group: 'Design', scale: 'count' },
  { key: 'noc', group: 'Design', scale: 'count' },
  { key: 'accessorRatio', group: 'Design', scale: 'ratio' },
  { key: 'delegationRatio', group: 'Design', scale: 'ratio' },
  { key: 'violations', group: 'Findings', scale: 'count' },
  { key: 'cycles', group: 'Findings', scale: 'count' }
];

/**
 * The questions for classes: 1 and 2 are the review candidate rules and the tiers of the research (Iteration 29),
 * 3 the Complex and widely used list of the summary, 4 the God class rule of Lanza and Marinescu (literature, not tested by our research).
 */
export const CLASS_PRESETS: Preset[] = [
  { id: 'tier', label: 'Look first: complexity × most complex method', x: 'wmc', y: 'maxMethodCc', size: 'methodCount', colour: 'violations' },
  { id: 'dominant', label: 'Dominant method or flat dispatch: most complex method × local variables', x: 'maxMethodCc', y: 'maxLocals', size: 'methodCount', colour: 'wmc' },
  { id: 'risk', label: 'Risk: complexity × depended on by', x: 'wmc', y: 'afferentCoupling', size: 'methodCount', colour: 'violations' },
  { id: 'god', label: 'God class (Lanza and Marinescu): foreign data × complexity', x: 'atfd', y: 'wmc', size: 'methodCount', colour: 'tcc' }
];

/** Limits that are not in the thresholds of the report: ATFD of the God class rule (Lanza and Marinescu); above it a class reaches into foreign data. */
const EXTRA_LIMITS: Record<string, number> = { atfd: 5 };

/** The kinds of the classes the distributions are taken over (`distributions.logicKinds`): the classes that hold logic. */
export const LOGIC_KINDS = ['Class', 'Object', 'FileFacade', 'Abstract'];
export const isLogicClass = (row: Row): boolean => LOGIC_KINDS.includes(String(row.kind));

export const classModel: ScatterModel = {
  noun: 'classes',
  nameKey: 'class',
  metrics: CLASS_METRICS,
  groups: CLASS_GROUPS,
  presets: CLASS_PRESETS,
  skipUndefined: true,
  limitOf: (key, thresholds) => limitOf(key, thresholds) ?? EXTRA_LIMITS[key],
  logicKinds: LOGIC_KINDS
};
