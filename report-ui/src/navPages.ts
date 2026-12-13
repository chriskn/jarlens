import type { Page } from './links';

/**
 * The pages in the order of the reading: the verdict, the metrics, the structure of the dependencies, then what the
 * tool found. The navigation of the report and the shell that the HTML of every page paints before its script has
 * loaded (`scripts/shell.ts`) both read this list.
 */
export const NAV_PAGES: { page: Page; label: string }[] = [
  { page: 'index', label: 'Summary' }, { page: 'scoring', label: 'Scoring' }, { page: 'metrics', label: 'Metrics' },
  { page: 'graph', label: 'Graph' }, { page: 'tangles', label: 'Tangles' },
  { page: 'hotspots', label: 'Hotspots' }, { page: 'violations', label: 'Violations' },
  { page: 'legend', label: 'Legend' }
];
