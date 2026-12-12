<script setup lang="ts">
import { computed, ref } from 'vue';
import DataGrid from '../components/DataGrid.vue';
import GraphView from '../components/GraphView.vue';
import Layout from '../components/Layout.vue';
import { DataError, guard, loadFile, loadManifest, loadRows, loadShardRows, shardOf, type Row } from '../data/loader';
import { columnsFor } from '../grid';
import {
  ancestorsOf, CLASS_LIMIT, classElements, classLayout, classNote, childrenOf, DRAW_MORE, levelNote, orderClasses, packageElements,
  packageOfClass, pathOf, presetLayout, startId
} from '../graph';
import { link, parseParams } from '../links';
import { relativeName, rootPackage } from '../cells';

// The tree of packages with its aggregated dependencies; the classes of a package come from its shard when it is shown.
const loaded = guard(() => {
  const graph = loadFile('graph') as unknown as { nodes: Row[]; edges: Row[] };
  return {
    nodes: graph.nodes,
    edges: graph.edges,
    manifest: loadManifest(),
    members: loadRows('cycle-members', 'members')
  };
});
const data = loaded.value;
const root = rootPackage();
const text = (value: unknown) => String(value ?? '');

// What is shown: the packages below one package (a level), or the classes of one package.
const viewId = ref(data ? startId(data.nodes) : '');
const mode = ref<'packages' | 'classes'>('packages');
const selected = ref<string>();
const search = ref('');

const classes = ref<Row[]>([]);
const classEdges = ref<Row[]>([]);
const external = ref<Row[]>([]);
const drawnCount = ref(0);
const loadError = ref<string>();
const loading = ref(false);

const nodeById = (id: string) => data?.nodes.find((n) => text(n.id) === id);
const path = computed(() => (data ? pathOf(data.nodes, viewId.value) : []));
const viewNode = computed(() => nodeById(viewId.value));

const children = computed(() => (data ? childrenOf(data.nodes, viewId.value) : []));
const ordered = computed(() => orderClasses(classes.value));
const drawn = computed(() => ordered.value.slice(0, drawnCount.value));
const notDrawn = computed(() => ordered.value.slice(drawnCount.value));

const elements = computed(() =>
  mode.value === 'packages' ? packageElements(children.value, data?.edges ?? []) : classElements(drawn.value, classEdges.value)
);
const layout = computed(() => (mode.value === 'packages' ? presetLayout() : classLayout(drawn.value.length)));
const note = computed(() =>
  mode.value === 'packages'
    ? levelNote(children.value, data?.edges ?? [], Number(viewNode.value?.ownClasses ?? 0))
    : classNote(classes.value.length, drawn.value.length, external.value.length)
);

/** Shows the packages below [id]. */
function showLevel(id: string) {
  viewId.value = id;
  mode.value = 'packages';
  selected.value = undefined;
  loadError.value = undefined;
}

/** Shows the classes of [pkg]; its shard is a script that is loaded now. */
async function showClasses(pkg: string, select?: string) {
  if (!data) return;
  const entry = shardOf(data.manifest.graph, pkg);
  loading.value = true;
  loadError.value = undefined;
  try {
    const keys = entry?.keys ?? [];
    classes.value = await loadShardRows(keys, 'classes');
    classEdges.value = await loadShardRows(keys, 'edges');
    external.value = await loadShardRows(keys, 'external');
    drawnCount.value = Math.min(CLASS_LIMIT, classes.value.length);
    // a class that is asked for (a link from another page) is drawn even if it is not among the first
    const wanted = select ? ordered.value.findIndex((c) => text(c.class) === select) : -1;
    if (wanted >= drawnCount.value) drawnCount.value = wanted + 1;
    viewId.value = pkg;
    mode.value = 'classes';
    selected.value = select;
  } catch (e) {
    if (!(e instanceof DataError)) throw e;
    loadError.value = e.message;
  } finally {
    loading.value = false;
  }
}

