<script setup lang="ts">
import { SORT_HELP, type HelpBlock } from '../help';
import { plural } from '../format';
import Icon from '../components/Icon.vue';
import type { ColDef } from 'ag-grid-community';
import { computed, nextTick, ref, watch } from 'vue';
import DataGrid, { type ColumnGroup } from '../components/DataGrid.vue';
import DsmMatrix from '../components/DsmMatrix.vue';
import MetricScatter from '../components/MetricScatter.vue';
import Modal from '../components/Modal.vue';
import MetricTreemap from '../components/MetricTreemap.vue';
import Layout from '../components/Layout.vue';
import { columnKeys, DataError, guard, loadFile, loadManifest, loadRows, loadShardRows, shardOf, type Row, type ShardEntry } from '../data/loader';
import { internalOf } from '../dsmCells';
import { DSM_HELP } from '../dsmHelp';
import { TREEMAP_HELP } from '../treemapHelp';
import { SCATTER_HELP } from '../scatterHelp';
import { CLASS_DSM_HELP, CLASS_SCATTER_HELP, CLASS_TREEMAP_HELP } from '../classHelp';
import { classModel } from '../classScatterModel';
import { fillWidth } from '../cells';
import { columnsFor, NAME_COLUMNS } from '../grid';
import { link, parseParams, type LinkParams } from '../links';

// The violations columns are part of the rows (the writer counts them); the methods come by package, when one is selected.
const loaded = guard(() => ({
  packages: loadRows('packages', 'packages'),
  classes: loadRows('classes', 'classes'),
  thresholds: (loadFile('summary') as unknown as { thresholds: Record<string, string> }).thresholds,
  groups: (loadFile('legend') as unknown as { groups: Record<'packages' | 'classes' | 'methods', ColumnGroup[]> }).groups,
  nodes: loadRows('nodes', 'nodes'),
  packageDependencies: loadRows('package-dependencies', 'dependencies'),
  manifest: loadManifest(),
  keys: { packages: columnKeys('packages'), classes: columnKeys('classes'), methods: columnKeys('methods') }
}));
const data = loaded.value;

// The violations of a place as a total and per severity; each count links to the violations that make it up. The names
// of packages and classes are no links here: a link on this page is a number that leads to the violations.
const SEVERITY_KEYS: Record<string, string> = { violationsCritical: 'CRITICAL', violationsHigh: 'HIGH', violationsMedium: 'MEDIUM', violationsLow: 'LOW' };
const violationCounts = (place: (row: Row) => LinkParams): Record<string, (row: Row) => string> => ({
  violations: (r) => link('violations', place(r)),
  ...Object.fromEntries(Object.entries(SEVERITY_KEYS).map(([key, severity]) => [key, (r: Row) => link('violations', { ...place(r), severity })]))
});

// The columns each table starts with, in this order; every other column is in the Columns menu.
const FINDINGS = ['violations', 'violationsCritical', 'violationsHigh'];
const DEFAULTS = {
  packages: ['package', 'totalInstructions', 'classes', 'publicClasses', 'dataClassShare', ...FINDINGS, 'avgWmc', 'maxWmc', 'internalCoupling', 'ca', 'ce', 'coupling', 'cohesion', 'abstractness', 'distance', 'cycles'],
  classes: ['class', 'visibility', 'kind', 'frameworkInstantiated', ...FINDINGS, 'methodCount', 'avgParams', 'maxParams', 'avgMethodCc', 'maxMethodCc', 'internalCoupling', 'afferentCoupling', 'efferentCoupling', 'cbo', 'atfd', 'atfdClasses', 'cycles'],
  methods: ['method', 'class', 'visibility', 'kind', 'parameters', 'instructions', ...FINDINGS, 'cyclomaticComplexity', 'maxStack', 'maxLocals', 'fanIn', 'fanOut', 'instability', 'atfd', 'isGenerated']
};
/** The default columns first, in their order, then the rest; the rest starts hidden. */
const arranged = (keys: string[], defaults: string[]) => {
  const first = defaults.filter((k) => keys.includes(k));
  const rest = keys.filter((k) => !first.includes(k));
  return { keys: [...first, ...rest], hide: rest };
};

