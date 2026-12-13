<script setup lang="ts">
import { SORT_HELP, type HelpBlock } from '../help';
import { plural } from '../format';
import Icon from '../components/Icon.vue';
import { computed, nextTick, ref } from 'vue';
import DataGrid from '../components/DataGrid.vue';
import DsmMatrix from '../components/DsmMatrix.vue';
import Layout from '../components/Layout.vue';
import Modal from '../components/Modal.vue';
import { columnKeys, DataError, guard, loadManifest, loadRows, loadScript, loadShardRows, shardOf, type Row } from '../data/loader';
import { internalOf } from '../dsmCells';
import { DSM_HELP } from '../dsmHelp';
import { columnsFor } from '../grid';
import { link, parseParams } from '../links';

const loaded = guard(() => ({
  components: loadRows('tangles', 'tangles'),
  members: loadRows('tangle-members', 'tangleMembers'),
  backEdges: loadRows('tangle-back-edges', 'tangleBackEdges'),
  nodes: loadRows('nodes', 'nodes'),
  packageDependencies: loadRows('package-dependencies', 'dependencies'),
  manifest: loadManifest(),
  keys: {
    components: columnKeys('tangles'),
    members: columnKeys('tangle-members'),
    backEdges: columnKeys('tangle-back-edges'),
    classDependencies: columnKeys('class-dependencies')
  }
}));
const data = loaded.value;

// The class dependencies come by the package of the source class; what a selection needs is loaded when it is made.
const classDependencies = ref<Row[]>([]);
const loadedPackages = new Set<string>();
const loadError = ref<string>();
async function loadDependenciesOf(packages: string[]) {
  const wanted = [...new Set(packages)].filter((p) => !loadedPackages.has(p));
  const entries = wanted.flatMap((p) => shardOf(data?.manifest.classDependencies ?? [], p) ?? []);
  try {
    const rows = await loadShardRows(entries.flatMap((e) => e.keys), 'dependencies');
    wanted.forEach((p) => loadedPackages.add(p));
    classDependencies.value = [...classDependencies.value, ...rows];
    loadError.value = undefined;
  } catch (e) {
    if (!(e instanceof DataError)) throw e;
    loadError.value = e.message;
  }
}

const selected = ref<string | undefined>(parseParams(window.location.search).cycle);
const selectedEdge = ref<Row | undefined>();
const showDsm = ref(false);
function select(row: object | null) {
  selected.value = row ? String((row as Row).id) : undefined;
  selectedEdge.value = undefined;
}
async function selectEdge(row: object | null) {
  selectedEdge.value = (row as Row | null) ?? undefined;
  if (selectedEdge.value) {
    await loadDependenciesOf([packageNamed(selectedEdge.value.from)]);
  }
}
// The diagonal of the DSM needs the internal coupling; packages.js and classes.js are loaded when the DSM opens.
const internal = ref<ReadonlyMap<string, number>>(new Map());
async function loadInternal() {
  try {
    const [packages, classes] = await Promise.all([loadScript('packages'), loadScript('classes')]);
    internal.value = internalOf(packages.packages as Row[], classes.classes as Row[]);
  } catch (e) {
    if (!(e instanceof DataError)) throw e;
    loadError.value = e.message;
  }
}
// While the DSM loads and is built, the button says so; the browser must paint that before the matrix blocks the page.
const opening = ref(false);
async function openDsm() {
  opening.value = true;
  await new Promise<void>((resolve) => requestAnimationFrame(() => resolve()));
  await Promise.all([loadDependenciesOf(members.value.map((m) => packageNamed(m.member))), loadInternal()]);
  showDsm.value = true;
  await nextTick();
  opening.value = false;
}

const component = computed(() => data?.components.find((c) => c.id === selected.value));
const members = computed(() => data?.members.filter((r) => r.tangle === selected.value) ?? []);
const backEdges = computed(() => data?.backEdges.filter((r) => r.tangle === selected.value) ?? []);

// A back edge between packages stands for class dependencies: those are what a developer has to cut.
const packageOf = computed(() => new Map((data?.nodes ?? []).filter((n) => n.level === 'class').map((n) => [String(n.name), String(n.package)])));
// A member or an edge end is a package or a class name; the package it belongs to names its shard.
const packageNamed = (name: unknown): string => packageOf.value.get(String(name)) ?? String(name);
const breakout = computed<Row[]>(() => {
  const edge = selectedEdge.value;
  if (!edge || !data) return [];
  const level = component.value?.level;
  return classDependencies.value.filter((d) =>
    level === 'class'
      ? d.from === edge.from && d.to === edge.to
      : packageOf.value.get(String(d.from)) === edge.from && packageOf.value.get(String(d.to)) === edge.to
  );
});