/** A package with packages below it opens to them, one with only classes shows its classes. */
function open(id: string) {
  if (mode.value !== 'packages') return;
  const node = nodeById(id);
  if (!node) return;
  if (Number(node.children) > 0) showLevel(id);
  else void showClasses(id);
}

const selectedNode = computed(() => (selected.value && mode.value === 'packages' ? nodeById(selected.value) : undefined));
const selectedClass = computed(() => (selected.value && mode.value === 'classes' ? classes.value.find((c) => text(c.class) === selected.value) : undefined));

function drawMore() {
  drawnCount.value = Math.min(classes.value.length, drawnCount.value + DRAW_MORE);
}
function drawClass(row: object | null) {
  const index = row ? ordered.value.findIndex((c) => c.class === (row as Row).class) : -1;
  if (index >= drawnCount.value) drawnCount.value = index + 1;
  if (row) selected.value = text((row as Row).class);
}

// Links from the other pages: a package or a tangle opens the level that holds it, a class opens its package.
function followLink() {
  if (!data) return;
  const params = parseParams(window.location.search);
  const target = params.focus ?? params.class ?? params.pkg ?? (params.cycle ? text(data.members.find((m) => m.component === params.cycle)?.member) : '');
  if (!target) return;
  if (nodeById(target)) {
    showLevel(text(nodeById(target)?.parent));
    selected.value = target;
  } else {
    void showClasses(packageOfClass(target), target);
  }
}
followLink();

const externalColumns = columnsFor(['class', 'package', 'direction', 'classes', 'cyclic'], [], {});
const notDrawnColumns = columnsFor(['class', 'kind', 'violations', 'ca', 'ce', 'tangle'], [], {});
const rel = (name: unknown) => relativeName(text(name), root);

const HELP = [
  'The graph shows the dependencies of the code one level at a time. A box is a package; the number on an arrow is how many class dependencies run from one package to the other, counting everything below them. A red arrow is part of a tangle, and a red box has a tangle inside.',
  'A box with a blue frame and an arrow sign holds packages: double-click it, or select it and use Open, to go in; the path at the top goes back out. A box without the sign holds classes: Show classes draws them with their dependencies (inheritance, composition, dependency, annotation).',
  'Nothing is cut silently. A package with more classes than fit one picture draws the most important first, tangles, then violations, then coupling; the others are listed below the picture, and Draw more adds them. Dependencies of a class to other packages are listed below the picture too.',
  'The search fades what does not match, by name. From other pages, a link to a package, a class or a tangle opens this page at that place.'
];
</script>

