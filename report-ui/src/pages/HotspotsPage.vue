<script setup lang="ts">
import HelpBlocks from '../components/HelpBlocks.vue';
import { rule } from '../format';
import { SORT_HELP } from '../help';
import type { ColDef } from 'ag-grid-community';
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import DataGrid, { type ColumnGroup } from '../components/DataGrid.vue';
import HotspotBars from '../components/HotspotBars.vue';
import HotspotFigures from '../components/HotspotFigures.vue';
import HotspotMatrix from '../components/HotspotMatrix.vue';
import Layout from '../components/Layout.vue';
import { relativeName, rootPackage } from '../cells';
import { guard, loadFile, loadRows, type Row } from '../data/loader';
import { columnsFor } from '../grid';
import { CANDIDATE_LISTS, HOTSPOTS, LEVELS, type HotspotKey, type HotspotList } from '../hotspots';
import { packageOfClass } from '../hotspotMap';
import { framedPackage, listsHolding, NO_MARK, scopeRows, toggleClass, toggleScope, type Mark } from '../hotspotMark';
import { CLASS_LISTS, matrixColumns, overviewOf, PACKAGE_LISTS } from '../hotspotOverview';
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
const t = (id: string) => rule(summary?.thresholds[id] ?? '?');
const top = summary?.provenance.top ?? '?';

// The counts before a list is cut: the classes that qualify, and those the flat switch filter dropped.
const COUNT_KEYS: Partial<Record<HotspotKey, string[]>> = { dominantMethod: ['dominantMethod', 'droppedAsFlatSwitch'], broadClasses: ['broadClasses'] };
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

// The names are no links here: a click on a row marks the place. The mark bar links to Metrics.

/** The complex classes: the columns of the old page, in the order of the rows. */
function candidateGrid(key: HotspotKey): ListGrid {
  const rows = candidateGridRows(key);
  const keys = ['rank', 'package', 'class', 'topMethod', ...FINDING_KEYS, 'impact', 'reasons', 'kind', 'topMethodCc', 'topMethodLine', 'wmc', 'ca', 'cbo', 'lcom4', 'frameworkInstantiated'];
  const columns = columnsFor(keys, rows, {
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
  return { rows, columns, groups: [['Violations', FINDING_KEYS]], pageSize: 10 };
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
    file: h.level === 'Classes' ? 'classes' : h.level === 'Packages' ? 'packages' : undefined,
    labels: Object.fromEntries(h.columns.map((c) => [c.key, c.label])),
    describe: { rank: 'Place in the list', impact: 'The order of the list' },
    hide: place ? ['violationsMedium', 'violationsLow'] : [],
    counts: place ? Object.fromEntries(FINDING_KEYS.map((k) => [k, (r: Row) => link('violations', h.level === 'Classes' ? { class: String(r.class) } : { pkg: String(r.package) })])) : undefined
  });
  return { rows, columns, groups: place ? [['Violations', FINDING_KEYS]] : undefined, pageSize: 10 };
}

const grids: Record<HotspotKey, ListGrid> = Object.fromEntries(
  HOTSPOTS.map((h) => [h.key, CANDIDATE_LISTS.includes(h.key) ? candidateGrid(h.key) : rankedGrid(h)])
) as Record<HotspotKey, ListGrid>;
// ---- the mark: one place the reader pointed at; it narrows the levels below and frames the places above ----
const root = rootPackage();
const overview = overviewOf(summary as unknown as Record<string, unknown> | undefined, root);
const mark = ref<Mark>(NO_MARK);
const scope = computed(() => mark.value.scope);
const packageOfRow = (level: HotspotList['level']) => (row: Row) => (level === 'Packages' ? String(row.package) : packageOfClass(String(row.class)));
// only a change of the scope gives a list new rows: marking a class leaves the tables as they are
const shownRows = computed(() =>
  Object.fromEntries(HOTSPOTS.map((h) => [h.key, scopeRows(h.level, grids[h.key].rows, { scope: scope.value }, packageOfRow(h.level))])) as Record<HotspotKey, Row[]>
);
const emptyText = (h: HotspotList) => (scope.value ? `Nothing in ${h.title.toLowerCase()} for ${scope.value.name}` : `Nothing in ${h.title.toLowerCase()}`);

