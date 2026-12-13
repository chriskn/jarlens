// The overview of the hotspots, the same on the Summary and on the Hotspots page: where the lists agree and in which subsystem the entries lie.
import { candidateRows, HOTSPOTS, type HotspotKey } from './hotspots';
import { HOTSPOT_COLORS, matrixRows, subsystemCounts, type SubsystemCount } from './hotspotMap';

type List = Record<string, unknown>[];

export const CLASS_LISTS: HotspotKey[] = ['complexAndWidelyUsed', 'dominantMethod', 'broadClasses'];
export const PACKAGE_LISTS: HotspotKey[] = ['cycleHubs', 'zoneOfPain', 'mostDependent'];

// short column titles for the matrices: one or two short words that fit a narrow column
const SHORT_TITLE: Partial<Record<HotspotKey, string>> = { cycleHubs: 'Most cycles', mostDependent: 'Most dependencies', complexAndWidelyUsed: 'Widely used', dominantMethod: 'Dominant method', broadClasses: 'Broad' };
export const matrixColumns = (keys: HotspotKey[]) => keys.map((key) => {
  const title = HOTSPOTS.find((h) => h.key === key)!.title;
  return { key, title: SHORT_TITLE[key] ?? title, full: title, color: HOTSPOT_COLORS[key] };
});

/** The ranked rows of every hotspot list; the complex classes are flattened to the columns of a table. */
export function listsOf(summary: Record<string, unknown> | undefined): Record<HotspotKey, List> {
  const rows = (key: HotspotKey): List =>
    key === 'dominantMethod' || key === 'broadClasses'
      ? candidateRows((summary?.[key] ?? []) as Parameters<typeof candidateRows>[0])
      : ((summary?.[key] as List) ?? []);
  return Object.fromEntries(HOTSPOTS.map((h) => [h.key, rows(h.key)])) as Record<HotspotKey, List>;
}

/** One bar for the whole JAR: the entries of every list, summed over the subsystems. */
export function wholeJar(subsystems: SubsystemCount[], name = ''): SubsystemCount[] {
  if (subsystems.length === 0) return [];
  const counts = Object.fromEntries(HOTSPOTS.map((h) => [h.key, subsystems.reduce((sum, s) => sum + s.counts[h.key], 0)])) as SubsystemCount['counts'];
  return [{ subsystem: name, total: subsystems.reduce((sum, s) => sum + s.total, 0), counts }];
}

export function overviewOf(summary: Record<string, unknown> | undefined, root: string) {
  const lists = listsOf(summary);
  const classMatrix = matrixRows(lists, 'class', CLASS_LISTS);
  const packageMatrix = matrixRows(lists, 'package', PACKAGE_LISTS);
  // the key figures: how many places the lists name, and how many of them more than one list names
  const names = (key: string, keys: HotspotKey[]) => new Set(keys.flatMap((k) => lists[k].map((r) => String(r[key])))).size;
  return {
    lists,
    classMatrix,
    packageMatrix,
    subsystems: subsystemCounts(lists, root),
    figures: {
      packages: names('package', PACKAGE_LISTS),
      classes: names('class', CLASS_LISTS),
      methods: lists.topMethods.length,
      inSeveral: [...packageMatrix, ...classMatrix].filter((r) => r.count > 1).length
    }
  };
}