// The first column (the name of the place) starts pinned at the left; its width is capped so the others keep room.
const NAME_WIDTH = 360;
// A pinned column keeps its width, so the room the others leave goes to the next name column.
const pinFirst = (columns: ColDef[]): ColDef[] => {
  const [name, ...others] = columns;
  const pinned: ColDef = { ...name, flex: undefined, minWidth: undefined, pinned: 'left', width: Math.min(name.width ?? NAME_WIDTH, NAME_WIDTH) };
  return [pinned, ...fillWidth(others.map(({ flex, minWidth, ...c }) => ({ ...c, width: c.width ?? minWidth })), NAME_COLUMNS)];
};

const params = parseParams(window.location.search);
const selectedPackage = ref<string | undefined>(params.pkg ?? (params.class ? String(data?.classes.find((c) => c.class === params.class)?.package ?? '') || undefined : undefined));
const selectedClass = ref<string | undefined>(params.class);
const packageOfClass = (name: string | undefined) => (name ? String(data?.classes.find((c) => c.class === name)?.package ?? '') || undefined : undefined);

// Selecting a package sets the column filter of the class grid; selecting a class sets that of the method grid.
// The filter shows in the column header and can be changed there like any other.
const classGrid = ref<InstanceType<typeof DataGrid>>();
const methodGrid = ref<InstanceType<typeof DataGrid>>();
const classCount = computed(() => (data?.classes ?? []).filter((c) => !selectedPackage.value || c.package === selectedPackage.value).length);
const methodCount = computed(() => methods.value.filter((m) => !selectedClass.value || m.class === selectedClass.value).length);

// The methods come from the shard of one package: that of the selected class, else that of the selected package.
const methodPackage = computed(() => packageOfClass(selectedClass.value) ?? selectedPackage.value);
const methods = ref<Row[]>([]);
const methodColumns = ref<ColDef[]>();
const methodError = ref<string>();
const methodsLoading = ref(false);
async function showMethods(pkg: string | undefined) {
  methodError.value = undefined;
  const entry = pkg ? shardOf(data?.manifest.methods ?? [], pkg) : undefined;
  if (!entry) {
    methods.value = [];
    return;
  }
  methodsLoading.value = true;
  try {
    const rows = await loadShardRows(entry.keys, 'methods');
    if (pkg === methodPackage.value) {
      const { keys, hide } = arranged(data?.keys.methods ?? [], DEFAULTS.methods);
      methodColumns.value ??= pinFirst(columnsFor(keys, rows, {
        file: 'methods',
        hide,
        counts: violationCounts((r) => ({ class: String(r.class), method: String(r.method) }))
      }));
      methods.value = rows;
    }
  } catch (e) {
    if (!(e instanceof DataError)) throw e;
    methodError.value = e.message;
  } finally {
    methodsLoading.value = false;
  }
}
watch(methodPackage, (pkg) => void showMethods(pkg), { immediate: true });
const applyPackage = () => classGrid.value?.filterColumn('package', selectedPackage.value ?? null);
const applyClass = () => methodGrid.value?.filterColumn('class', selectedClass.value ?? null);

const packageColumns = (() => {
  if (!data) return [];
  const { keys, hide } = arranged(data.keys.packages, DEFAULTS.packages);
  return pinFirst(columnsFor(keys, data.packages, { file: 'packages', hide, counts: violationCounts((r) => ({ pkg: String(r.package) })) }));
})();
const classColumns = (() => {
  if (!data) return [];
  const { keys, hide } = arranged(data.keys.classes, DEFAULTS.classes);
  return pinFirst(columnsFor(keys, data.classes, { file: 'classes', hide, counts: violationCounts((r) => ({ class: String(r.class) })) }));
})();
// The violation columns are in no group of the legend (the groups are the metric categories); the hotspot columns are
// in its group Properties, because they are no metrics. Both belong to the findings, so they get a group of their own.
const FINDING_KEYS = ['violations', ...Object.keys(SEVERITY_KEYS), 'hotspotCount', 'hotspotLists'];
const withFindings = (groups: readonly ColumnGroup[]): ColumnGroup[] => [
  ...groups.map(([name, keys]): ColumnGroup => [name, keys.filter((key) => !FINDING_KEYS.includes(key))]).filter(([, keys]) => keys.length > 0),
  ['Violations', FINDING_KEYS]
];