// A folded list shows only its title; everything under it is hidden, the table keeps its state.
// All lists start folded. A list opens when the reader marks a place it holds in the overview, and when a link points at it.
const folded = ref<Set<HotspotKey>>(new Set(HOTSPOTS.map((h) => h.key)));
function fold(key: HotspotKey) {
  const next = new Set(folded.value);
  if (!next.delete(key)) next.add(key);
  folded.value = next;
}
function open(keys: HotspotKey[]) {
  if (keys.some((k) => folded.value.has(k))) folded.value = new Set([...folded.value].filter((k) => !keys.includes(k)));
}
/** Opens the lists that hold the place just marked in the overview and folds all others. */
function openHolding() {
  if (!mark.value.scope && !mark.value.cls) return;
  const holding = listsHolding(mark.value, HOTSPOTS.map((h) => ({ key: h.key, level: h.level, rows: shownRows.value[h.key] })));
  folded.value = new Set(HOTSPOTS.map((h) => h.key).filter((k) => !holding.includes(k)));
}
// Removing the mark, by whatever click, folds every list again.
watch(mark, (now, before) => {
  if (!now.scope && !now.cls && (before.scope || before.cls)) folded.value = new Set(HOTSPOTS.map((h) => h.key));
});
/** A link to `#<list key>` opens that list and shows it. */
function openLinked() {
  const key = HOTSPOTS.find((h) => h.key === window.location.hash.slice(1))?.key;
  if (!key) return;
  open([key]);
  void nextTick(() => document.getElementById(key)?.scrollIntoView());
}
onMounted(() => {
  openLinked();
  window.addEventListener('hashchange', openLinked);
});
onBeforeUnmount(() => window.removeEventListener('hashchange', openLinked));

const gridRefs = new Map<HotspotKey, InstanceType<typeof DataGrid>>();
const setGrid = (key: HotspotKey, el: unknown) => (el ? gridRefs.set(key, el as InstanceType<typeof DataGrid>) : gridRefs.delete(key));
/** Every table shows the marked place as its selected row: the package in the package lists, the class below. */
function syncSelection() {
  for (const h of HOTSPOTS) {
    gridRefs.get(h.key)?.selectWhere(h.level === 'Packages' ? 'package' : 'class', h.level === 'Packages' ? framedPackage(mark.value) : mark.value.cls);
  }
}
watch([mark, shownRows], () => void nextTick(syncSelection), { flush: 'post' });

/** A click in a table: the row is the new mark, the same row again (or none) removes it. */
function onPick(h: HotspotList, row: object | null) {
  const picked = row as Row | null;
  const current = mark.value;
  if (h.level === 'Packages') {
    const name = picked ? String(picked.package) : undefined;
    if (name && !(current.scope?.kind === 'package' && current.scope.name === name)) mark.value = toggleScope(current, { kind: 'package', name });
    else if (!name && current.scope?.kind === 'package') mark.value = toggleScope(current, current.scope);
  } else {
    const name = picked ? String(picked.class) : undefined;
    if (name && current.cls !== name) mark.value = toggleClass(current, name);
    else if (!name && current.cls) mark.value = toggleClass(current, current.cls);
  }
}
function fromOverview(next: Mark) {
  mark.value = next;
  openHolding();
}
const pickPackage = (name: string) => fromOverview(toggleScope(mark.value, { kind: 'package', name }));
const pickClass = (name: string) => fromOverview(toggleClass(mark.value, name));
// a bar is a subsystem: the package below the root, and everything below that
const pickSubsystem = (name: string) => {
  const full = name === '(root)' ? root : root ? `${root}.${name}` : name;
  fromOverview(toggleScope(mark.value, { kind: name === '(root)' ? 'package' : 'subsystem', name: full }));
};
const markedSubsystem = computed(() => {
  const s = scope.value;
  if (!s) return undefined;
  return s.kind === 'subsystem' ? relativeName(s.name, root) : s.name === root ? '(root)' : undefined;
});
const markedPackage = computed(() => (scope.value?.kind === 'package' ? scope.value.name : undefined));

