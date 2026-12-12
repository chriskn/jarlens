<script setup lang="ts">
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
import { columnsFor } from '../grid';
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
  packages: ['package', 'totalInstructions', 'classes', 'publicClasses', 'dataClassShare', ...FINDINGS, 'avgWmc', 'maxWmc', 'internal', 'ca', 'ce', 'coupling', 'cohesion', 'abstractness', 'distance', 'cycles'],
  classes: ['class', 'visibility', 'type', 'kind', 'frameworkInstantiated', ...FINDINGS, 'methodCount', 'avgParams', 'maxParams', 'avgMethodCc', 'maxMethodCc', 'internalCoupling', 'afferentCoupling', 'efferentCoupling', 'cbo', 'atfd', 'atfdClasses', 'cycles'],
  methods: ['method', 'class', 'visibility', 'kind', 'parameters', 'instructions', ...FINDINGS, 'cyclomaticComplexity', 'maxStack', 'maxLocals', 'fanIn', 'fanOut', 'instability', 'atfd', 'isGenerated']
};
/** The default columns first, in their order, then the rest; the rest starts hidden. */
const arranged = (keys: string[], defaults: string[]) => {
  const first = defaults.filter((k) => keys.includes(k));
  const rest = keys.filter((k) => !first.includes(k));
  return { keys: [...first, ...rest], hide: rest };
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
      methodColumns.value ??= columnsFor(keys, rows, {
        file: 'methods',
        hide,
        counts: violationCounts((r) => ({ class: String(r.class), method: String(r.method) }))
      });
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
  return columnsFor(keys, data.packages, { file: 'packages', hide, counts: violationCounts((r) => ({ pkg: String(r.package) })) });
})();
const classColumns = (() => {
  if (!data) return [];
  const { keys, hide } = arranged(data.keys.classes, DEFAULTS.classes);
  return columnsFor(keys, data.classes, { file: 'classes', hide, counts: violationCounts((r) => ({ class: String(r.class) })) });
})();
// The violations columns are in no group of the legend (the groups are the metric categories), so they get one of their own.
const withFindings = (groups: readonly ColumnGroup[]): ColumnGroup[] => [...groups, ['Findings', ['violations', ...Object.keys(SEVERITY_KEYS)]]];

function pickPackage(row: object | null) {
  selectedPackage.value = row ? String((row as Row).package) : undefined;
  // a class of another package stays selected in the grid, but the class table no longer shows it
  classGrid.value?.clearSelection();
  selectedClass.value = undefined;
  applyPackage();
  applyClass();
}
function pickClass(row: object | null) {
  selectedClass.value = row ? String((row as Row).class) : undefined;
  applyClass();
}

type Tool = 'dsm' | 'treemap' | 'scatter';
const tool = ref<Tool | undefined>();
const packageGrid = ref<InstanceType<typeof DataGrid>>();
// The tools work on the packages that pass the filter of the table.
const visiblePackages = ref<Row[]>([]);
const visibleNames = computed(() => visiblePackages.value.map((p) => String(p.package)));
const visibleClasses = computed(() => (data?.classes ?? []).filter((c) => visibleNames.value.includes(String(c.package))));
// The DSM drills down into classes: it needs the class dependencies of the visible packages, loaded when it opens.
const classDependencies = ref<Row[]>([]);
const toolError = ref<string>();
// While the DSM loads and is built, the button says so (as Apply layout does in the graph); the browser must paint
// that first, because building the matrix blocks the page.
const opening = ref(false);
const nextFrame = () => new Promise<void>((resolve) => requestAnimationFrame(() => resolve()));
async function open(which: Tool) {
  if (which === 'dsm') {
    opening.value = true;
    await nextFrame();
  }
  visiblePackages.value = (packageGrid.value?.visibleRows() ?? data?.packages ?? []) as Row[];
  toolError.value = undefined;
  if (which === 'dsm') {
    const entries = visibleNames.value.flatMap((name) => shardOf(data?.manifest.classDependencies ?? [], name) ?? []) as ShardEntry[];
    try {
      classDependencies.value = await loadShardRows(entries.flatMap((e) => e.keys), 'dependencies');
    } catch (e) {
      if (!(e instanceof DataError)) throw e;
      toolError.value = e.message;
    }
  }
  tool.value = which;
  await nextTick();
  opening.value = false;
}
const internal = computed(() => internalOf(data?.packages ?? [], data?.classes ?? []));
const TITLES: Record<Tool, string> = { dsm: 'Dependency Structure Matrix', treemap: 'Treemap', scatter: 'Scatter plot' };

