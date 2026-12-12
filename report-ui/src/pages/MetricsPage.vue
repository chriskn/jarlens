<script setup lang="ts">
import { computed, ref } from 'vue';
import DataGrid, { type ColumnGroup } from '../components/DataGrid.vue';
import DsmMatrix from '../components/DsmMatrix.vue';
import MetricScatter from '../components/MetricScatter.vue';
import Modal from '../components/Modal.vue';
import MetricHeatmap from '../components/MetricHeatmap.vue';
import MetricTreemap from '../components/MetricTreemap.vue';
import Layout from '../components/Layout.vue';
import { COLUMNS } from '../data/columns';
import { guard, loadFile, loadRows, type Row } from '../data/loader';
import { columnsFor } from '../grid';
import { link, parseParams } from '../links';
import { countViolations, methodKey } from '../violationCounts';

// Every table gets a Violations column: the number of violations of the package, class or method, linking to them.
const counts = guard(() => countViolations(loadRows('violations', 'violations'))).value;
const withCount = (rows: Row[], count: (row: Row) => number): Row[] => rows.map((row) => ({ ...row, violations: count(row) }));

const loaded = guard(() => ({
  packages: withCount(loadRows('packages', 'packages'), (r) => counts?.byPackage.get(String(r.package)) ?? 0),
  classes: withCount(loadRows('classes', 'classes'), (r) => counts?.byClass.get(String(r.class)) ?? 0),
  methods: withCount(loadRows('methods', 'methods'), (r) => counts?.byMethod.get(methodKey(r.class, r.method, r.descriptor)) ?? 0),
  thresholds: (loadFile('summary') as unknown as { thresholds: Record<string, string> }).thresholds,
  groups: (loadFile('legend') as unknown as { groups: Record<'packages' | 'classes' | 'methods', ColumnGroup[]> }).groups,
  nodes: loadRows('nodes', 'nodes'),
  packageDependencies: loadRows('package-dependencies', 'dependencies'),
  classDependencies: loadRows('class-dependencies', 'dependencies')
}));
const data = loaded.value;

const params = parseParams(window.location.search);
const selectedPackage = ref<string | undefined>(params.pkg ?? (params.class ? String(data?.classes.find((c) => c.class === params.class)?.package ?? '') || undefined : undefined));
const selectedClass = ref<string | undefined>(params.class);

// Selecting a package sets the column filter of the class grid; selecting a class sets that of the method grid.
// The filter shows in the column header and can be changed there like any other.
const classGrid = ref<InstanceType<typeof DataGrid>>();
const methodGrid = ref<InstanceType<typeof DataGrid>>();
const classCount = computed(() => (data?.classes ?? []).filter((c) => !selectedPackage.value || c.package === selectedPackage.value).length);
const methodCount = computed(() => (data?.methods ?? []).filter((m) => !selectedClass.value || m.class === selectedClass.value).length);
const applyPackage = () => classGrid.value?.filterColumn('package', selectedPackage.value ?? null);
const applyClass = () => methodGrid.value?.filterColumn('class', selectedClass.value ?? null);

const after = (keys: readonly string[], key: string) => [...keys.slice(0, keys.indexOf(key) + 1), 'violations', ...keys.slice(keys.indexOf(key) + 1)];
const packageColumns = data ? columnsFor(after(COLUMNS.packages.keys, 'package'), data.packages, {
  file: 'packages',
  links: { package: { page: 'violations', param: 'pkg' } },
  counts: { violations: (r) => link('violations', { pkg: String(r.package) }) }
}) : [];
const classColumns = data ? columnsFor(after(COLUMNS.classes.keys, 'package'), data.classes, {
  file: 'classes',
  links: { class: { page: 'violations', param: 'class' } },
  counts: { violations: (r) => link('violations', { class: String(r.class) }) }
}) : [];
const methodColumns = data ? columnsFor(after(COLUMNS.methods.keys, 'method'), data.methods, {
  file: 'methods',
  links: { package: { page: 'metrics', param: 'pkg' }, class: { page: 'metrics', param: 'class' } },
  counts: { violations: (r) => link('violations', { class: String(r.class), method: String(r.method) }) }
}) : [];
// The derived column is not in the legend groups of the files, so it gets a group of its own.
const withFindings = (groups: readonly ColumnGroup[]): ColumnGroup[] => [...groups, ['Findings', ['violations']]];