const { figures } = overview;
</script>


<template>
  <Layout page="hotspots" title="Hotspots" :error="loaded.error" wide>
    <template v-if="summary" #help>
      <h2>What this page shows</h2>
      <p>Hotspots are the packages, classes and methods to read first. Each list answers one question and ranks within this JAR: the top of a list is the most extreme place for that question, not a place that is broken. A hotspot is a pointer, not a verdict.</p>
      <h2>Mark a place</h2>
      <p>The page reads from the package down to the method. A click on a bar, on a row of the matrix or on a row of a table marks that place. Marking a package or a subsystem narrows the lists of classes and methods below to its places, and marking a class shows its package in the package lists and the class in the class lists.</p>
      <h2>Subsystems</h2>
      <p>A subsystem is a group of packages that share their name up to a depth below the root package, chosen so that the JAR falls into at least five parts. The bars count the hotspots of all lists per subsystem.</p>
      <h2>Folding the lists</h2>
      <p>The lists above a mark stay whole and show the marked row as selected. A list that holds the marked place unfolds in the overview and the others fold. Ctrl+click on the marked row removes the mark and folds all lists, and a click on the title line folds or unfolds one list.</p>
      <h2>Difference to Violations</h2>
      <p>A violation is one value over its limit and has a severity. A hotspot list ranks by a value or a combination of values and has no limit. Many hotspots also have violations. The Violations column shows how many.</p>
      <h2>Impact</h2>
      <p>Impact = WMC × (1 + Ca), where Ca is the number of classes that use the class. The more classes use a complex class, the further a change reaches. Complex and widely used takes the WMC of the class, Dominant method the complexity of its most complex method.</p>
      <h2>The three lists of classes</h2>
      <ul>
        <li><strong>Complex and widely used:</strong> the class is complex and many classes use it. It looks at the class from outside.</li>
        <li><strong>Dominant method:</strong> one method does most of the work. Its cyclomatic complexity is {{ t('reviewCandidates.maxMethodCc') }} and it passes the flat switch filter. Ordered by impact.</li>
        <li><strong>Broad classes:</strong> the class does too much. Its WMC is {{ t('reviewCandidates.wmc') }} and it has {{ t('reviewCandidates.methodCount') }} methods. Ordered by WMC.</li>
      </ul>
      <p>A class can be in several lists. The matrices of the overview show it as one dot per list, and the columns Hotspot Count and Hotspot Lists of the class table name them. Classes whose God class violation is suppressed are skipped in Dominant method and Broad classes.</p>
      <h2>Flat switch filter</h2>
      <p>The most complex method of a class in Dominant method has a cyclomatic complexity {{ t('reviewCandidates.topMethodCc') }} and {{ t('reviewCandidates.topMethodMaxLocals') }} local variable slots.</p>
      <p>A long, flat switch has a high complexity but few local variables. It fails the filter and its class is left out, and the counts show these classes as <strong>dropped as a flat switch</strong>.</p>
      <h2>Length of the lists</h2>
      <p>Every list shows the first {{ top }} entries of what the analysis kept. The number is set when the report is made. How this list is made under each list gives its order and filter.</p>
      <HelpBlocks :blocks="[SORT_HELP]" />
    </template>
    <template v-if="summary">
      <section class="panel overview">
        <HotspotFigures :figures="figures" />
        <h3>Where the hotspots lie</h3>
        <p class="muted small">The entries of all lists by subsystem. A click marks the subsystem.</p>
        <HotspotBars :subsystems="overview.subsystems" markable :marked="markedSubsystem" @pick="pickSubsystem" />
        <div class="pair">
          <div>
            <h3>Packages</h3>
            <p class="muted small">Each dot is a list that holds the package. The packages in most lists come first.</p>
            <HotspotMatrix :columns="matrixColumns(PACKAGE_LISTS)" :rows="overview.packageMatrix" name-label="Package" :limit="10" markable :marked="markedPackage" @pick="pickPackage" />
          </div>
          <div>
            <h3>Classes</h3>
            <p class="muted small">Each dot is a list that holds the class. The classes in most lists come first.</p>
            <HotspotMatrix :columns="matrixColumns(CLASS_LISTS)" :rows="overview.classMatrix" name-label="Class" :limit="10" markable :marked="mark.cls" @pick="pickClass" />
          </div>
        </div>
      </section>

      <template v-for="level in LEVELS" :key="level">
        <h2>{{ level }}</h2>
        <div class="lists">
          <section v-for="h in HOTSPOTS.filter((x) => x.level === level)" :id="h.key" :key="h.key" :class="['panel', { folded: folded.has(h.key) }]">
            <h3 class="head" role="button" tabindex="0" :aria-expanded="!folded.has(h.key)" :title="folded.has(h.key) ? 'Show the list' : 'Hide the list'"
              @click="fold(h.key)" @keydown.enter.prevent="fold(h.key)" @keydown.space.prevent="fold(h.key)">
              <span :class="['chevron', { open: !folded.has(h.key) }]" aria-hidden="true">&rsaquo;</span>
              <span>{{ h.title }}</span>
            </h3>
            <div v-show="!folded.has(h.key)">
              <p class="question">{{ h.question }}</p>
              <p v-if="h.note" class="muted note">{{ h.note }}</p>
              <p v-if="countsOf(h.key).length > 0">
                <span v-for="[name, count] in countsOf(h.key)" :key="name" class="chip count">{{ COUNT_LABELS[name] ?? name }}: {{ count }}</span>
              </p>
              <DataGrid :ref="(el) => setGrid(h.key, el)" :rows="shownRows[h.key]" :columns="grids[h.key].columns" :groups="grids[h.key].groups" :page-size="grids[h.key].pageSize"
                height="470px" :empty="emptyText(h)" selectable @select="(row) => onPick(h, row)" />
              <details v-if="summary.listDefinitions[h.key]" class="definition">
                <summary class="muted">How this list is made</summary>
                <p class="muted"><strong>Order:</strong> {{ summary.listDefinitions[h.key].order }}<br /><strong>Filter:</strong> {{ summary.listDefinitions[h.key].filter }}</p>
              </details>
            </div>
          </section>
        </div>
      </template>
    </template>
  </Layout>
