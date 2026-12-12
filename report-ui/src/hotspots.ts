// The hotspot lists in one place: the summary shows the first rows of each, the Hotspots page every row.
// A hotspot is a package, class or method that a list puts at the top for one question; it is a pointer, not a verdict.
import type { RankedColumn } from './components/RankedTable.vue';

export type HotspotKey = 'complexAndWidelyUsed' | 'dominantMethod' | 'broadClasses' | 'cycleHubs' | 'zoneOfPain' | 'mostDependent' | 'topMethods';
export type HotspotLevel = 'Classes' | 'Packages' | 'Methods';

export interface HotspotList {
  key: HotspotKey;
  level: HotspotLevel;
  title: string;
  /** The question the list answers. */
  question: string;
  /** What the order means, when the question does not say. */
  note?: string;
  columns: RankedColumn[];
}

const col = (key: string, label: string, extra: Partial<RankedColumn> = {}): RankedColumn => ({ key, label, ...extra });
const classCol = col('class', 'Class', { link: { page: 'metrics', param: 'class' } });
const packageCol = col('package', 'Package', { link: { page: 'metrics', param: 'pkg' } });

/** In the order of the pages: classes, packages, methods. */
export const HOTSPOTS: HotspotList[] = [
  {
    key: 'complexAndWidelyUsed', level: 'Classes', title: 'Complex and widely used',
    question: 'Which classes are complex and used by many others?',
    note: 'The impact is the complexity (WMC) times (1 + Ca), so a change here reaches many classes. A class in a class tangle counts more. The factor is in How this list is made.',
    columns: [classCol, col('impact', 'Impact', { numeric: true }), col('wmc', 'Complexity', { numeric: true }), col('ca', 'Ca', { numeric: true }), col('inTangle', 'In tangle')]
  },
  {
    key: 'dominantMethod', level: 'Classes', title: 'Dominant method',
    question: 'Which classes have one tangled method?',
    note: 'One method does most of the work: complex, with many local variables, not a flat switch. The impact is the complexity of that method times (1 + Ca).',
    columns: [classCol, col('impact', 'Impact', { numeric: true }), col('topMethod', 'Most complex method'), col('topMethodCc', 'Method CC', { numeric: true }), col('wmc', 'Complexity', { numeric: true })]
  },
  {
    key: 'broadClasses', level: 'Classes', title: 'Broad classes',
    question: 'Which classes do too much?',
    note: 'Many weighted methods in many methods. Ordered by the complexity (WMC) of the class.',
    columns: [classCol, col('wmc', 'Complexity', { numeric: true }), col('ca', 'Ca', { numeric: true }), col('lcom4', 'Lack of cohesion', { numeric: true })]
  },
  {
    key: 'cycleHubs', level: 'Packages', title: 'Packages in most cycles',
    question: 'Which packages are part of the most cycles?',
    columns: [packageCol, col('cycles', 'Cycles', { numeric: true }), col('ca', 'Ca', { numeric: true }), col('ce', 'Ce', { numeric: true })]
  },
  {
    key: 'zoneOfPain', level: 'Packages', title: 'Zone of pain',
    question: 'Which packages are stable, concrete and used by many others?',
    columns: [packageCol, col('distance', 'Distance', { numeric: true }), col('ca', 'Ca', { numeric: true }), col('instability', 'Instability', { numeric: true }), col('abstractness', 'Abstractness', { numeric: true })]
  },
  {
    key: 'mostDependent', level: 'Packages', title: 'Packages with most dependencies',
    question: 'Which packages depend on the most others?',
    columns: [packageCol, col('ce', 'Ce', { numeric: true }), col('ca', 'Ca', { numeric: true }), col('cycles', 'Cycles', { numeric: true })]
  },
  {
    key: 'topMethods', level: 'Methods', title: 'Most complex methods',
    question: 'Which methods are the most complex?',
    columns: [classCol, col('name', 'Method'), col('cyclomaticComplexity', 'Complexity', { numeric: true }), col('instructions', 'Instructions', { numeric: true })]
  }
];

/** The order of the Hotspots page: the drill-down from the package to the class to the method. */
export const LEVELS: HotspotLevel[] = ['Packages', 'Classes', 'Methods'];

interface Candidate {
  rank: number; class: string; impact: number; wmc: number; ca: number; lcom4: number;
  topMethod: { name: string; cyclomaticComplexity: number } | null
}

/** The classes of the dominant method and broad lists as the flat rows of a ranked table. */
export function candidateRows(candidates: Candidate[]): Record<string, unknown>[] {
  return candidates.map((c) => ({
    rank: c.rank, class: c.class, impact: c.impact, topMethod: c.topMethod?.name ?? '', topMethodCc: c.topMethod?.cyclomaticComplexity ?? null,
    wmc: c.wmc, ca: c.ca, lcom4: c.lcom4
  }));
}

/** The lists whose rows are classes with a top method (the summary holds them as objects, not as flat rows). */
export const CANDIDATE_LISTS: HotspotKey[] = ['dominantMethod', 'broadClasses'];