function pickPackage(row: object | null) {
  selectedPackage.value = row ? String((row as Row).package) : undefined;
  selectedClass.value = undefined;
  applyPackage();
  applyClass();
}
function pickClass(row: object | null) {
  selectedClass.value = row ? String((row as Row).class) : undefined;
  applyClass();
}

const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

type Tool = 'dsm' | 'treemap' | 'scatter' | 'heatmap';
const tool = ref<Tool | undefined>();
const packageGrid = ref<InstanceType<typeof DataGrid>>();
// The tools work on the packages that pass the filter of the table, as the buttons of the old report did.
const visiblePackages = ref<Row[]>([]);
const visibleNames = computed(() => visiblePackages.value.map((p) => String(p.package)));
const visibleClasses = computed(() => (data?.classes ?? []).filter((c) => visibleNames.value.includes(String(c.package))));
function open(which: Tool) {
  visiblePackages.value = (packageGrid.value?.visibleRows() ?? data?.packages ?? []) as Row[];
  tool.value = which;
}
const TITLES: Record<Tool, string> = { dsm: 'Dependency Structure Matrix', treemap: 'Treemap', scatter: 'Scatter plot', heatmap: 'Heatmap' };
</script>

<template>
  <Layout page="metrics" title="Metrics" :error="loaded.error">
    <template v-if="data">
      <h2>Packages ({{ data.packages.length }})</h2>
      <DataGrid ref="packageGrid" :rows="data.packages" :columns="packageColumns" :groups="withFindings(data.groups.packages)" height="240px" empty="No packages" selectable @select="pickPackage">
        <template #toolbar>
          <button type="button" title="Dependency Structure Matrix of the visible packages" @click="open('dsm')">Open DSM</button>
          <button type="button" title="Treemap of the classes of the visible packages" @click="open('treemap')">Treemap</button>
          <button type="button" title="Scatter plot of the visible packages" @click="open('scatter')">Scatter</button>
          <button type="button" title="Heatmap of the visible packages" @click="open('heatmap')">Heatmap</button>
        </template>
      </DataGrid>

      <h2>Classes <span class="muted">{{ selectedPackage ? `in ${selectedPackage}` : '' }} ({{ classCount }})</span></h2>
      <DataGrid ref="classGrid" :rows="data.classes" :columns="classColumns" @ready="applyPackage" :groups="withFindings(data.groups.classes)" height="300px" empty="No classes" selectable @select="pickClass" />

      <h2>Methods <span class="muted">{{ selectedClass ? `of ${selectedClass}` : '' }} ({{ methodCount }})</span></h2>
      <DataGrid ref="methodGrid" :rows="data.methods" :columns="methodColumns" @ready="applyClass" :groups="withFindings(data.groups.methods)" height="300px" empty="No methods" />
      <p v-if="selectedClass"><a :href="link('violations', { class: selectedClass })">Violations of this class</a></p>

      <Modal v-if="tool" :title="`${TITLES[tool]}: ${visiblePackages.length} packages`" @close="tool = undefined">
        <DsmMatrix v-if="tool === 'dsm'" :nodes="data.nodes" :package-dependencies="data.packageDependencies" :class-dependencies="data.classDependencies" :filter="{ packages: visibleNames }" />
        <MetricTreemap v-else-if="tool === 'treemap'" :packages="visiblePackages" :classes="visibleClasses" :thresholds="data.thresholds" />
        <MetricScatter v-else-if="tool === 'scatter'" :packages="visiblePackages" :thresholds="data.thresholds" />
        <MetricHeatmap v-else :packages="visiblePackages" :classes="visibleClasses" />
      </Modal>
    </template>
  </Layout>
</template>