</template>

<style scoped>
.small { font-size: var(--fs-1); margin: 0 0 var(--space-2); }
.pair { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-3) var(--space-5, 32px); margin-top: var(--space-3); }
@media (max-width: 900px) { .pair { grid-template-columns: minmax(0, 1fr); } }
.lists { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--space-3); }
.chip { margin-right: var(--space-2); }
.count { background: var(--ag-header-bg); }
.head { display: flex; align-items: center; gap: var(--space-2); margin: 0 0 var(--space-2); cursor: pointer; user-select: none; }
.head:focus-visible { outline: 2px solid var(--accent); outline-offset: -2px; }
.chevron { display: inline-block; width: 1em; text-align: center; font-size: 1.3em; line-height: 1; transition: transform 0.12s; }
.chevron.open { transform: rotate(90deg); }
.panel { scroll-margin-top: 64px; }
.panel.folded { padding-bottom: 0; }
.panel.folded > .head:first-child { margin-bottom: 0; border-bottom: 0; border-radius: var(--radius); }
.question { margin: 0 0 var(--space-1); font-weight: 600; }
.note { margin: 0 0 var(--space-2); font-size: var(--fs-1); }
.definition { margin-top: var(--space-2); font-size: var(--fs-1); }
.definition summary { cursor: pointer; }
</style>