const HELP = [
  'Three tables, from the coarse to the fine: packages, the classes of a package, the methods of a class. Click a row of a table to narrow the table below it: a package shows its classes and its methods, a class shows only its methods.',
  'Every table starts with the columns that matter most; the Columns menu has all others, grouped by what they measure. Point at a column header for what the metric means. Violations is a number that links to the violations of that place, also split by severity.',
  'A coloured cell is a value beyond a limit of the thresholds: yellow is worth a look, orange is clearly too much. The limits are in the Legend.',
  'The buttons over the package table open the Dependency Structure Matrix, a treemap and a scatter plot of the packages the table shows now, so a filter in the table narrows them.'
];
</script>

<template>
  <Layout page="metrics" title="Metrics" :error="loaded.error" wide :help="HELP">
    <template v-if="data">
      <h2 id="packages">Packages ({{ data.packages.length }})</h2>
      <DataGrid ref="packageGrid" :rows="data.packages" :columns="packageColumns" :groups="withFindings(data.groups.packages)" height="240px" empty="No packages" selectable @select="pickPackage">
        <template #toolbar>
          <button type="button" title="Dependency Structure Matrix of the visible packages" :disabled="opening" @click="open('dsm')">{{ opening ? 'Opening DSM ...' : 'Open DSM' }}</button>
          <button type="button" title="Treemap of the classes of the visible packages" @click="open('treemap')">Treemap</button>
          <button type="button" title="Scatter plot of the visible packages" @click="open('scatter')">Scatter</button>
        </template>
      </DataGrid>

      <h2 id="classes">Classes <span class="muted">{{ selectedPackage ? `in ${selectedPackage}` : '' }} ({{ classCount }})</span></h2>
      <DataGrid ref="classGrid" :rows="data.classes" :columns="classColumns" @ready="applyPackage" :groups="withFindings(data.groups.classes)" height="300px" empty="No classes" selectable @select="pickClass" />

      <h2 id="methods">Methods <span class="muted">{{ selectedClass ? `of ${selectedClass}` : selectedPackage ? `of ${selectedPackage}` : '' }} ({{ methodCount }})</span></h2>
      <p v-if="methodError" class="muted" role="alert">{{ methodError }}</p>
      <p v-else-if="!methodPackage" class="muted">Select a package or a class to see its methods.</p>
      <p v-else-if="methodsLoading" class="muted">Loading the methods of {{ methodPackage }} ...</p>
      <DataGrid v-if="methodColumns && methods.length > 0" ref="methodGrid" :rows="methods" :columns="methodColumns" @ready="applyClass" :groups="withFindings(data.groups.methods)" height="300px" empty="No methods" />

      <Modal v-if="tool" :title="`${TITLES[tool]}: ${visiblePackages.length} packages`" :help="tool === 'dsm' ? DSM_HELP : undefined" help-label="How to read the DSM" @close="tool = undefined">
        <p v-if="toolError" role="alert">{{ toolError }}</p>
        <DsmMatrix v-else-if="tool === 'dsm'" :nodes="data.nodes" :package-dependencies="data.packageDependencies" :class-dependencies="classDependencies" :filter="{ packages: visibleNames }" :internal="internal" />
        <MetricTreemap v-else-if="tool === 'treemap'" :packages="visiblePackages" :classes="visibleClasses" :thresholds="data.thresholds" />
        <MetricScatter v-else :packages="visiblePackages" :thresholds="data.thresholds" />
      </Modal>
    </template>
  </Layout>
</template>
