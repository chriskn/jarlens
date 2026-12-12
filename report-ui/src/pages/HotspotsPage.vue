<script setup lang="ts">
import type { ColDef } from 'ag-grid-community';
import DataGrid, { type ColumnGroup } from '../components/DataGrid.vue';
import Layout from '../components/Layout.vue';
import { guard, loadFile, loadRows, type Row } from '../data/loader';
import { columnsFor } from '../grid';
import { CANDIDATE_LISTS, HOTSPOTS, LEVELS, type HotspotKey, type HotspotList } from '../hotspots';
import { link } from '../links';
import { COUNT_LABELS } from '../reviewLabels';

interface ReviewCandidate {
  rank: number; class: string; package: string; kind: string; reasons: string[];
  topMethod: { name: string; cyclomaticComplexity: number; firstLine: number; maxLocals: number } | null;
  ca: number; cbo: number; lcom4: number; frameworkInstantiated: string[]; impact: number; wmc: number;
}
interface Summary {
  thresholds: Record<string, string>;
  provenance: { top: number };
  dominantMethod: ReviewCandidate[];
  broadClasses: ReviewCandidate[];
  reviewCandidateCounts: Record<string, number>;
  listDefinitions: Record<string, { order: string; filter: string }>;
  [list: string]: unknown;
}

// The violations of a class or package (total and per severity) are columns of classes.js and packages.js: every list joins to them by the name.
const SEVERITY_KEYS = ['violationsCritical', 'violationsHigh', 'violationsMedium', 'violationsLow'] as const;
const FINDING_KEYS = ['violations', ...SEVERITY_KEYS];
const byName = (name: string, array: string, key: string) => new Map(loadRows(name, array).map((r) => [String(r[key]), r]));
const loaded = guard(() => ({
  summary: loadFile('summary') as unknown as Summary,
  classes: byName('classes', 'classes', 'class'),
  packages: byName('packages', 'packages', 'package')
}));
const summary = loaded.value?.summary;

// The explanation uses the limits of this run, not fixed numbers.
const t = (id: string) => summary?.thresholds[id] ?? '?';
const top = summary?.provenance.top ?? '?';

// The counts before a list is cut: the classes that qualify, and those the flat switch filter dropped.
const COUNT_KEYS: Partial<Record<HotspotKey, string[]>> = { dominantMethod: ['dominantMethod', 'droppedAsFlatSwitch'], broadClasses: ['broad'] };
const countsOf = (key: HotspotKey): [string, number][] => (COUNT_KEYS[key] ?? []).map((name) => [name, summary?.reviewCandidateCounts[name] ?? 0]);

const findings = (place: Row | undefined) =>
  Object.fromEntries(FINDING_KEYS.map((k) => [k, Number(place?.[k] ?? 0)]));

// One flat row per complex class: the top method becomes columns, the lists become text.
function candidateGridRows(key: HotspotKey): Row[] {
  return ((summary?.[key as "dominantMethod" | "broadClasses"] ?? []) as ReviewCandidate[]).map((c) => ({
    package: c.package, class: c.class, topMethod: c.topMethod?.name ?? '',
    ...findings(loaded.value?.classes.get(c.class)),
    impact: c.impact, reasons: c.reasons.join('; '),
    rank: c.rank, kind: c.kind, topMethodCc: c.topMethod?.cyclomaticComplexity ?? null, topMethodLine: c.topMethod?.firstLine ?? null,
    wmc: c.wmc, ca: c.ca, cbo: c.cbo, lcom4: c.lcom4, frameworkInstantiated: c.frameworkInstantiated.join('; ')
  }));
}

interface ListGrid { rows: Row[]; columns: ColDef[]; groups?: ColumnGroup[]; pageSize: number }

const COMMON = {
  legendKeys: { ca: 'afferentCoupling', ce: 'efferentCoupling' },
  links: { class: { page: 'metrics', param: 'class' }, package: { page: 'metrics', param: 'pkg' } }
} as const;

/** The complex classes: the columns of the old page, in the order of the rows. */
function candidateGrid(key: HotspotKey): ListGrid {
  const rows = candidateGridRows(key);
  const keys = ['rank', 'package', 'class', 'topMethod', ...FINDING_KEYS, 'impact', 'reasons', 'kind', 'topMethodCc', 'topMethodLine', 'wmc', 'ca', 'cbo', 'lcom4', 'frameworkInstantiated'];
  const columns = columnsFor(keys, rows, {
    ...COMMON,
    file: 'classes',
    labels: { topMethod: 'Most complex method' },
    describe: {
      topMethod: 'The method of the class with the highest cyclomatic complexity',
      impact: 'Complexity of the top method, weighted by the number of classes that use the class: the order of the dominant candidates',
      reasons: 'The values that put the class on the list',
      rank: 'Place in the list',
      topMethodCc: 'Cyclomatic complexity of the top method',
      topMethodLine: 'First line of the top method'
    },
    hide: ['package', 'kind', 'topMethodCc', 'topMethodLine', 'wmc', 'ca', 'cbo', 'lcom4', 'frameworkInstantiated', 'violationsMedium', 'violationsLow', 'reasons'],
    counts: Object.fromEntries(FINDING_KEYS.map((k) => [k, (r: Row) => link('violations', { class: String(r.class) })]))
  });
  return { rows, columns, groups: [['Findings', FINDING_KEYS]], pageSize: 10 };
}