function pickPackage(row: object | null) {
  selectedPackage.value = row ? String((row as Row).package) : undefined;
  // a class of another package stays selected in the grid, but the class table no longer shows it
  classGrid.value?.clearSelection();
  selectedClass.value = undefined;
  applyPackage();
  applyClass();
}
// Clearing the filters of the class table also drops the choice of a package that set one of them; likewise for the methods.
function resetClassFilter() {
  packageGrid.value?.clearSelection();
  pickPackage(null);
}
function resetMethodFilter() {
  classGrid.value?.clearSelection();
  pickClass(null);
}
function pickClass(row: object | null) {
  selectedClass.value = row ? String((row as Row).class) : undefined;
  applyClass();
}

type Tool = 'dsm' | 'treemap' | 'scatter' | 'classDsm' | 'classTreemap' | 'classScatter';
const isClassTool = (t: Tool | undefined) => t === 'classDsm' || t === 'classTreemap' || t === 'classScatter';
const tool = ref<Tool | undefined>();
const packageGrid = ref<InstanceType<typeof DataGrid>>();
// The tools work on the packages that pass the filter of the table.
const filteredPackages = ref<Row[]>([]);
// The tools may take only the first rows of the table, in the order the table shows them (sort the table to choose which).
const LIMITS = [5, 10, 20, 50, 100];
const limit = ref<number | 'all'>('all');
const visiblePackages = computed(() => (limit.value === 'all' ? filteredPackages.value : filteredPackages.value.slice(0, limit.value)));
// The class tools take the first rows of the class table, in its order; there is no "all": a DSM of more than 100 classes
// is unreadable, while the treemap and the scatter plot stay legible up to 1000.
const filteredClasses = ref<Row[]>([]);
const CLASS_LIMITS = [10, 20, 50, 100];
const CLASS_LIMITS_WIDE = [10, 20, 50, 100, 200, 500, 1000];
const classLimit = ref(50);
const classLimits = computed(() => (tool.value === 'classDsm' ? CLASS_LIMITS : CLASS_LIMITS_WIDE));
const shownClasses = computed(() => filteredClasses.value.slice(0, classLimit.value));
const shownClassNames = computed(() => shownClasses.value.map((c) => String(c.class)));
// The packages whose class dependencies the DSM needs: those of the tool's rows.
const neededPackages = computed(() => (isClassTool(tool.value) ? [...new Set(shownClasses.value.map((c) => String(c.package)))] : visibleNames.value));
const visibleNames = computed(() => visiblePackages.value.map((p) => String(p.package)));
const visibleClasses = computed(() => (data?.classes ?? []).filter((c) => visibleNames.value.includes(String(c.package))));
// The DSM drills down into classes: it needs the class dependencies of the visible packages, loaded when it opens.
const classDependencies = ref<Row[]>([]);
const loadedShards = new Set<ShardEntry>();
const toolError = ref<string>();
// While the DSM loads and is built, the button says so (as Apply layout does in the graph); the browser must paint
// that first, because building the matrix blocks the page.
const opening = ref(false);
const nextFrame = () => new Promise<void>((resolve) => requestAnimationFrame(() => resolve()));
// The class dependencies of the packages shown that are not loaded yet; raising the limit loads only the added ones.
async function loadClassDependencies() {
  const entries = [...new Set(neededPackages.value.flatMap((name) => shardOf(data?.manifest.classDependencies ?? [], name) ?? []) as ShardEntry[])]
    .filter((e) => !loadedShards.has(e));
  if (entries.length === 0) return;
  try {
    const rows = await loadShardRows(entries.flatMap((e) => e.keys), 'dependencies');
    classDependencies.value = [...classDependencies.value, ...rows];
    entries.forEach((e) => loadedShards.add(e));
  } catch (e) {
    if (!(e instanceof DataError)) throw e;
    toolError.value = e.message;
  }
}
async function changeLimit() {
  if (tool.value !== 'dsm' && tool.value !== 'classDsm') return;
  opening.value = true;
  await nextFrame();
  await loadClassDependencies();
  await nextTick();
  opening.value = false;
}
async function open(which: Tool) {
  if (which === 'dsm' || which === 'classDsm') {
    opening.value = true;
    await nextFrame();
  }
  if (isClassTool(which)) {
    filteredClasses.value = (classGrid.value?.visibleRows() ?? data?.classes ?? []) as Row[];
    classLimit.value = 50;
  } else {
    filteredPackages.value = (packageGrid.value?.visibleRows() ?? data?.packages ?? []) as Row[];
    limit.value = 'all';
  }
  classDependencies.value = [];
  loadedShards.clear();
  toolError.value = undefined;
  // set before the shards load: the packages they are needed for follow the tool
  tool.value = which;
  if (which === 'dsm' || which === 'classDsm') {
    await loadClassDependencies();
  }
  await nextTick();
  opening.value = false;
}
const internal = computed(() => internalOf(data?.packages ?? [], data?.classes ?? []));
const TOOL_HELP: Partial<Record<Tool, { label: string; text: HelpBlock[] }>> = {
  dsm: { label: 'How to read the DSM', text: DSM_HELP },
  treemap: { label: 'How to read the treemap', text: TREEMAP_HELP },
  scatter: { label: 'How to read the scatter plot', text: SCATTER_HELP },
  classDsm: { label: 'How to read the DSM', text: CLASS_DSM_HELP },
  classTreemap: { label: 'How to read the treemap', text: CLASS_TREEMAP_HELP },
  classScatter: { label: 'How to read the scatter plot', text: CLASS_SCATTER_HELP }
};
const TITLES: Record<Tool, string> = {
  dsm: 'Dependency Structure Matrix', treemap: 'Treemap', scatter: 'Scatter plot',
  classDsm: 'Dependency Structure Matrix of classes', classTreemap: 'Treemap of classes', classScatter: 'Scatter plot of classes'
};
const toolCount = computed(() => (isClassTool(tool.value) ? plural(shownClasses.value.length, 'class') : plural(visiblePackages.value.length, 'package', 'packages')));

