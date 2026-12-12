<script setup lang="ts">
import { computed, ref } from 'vue';
import DataGrid from '../components/DataGrid.vue';
import DsmMatrix from '../components/DsmMatrix.vue';
import Layout from '../components/Layout.vue';
import Modal from '../components/Modal.vue';
import { COLUMNS } from '../data/columns';
import { guard, loadRows, type Row } from '../data/loader';
import { columnsFor } from '../grid';
import { link, parseParams } from '../links';

const loaded = guard(() => ({
  components: loadRows('cycle-components', 'components'),
  members: loadRows('cycle-members', 'members'),
  backEdges: loadRows('cycle-back-edges', 'backEdges'),
  nodes: loadRows('nodes', 'nodes'),
  packageDependencies: loadRows('package-dependencies', 'dependencies'),
  classDependencies: loadRows('class-dependencies', 'dependencies')
}));
const data = loaded.value;

const selected = ref<string | undefined>(parseParams(window.location.search).cycle);
const selectedEdge = ref<Row | undefined>();
const showDsm = ref(false);
function select(row: object | null) {
  selected.value = row ? String((row as Row).id) : undefined;
  selectedEdge.value = undefined;
}
function selectEdge(row: object | null) {
  selectedEdge.value = (row as Row | null) ?? undefined;
}

const component = computed(() => data?.components.find((c) => c.id === selected.value));
const members = computed(() => data?.members.filter((r) => r.component === selected.value) ?? []);
const backEdges = computed(() => data?.backEdges.filter((r) => r.component === selected.value) ?? []);

// A back edge between packages stands for class dependencies: those are what a developer has to cut.
const packageOf = computed(() => new Map((data?.nodes ?? []).filter((n) => n.level === 'class').map((n) => [String(n.name), String(n.package)])));
const breakout = computed<Row[]>(() => {
  const edge = selectedEdge.value;
  if (!edge || !data) return [];
  const level = component.value?.level;
  return data.classDependencies.filter((d) =>
    level === 'class'
      ? d.from === edge.from && d.to === edge.to
      : packageOf.value.get(String(d.from)) === edge.from && packageOf.value.get(String(d.to)) === edge.to
  );
});

const componentColumns = data ? columnsFor(COLUMNS['cycle-components'].keys, data.components, { file: 'cycle-components', hide: ['hubs', 'backEdges', 'members'] }) : [];
const memberColumns = data ? columnsFor(COLUMNS['cycle-members'].keys, data.members, { file: 'cycle-members' }) : [];
const edgeColumns = data ? columnsFor(COLUMNS['cycle-back-edges'].keys, data.backEdges, { file: 'cycle-back-edges' }) : [];
const breakoutColumns = data ? columnsFor(COLUMNS['class-dependencies'].keys, data.classDependencies, {
  file: 'class-dependencies',
  links: { from: { page: 'metrics', param: 'class' }, to: { page: 'metrics', param: 'class' } }, hide: ['component', 'cyclic']
}) : [];

const dsmFilter = computed(() => {
  const names = members.value.map((m) => String(m.member));
  return component.value?.level === 'class' ? { classes: names } : { packages: names };
});
</script>

<template>
  <Layout page="tangles" title="Tangles" :error="loaded.error">
    <template v-if="data">
      <p class="muted">
        A tangle is a set of packages or classes that depend on each other in a cycle. Select one to see its members and the dependencies to cut first
        (those against the instability direction come first). Cutting them makes the tangle acyclic.
      </p>
      <DataGrid :rows="data.components" :columns="componentColumns" height="200px" empty="No tangles found" selectable @select="select" />

      <template v-if="selected && component">
        <h2>{{ selected }}: {{ component.size }} {{ component.level }}s</h2>
        <p>
          <button type="button" @click="showDsm = true">Open DSM of this tangle</button>
          <a class="gap" :href="link('graph', { cycle: selected })">Show this tangle in the graph</a>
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
            <template v-if="component.level === 'package'">The {{ breakout.length }} class dependencies behind this package dependency; cut or move these.</template>
            <template v-else>This class dependency closes the cycle.</template>
          </p>
          <DataGrid :rows="breakout" :columns="breakoutColumns" height="200px" empty="No class dependencies behind this edge" :page-size="5" />
        </section>
        <p v-else class="muted">Select a dependency to see the class dependencies behind it.</p>
      </template>

      <Modal v-if="showDsm && selected" :title="`DSM of ${selected}`" @close="showDsm = false">
        <DsmMatrix :nodes="data.nodes" :package-dependencies="data.packageDependencies" :class-dependencies="data.classDependencies" :filter="dsmFilter" />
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