/** A ranked list as a table of the same kind as the tables of Metrics: the rank, the columns of the list and the findings of the place. */
function rankedGrid(h: HotspotList): ListGrid {
  const place = h.level === 'Classes' ? loaded.value?.classes : h.level === 'Packages' ? loaded.value?.packages : undefined;
  const nameKey = h.level === 'Classes' ? 'class' : 'package';
  const list = (summary?.[h.key] ?? []) as Row[];
  const rows = list.map((r) => (place ? { ...r, ...findings(place.get(String(r[nameKey]))) } : r));
  // the total of the violations follows the name, so it is in view; the severities come last
  const [name, ...rest] = h.columns.map((c) => c.key);
  const keys = ['rank', name, ...(place ? ['violations'] : []), ...rest, ...(place ? SEVERITY_KEYS : [])];
  const columns = columnsFor(keys, rows, {
    ...COMMON,
    file: h.level === 'Classes' ? 'classes' : h.level === 'Packages' ? 'packages' : undefined,
    labels: Object.fromEntries(h.columns.map((c) => [c.key, c.label])),
    describe: { rank: 'Place in the list', impact: 'The order of the list' },
    hide: place ? ['violationsMedium', 'violationsLow'] : [],
    counts: place ? Object.fromEntries(FINDING_KEYS.map((k) => [k, (r: Row) => link('violations', h.level === 'Classes' ? { class: String(r.class) } : { pkg: String(r.package) })])) : undefined
  });
  return { rows, columns, groups: place ? [['Findings', FINDING_KEYS]] : undefined, pageSize: 10 };
}

const grids: Record<HotspotKey, ListGrid> = Object.fromEntries(
  HOTSPOTS.map((h) => [h.key, CANDIDATE_LISTS.includes(h.key) ? candidateGrid(h.key) : rankedGrid(h)])
) as Record<HotspotKey, ListGrid>;
</script>


<template>
  <Layout page="hotspots" title="Hotspots" :error="loaded.error" wide>
    <template v-if="summary" #help>
      <h2>What this page shows</h2>
      <p>Hotspots are the packages, classes and methods to read first. Each list answers one question and ranks within this JAR: the top of a list is the most extreme place for that question, not a place that is broken. A hotspot is a pointer, not a verdict.</p>
      <h2>Difference to Violations</h2>
      <p>A violation is one value over its limit and has a severity. A hotspot list ranks by a value or a combination of values and has no limit. Many hotspots also have violations; the Findings columns show how many.</p>
      <h2>Impact</h2>
      <p>Impact is complexity times (1 + Ca), the number of classes that use the class: the more classes use a complex class, the further a change reaches. Complex and widely used takes the complexity (WMC) of the class, Dominant method the complexity of its most complex method.</p>
      <h2>The three lists of classes</h2>
      <ul>
        <li><strong>Complex and widely used:</strong> the class is complex and many classes use it. It looks at the class from outside.</li>
        <li><strong>Dominant method:</strong> one method does most of the work. Its cyclomatic complexity is {{ t('reviewCandidates.maxMethodCc') }} and it passes the flat switch filter. Ordered by impact.</li>
        <li><strong>Broad classes:</strong> the class does too much. Its weighted methods per class (WMC) are {{ t('reviewCandidates.wmc') }} and it has {{ t('reviewCandidates.methodCount') }} methods. Ordered by WMC.</li>
      </ul>
      <p>A class can be in several lists; the Summary shows it in the matrix as one dot per list, and the columns Hotspot Count and Hotspot Lists of the class table name them. Classes whose God class violation is suppressed are skipped in Dominant method and Broad classes.</p>
      <h2>Flat switch filter</h2>
      <p>The most complex method of a class in Dominant method has a cyclomatic complexity of {{ t('reviewCandidates.topMethodCc') }} or more and {{ t('reviewCandidates.topMethodMaxLocals') }} or more local variable slots.</p>
      <p>A long, flat switch has a high complexity but few local variables. It fails the filter and its class is left out. The counts show these as <strong>dropped as a flat switch</strong>.</p>
      <h2>Length of the lists</h2>
      <p>Every list shows what the analysis kept: the first {{ top }} entries (--top, default 10). How this list is made under each list gives its order and filter.</p>
    </template>
    <template v-if="summary">
      <p class="lead">The places to read first, by level. Each list answers one question; the Summary shows the first five of each.</p>
      <template v-for="level in LEVELS" :key="level">
        <h2>{{ level }}</h2>
        <div class="lists">
          <section v-for="h in HOTSPOTS.filter((x) => x.level === level)" :id="h.key" :key="h.key" class="panel">
            <h3>{{ h.title }}</h3>
            <p class="question">{{ h.question }}</p>
            <p v-if="h.note" class="muted note">{{ h.note }}</p>
            <p v-if="countsOf(h.key).length > 0">
              <span v-for="[name, count] in countsOf(h.key)" :key="name" class="chip count">{{ COUNT_LABELS[name] ?? name }}: {{ count }}</span>
            </p>
            <DataGrid :rows="grids[h.key].rows" :columns="grids[h.key].columns" :groups="grids[h.key].groups" :page-size="grids[h.key].pageSize"
              height="470px" :empty="`Nothing in ${h.title.toLowerCase()}`" />
            <details v-if="summary.listDefinitions[h.key]" class="definition">
              <summary class="muted">How this list is made</summary>
              <p class="muted"><strong>Order:</strong> {{ summary.listDefinitions[h.key].order }}<br /><strong>Filter:</strong> {{ summary.listDefinitions[h.key].filter }}</p>
            </details>
          </section>
        </div>
      </template>
    </template>
  </Layout>
</template>

<style scoped>
.lead { margin-top: 0; }
.lists { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--space-3); }
.chip { margin-right: var(--space-2); }
.count { background: var(--ag-header-bg); }
.question { margin: 0 0 var(--space-1); font-weight: 600; }
.note { margin: 0 0 var(--space-2); font-size: var(--fs-1); }
.definition { margin-top: var(--space-2); font-size: var(--fs-1); }
.definition summary { cursor: pointer; }
</style>