const HELP: HelpBlock[] = [
  {
    heading: 'What this page shows',
    text: 'Three tables, from the coarse to the fine: packages, the classes of a package, the methods of a class. Click a row of a table to narrow the table below it: a package shows its classes and its methods, a class shows only its methods.'
  },
  {
    heading: 'Columns',
    text: 'Every table starts with the columns that matter most. The Columns menu has all others, grouped by what they measure, and a column header shows what the metric means. A number in Violations links to the violations of that place.'
  },
  {
    heading: 'Colours',
    text: 'The colour of a value is its severity, Medium or High. The Legend lists the limits.'
  },
  {
    heading: 'Tools',
    text: 'The buttons over the package table open the Dependency Structure Matrix, a treemap and a scatter plot of the packages the table shows, so a filter in the table narrows them. The class table has the same tools for its first rows.'
  },
  SORT_HELP
];
</script>

<template>
  <Layout page="metrics" title="Metrics" :error="loaded.error" wide :help="HELP">
    <template v-if="data">
      <h2 id="packages">Packages ({{ data.packages.length }})</h2>
      <DataGrid ref="packageGrid" :page-size="10" :rows="data.packages" :columns="packageColumns" :groups="withFindings(data.groups.packages)" height="240px" empty="No packages" selectable @select="pickPackage">
        <template #toolbar>
          <button type="button" class="btn-tool" title="DSM of the packages the table shows" :disabled="opening" @click="open('dsm')"><Icon name="dsm" />{{ opening ? 'Opening DSM ...' : 'DSM' }}</button>
          <button type="button" class="btn-tool" title="Treemap of the packages the table shows and their classes" @click="open('treemap')"><Icon name="treemap" />Treemap</button>
          <button type="button" class="btn-tool" title="Scatter plot of the packages the table shows" @click="open('scatter')"><Icon name="scatter" />Scatter</button>
        </template>
      </DataGrid>

      <h2 id="classes">Classes <span class="muted">{{ selectedPackage ? `in ${selectedPackage}` : '' }} ({{ classCount }})</span></h2>
      <DataGrid ref="classGrid" :page-size="10" @filter-reset="resetClassFilter" :rows="data.classes" :columns="classColumns" @ready="applyPackage" :groups="withFindings(data.groups.classes)" height="300px" empty="No classes" selectable @select="pickClass">
        <template #toolbar>
          <button type="button" class="btn-tool" title="DSM of the first 100 classes the table shows" :disabled="opening" @click="open('classDsm')"><Icon name="dsm" />{{ opening ? 'Opening DSM ...' : 'DSM' }}</button>
          <button type="button" class="btn-tool" title="Treemap of the first classes the table shows" @click="open('classTreemap')"><Icon name="treemap" />Treemap</button>
          <button type="button" class="btn-tool" title="Scatter plot of the first classes the table shows" @click="open('classScatter')"><Icon name="scatter" />Scatter</button>
        </template>
      </DataGrid>

      <h2 id="methods">Methods <span class="muted">{{ selectedClass ? `of ${selectedClass}` : selectedPackage ? `of ${selectedPackage}` : '' }} ({{ methodCount }})</span></h2>
      <p v-if="methodError" class="muted" role="alert">{{ methodError }}</p>
      <p v-else-if="!methodPackage" class="muted">Select a package or a class to see its methods.</p>
      <p v-else-if="methodsLoading" class="muted">Loading the methods of {{ methodPackage }} ...</p>
      <DataGrid v-if="methodColumns && methods.length > 0" ref="methodGrid" :page-size="10" @filter-reset="resetMethodFilter" :rows="methods" :columns="methodColumns" @ready="applyClass" :groups="withFindings(data.groups.methods)" height="300px" empty="No methods" />

      <Modal v-if="tool" full :title="`${TITLES[tool]}: ${toolCount}`" :help="TOOL_HELP[tool]?.text" :help-label="TOOL_HELP[tool]?.label" @close="tool = undefined">
        <template v-if="isClassTool(tool)" #tools>
          <label class="limit" style="display: inline-flex; gap: var(--space-1); align-items: center" title="Show only the first rows of the class table, in the order the table shows them">
            Classes
            <select v-model.number="classLimit" aria-label="Classes shown" @change="changeLimit">
              <option v-for="n in classLimits" :key="n" :value="n">First {{ n }}</option>
            </select>
          </label>
        </template>
        <template v-else #tools>
          <label class="limit" style="display: inline-flex; gap: var(--space-1); align-items: center" title="Show only the first rows of the package table, in the order the table shows them">
            Packages
            <select v-model="limit" aria-label="Packages shown" @change="changeLimit">
              <option value="all">All {{ filteredPackages.length }}</option>
              <option v-for="n in LIMITS.filter((q) => q < filteredPackages.length)" :key="n" :value="n">First {{ n }}</option>
            </select>
          </label>
        </template>
        <p v-if="toolError" role="alert">{{ toolError }}</p>
        <DsmMatrix v-else-if="tool === 'classDsm'" :key="String(classLimit)" flat :nodes="data.nodes" :package-dependencies="[]" :class-dependencies="classDependencies" :filter="{ classes: shownClassNames }" :internal="internal" />
        <MetricTreemap v-else-if="tool === 'classTreemap'" flat :classes="shownClasses" :thresholds="data.thresholds" />
        <MetricScatter v-else-if="tool === 'classScatter'" :rows="shownClasses" :model="classModel" :thresholds="data.thresholds" />
        <DsmMatrix v-else-if="tool === 'dsm'" :key="String(limit)" :nodes="data.nodes" :package-dependencies="data.packageDependencies" :class-dependencies="classDependencies" :filter="{ packages: visibleNames }" :internal="internal" />
        <MetricTreemap v-else-if="tool === 'treemap'" :packages="visiblePackages" :classes="visibleClasses" :thresholds="data.thresholds" />
        <MetricScatter v-else :rows="visiblePackages" :thresholds="data.thresholds" />
      </Modal>
    </template>
  </Layout>
</template>