const componentColumns = data ? columnsFor(data.keys.components, data.components, { file: 'tangles', hide: ['hubs', 'backEdges', 'members'] }) : [];
// the biggest tangles first, and among equal ones those with the most dependencies to cut
for (const column of componentColumns) {
  if (column.colId === 'size') Object.assign(column, { sort: 'desc', sortIndex: 0 });
  if (column.colId === 'backEdgeTotal') Object.assign(column, { sort: 'desc', sortIndex: 1 });
}

const HELP: HelpBlock[] = [
  {
    heading: 'What a tangle is',
    text: 'A tangle is a set of packages or classes that depend on each other in a cycle, so none can be understood, tested or changed alone. The table lists them, the biggest first, and among equal ones those with the most dependencies to cut.'
  },
  {
    heading: 'Dependencies to cut first',
    text: 'Select a tangle to see its members and its dependencies to cut first. These run against the direction of the others, from a more stable to a less stable member. Cutting or reversing them makes the tangle acyclic.'
  },
  {
    heading: 'Behind a dependency',
    text: 'Select one of these dependencies to see what is behind it: for a package tangle the class dependencies between the two packages, which are the ones to cut or move. The button Open DSM of this tangle opens its Dependency Structure Matrix.'
  },
  SORT_HELP
];
const memberColumns = data ? columnsFor(data.keys.members, data.members, { file: 'tangle-members' }) : [];
const edgeColumns = data ? columnsFor(data.keys.backEdges, data.backEdges, { file: 'tangle-back-edges' }) : [];
const breakoutColumns = data ? columnsFor(data.keys.classDependencies, [], {
  file: 'class-dependencies',
  links: { from: { page: 'metrics', param: 'class' }, to: { page: 'metrics', param: 'class' } }, hide: ['tangle', 'cyclic']
}) : [];

const dsmFilter = computed(() => {
  const names = members.value.map((m) => String(m.member));
  return component.value?.level === 'class' ? { classes: names } : { packages: names };
});
</script>

<template>
  <Layout page="tangles" wide title="Tangles" :error="loaded.error" :help="HELP">
    <template v-if="data">
      <DataGrid :rows="data.components" :columns="componentColumns" height="200px" empty="No tangles found" selectable @select="select" />

      <template v-if="selected && component">
        <h2>{{ selected }}: {{ plural(Number(component.size), String(component.level), component.level === 'class' ? 'classes' : 'packages') }}</h2>
        <p>
          <button type="button" class="btn-tool" :disabled="opening" @click="openDsm"><Icon name="dsm" />{{ opening ? 'Opening DSM ...' : 'Open DSM of this tangle' }}</button>
          <a class="btn-tool gap" :href="link('graph', { cycle: selected })"><Icon name="graph" />Show this tangle in the graph</a>
        </p>
        <div class="two">
          <div>
            <h3>Members</h3>
            <DataGrid :rows="members" :columns="memberColumns" height="240px" empty="No members" />
          </div>
          <div>
            <h3>Dependencies to cut first <span class="muted">({{ component.backEdgeTotal }} in total, {{ backEdges.length }} listed)</span></h3>
            <DataGrid :rows="backEdges" :columns="edgeColumns" height="240px" empty="No back edges" selectable @select="selectEdge" />
          </div>
        </div>

        <section v-if="selectedEdge" class="card breakout">
          <h3>{{ selectedEdge.from }} → {{ selectedEdge.to }}</h3>
          <p class="muted">
            <template v-if="component.level === 'package'">The {{ breakout.length }} class dependencies behind this package dependency. Cut or move these.</template>
            <template v-else>This class dependency lies inside the tangle.</template>
          </p>
          <DataGrid :rows="breakout" :columns="breakoutColumns" height="200px" empty="No class dependencies behind this edge" :page-size="5" />
        </section>
        <p v-else class="muted">Select a dependency to see the class dependencies behind it.</p>
        <p v-if="loadError" role="alert">{{ loadError }}</p>
      </template>

      <Modal v-if="showDsm && selected" full :title="`DSM of ${selected}`" :help="DSM_HELP" help-label="How to read the DSM" @close="showDsm = false">
        <DsmMatrix :nodes="data.nodes" :package-dependencies="data.packageDependencies" :class-dependencies="classDependencies" :filter="dsmFilter" :internal="internal" />
      </Modal>
    </template>
  </Layout>
</template>

<style scoped>
.two { display: grid; grid-template-columns: repeat(auto-fit, minmax(360px, 1fr)); gap: var(--space-3); }
h3 { margin: var(--space-3) 0 var(--space-2); }
.gap { margin-left: var(--space-3); }
.breakout { margin-top: var(--space-3); }
</style>