<template>
  <Layout page="graph" wide title="Graph" :error="loaded.error" :help="HELP">
    <template v-if="data">
      <nav class="crumbs" aria-label="Path in the package tree">
        <a href="#" @click.prevent="showLevel('')">all packages</a>
        <template v-for="node in path" :key="text(node.id)"> › <a href="#" @click.prevent="showLevel(text(node.id))">{{ rel(node.id) || text(node.id) }}</a></template>
        <template v-if="mode === 'classes'"> › classes</template>
      </nav>
      <p class="muted note">{{ note }}</p>
      <p v-if="loadError" role="alert">{{ loadError }}</p>
      <p v-if="loading" class="muted">Loading the classes of {{ viewId }} ...</p>

      <div class="tools">
        <label>Search <input v-model="search" type="text" placeholder="regex for names" aria-label="Search" /></label>
        <button v-if="mode === 'packages' && Number(viewNode?.ownClasses ?? 0) > 0" type="button" @click="showClasses(viewId)">Show the {{ viewNode?.ownClasses }} classes of this package</button>
        <button v-if="mode === 'classes'" type="button" @click="showLevel(text(viewNode?.parent))">Back to the packages</button>
      </div>

      <div class="split">
        <GraphView :elements="elements" :layout="layout" :search="search" :selected="selected" @select="selected = $event" @open="open" />
        <aside class="details" aria-label="Selection">
          <template v-if="selectedNode">
            <h3>{{ text(selectedNode.package) }}</h3>
            <dl>
              <dt>Classes</dt><dd>{{ selectedNode.classes }} ({{ selectedNode.ownClasses }} in the package itself)</dd>
              <dt>Violations</dt><dd>{{ selectedNode.violations }}</dd>
              <dt>Ca / Ce</dt><dd>{{ selectedNode.ca }} / {{ selectedNode.ce }}</dd>
              <dt>Instability</dt><dd>{{ selectedNode.instability }}</dd>
              <dt>In a tangle</dt><dd>{{ selectedNode.tangle ? 'yes' : 'no' }}</dd>
            </dl>
            <p class="row">
              <button v-if="Number(selectedNode.children) > 0" type="button" @click="open(text(selectedNode.id))">Open ({{ selectedNode.children }} packages)</button>
              <button v-if="Number(selectedNode.ownClasses) > 0" type="button" @click="showClasses(text(selectedNode.id))">Show classes ({{ selectedNode.ownClasses }})</button>
            </p>
            <p>
              <a :href="link('metrics', { pkg: text(selectedNode.id) })">Metrics</a> ·
              <a :href="link('violations', { pkg: text(selectedNode.id) })">Violations</a>
            </p>
          </template>
          <template v-else-if="selectedClass">
            <h3>{{ text(selectedClass.class) }}</h3>
            <dl>
              <dt>Kind</dt><dd>{{ selectedClass.kind }}</dd>
              <dt>Violations</dt><dd>{{ selectedClass.violations }}</dd>
              <dt>Ca / Ce</dt><dd>{{ selectedClass.ca }} / {{ selectedClass.ce }}</dd>
              <dt>Instability</dt><dd>{{ selectedClass.instability }}</dd>
              <dt>In a tangle</dt><dd>{{ selectedClass.tangle ? 'yes' : 'no' }}</dd>
            </dl>
            <p>
              <a :href="link('metrics', { class: text(selectedClass.class) })">Metrics</a> ·
              <a :href="link('violations', { class: text(selectedClass.class) })">Violations</a>
            </p>
          </template>
          <p v-else class="muted">Select a box to see what it holds. Double-click a package to go in.</p>
        </aside>
      </div>

      <template v-if="mode === 'classes'">
        <template v-if="notDrawn.length > 0">
          <h2>Classes not drawn ({{ notDrawn.length }})</h2>
          <p><button type="button" @click="drawMore">Draw {{ Math.min(DRAW_MORE, notDrawn.length) }} more</button></p>
          <DataGrid :rows="notDrawn" :columns="notDrawnColumns" empty="No more classes" selectable @select="drawClass" />
        </template>
        <template v-if="external.length > 0">
          <h2>Dependencies to other packages ({{ external.length }})</h2>
          <DataGrid :rows="external" :columns="externalColumns" empty="None" />
        </template>
      </template>
    </template>
  </Layout>
</template>

<style scoped>
.crumbs { margin-bottom: var(--space-2); }
.note { margin-bottom: var(--space-2); }
.tools { display: flex; flex-wrap: wrap; gap: var(--space-3); align-items: center; margin-bottom: var(--space-2); }
.tools input { font: inherit; background: var(--surface); color: var(--text); border: 1px solid var(--border-strong); border-radius: var(--radius); padding: var(--space-1) var(--space-2); }
.split { display: grid; grid-template-columns: minmax(0, 1fr) 300px; gap: var(--space-3); align-items: start; }
.details { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); padding: var(--space-3); }
.details h3 { overflow-wrap: anywhere; }
dl { display: grid; grid-template-columns: auto 1fr; gap: 2px var(--space-3); margin: 0 0 var(--space-2); }
dt { color: var(--text-muted); }
dd { margin: 0; }
.row { display: flex; flex-wrap: wrap; gap: var(--space-2); }
@media (max-width: 1000px) { .split { grid-template-columns: minmax(0, 1fr); } }
</style>
