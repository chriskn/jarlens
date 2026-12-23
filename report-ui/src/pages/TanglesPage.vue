<script setup lang="ts">
import { SORT_HELP, type HelpBlock } from '../help';
import type { GridApi, IRowNode } from 'ag-grid-community';
import Icon from '../components/Icon.vue';
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import DataGrid from '../components/DataGrid.vue';
import DsmMatrix from '../components/DsmMatrix.vue';
import FoldPanel from '../components/FoldPanel.vue';
import Layout from '../components/Layout.vue';
import Modal from '../components/Modal.vue';
import { columnKeys, DataError, guard, loadManifest, loadRows, loadScript, loadShardRows, shardOf, type Row } from '../data/loader';
import { internalOf } from '../dsmCells';
import { DSM_HELP } from '../dsmHelp';
import { columnsFor } from '../grid';
import { link, parseParams } from '../links';
import { dependenciesToCut, fromPackages, levelTabs, openingLevel, tangleTitle, type TangleLevel } from '../tanglesModel';

const loaded = guard(() => ({
  tangles: loadRows('tangles', 'tangles'),
  members: loadRows('tangle-members', 'tangleMembers'),
  backEdges: loadRows('tangle-back-edges', 'tangleBackEdges'),
  nodes: loadRows('nodes', 'nodes'),
  packageDependencies: loadRows('package-dependencies', 'dependencies'),
  manifest: loadManifest(),
  keys: {
    tangles: columnKeys('tangles'),
    members: columnKeys('tangle-members'),
    classDependencies: columnKeys('class-dependencies')
  }
}));
const data = loaded.value;

// The class dependencies come by the package of the source class; what a selection needs is loaded when it is made.
const classDependencies = ref<Row[]>([]);
const loadedPackages = ref<ReadonlySet<string>>(new Set());
const loadError = ref<string>();
async function loadDependenciesOf(packages: string[]) {
  const wanted = [...new Set(packages)].filter((p) => !loadedPackages.value.has(p));
  const entries = wanted.flatMap((p) => shardOf(data?.manifest.classDependencies ?? [], p) ?? []);
  try {
    const rows = await loadShardRows(entries.flatMap((e) => e.keys), 'dependencies');
    loadedPackages.value = new Set([...loadedPackages.value, ...wanted]);
    classDependencies.value = [...classDependencies.value, ...rows];
    loadError.value = undefined;
  } catch (e) {
    if (!(e instanceof DataError)) throw e;
    loadError.value = e.message;
  }
}

// a link names the tangle to open: its tab opens and its row is selected, else the first row of the first tab
let linked: string | undefined = parseParams(window.location.search).tangle;
const tabs = computed(() => (data ? levelTabs(data.tangles) : []));
const level = ref<TangleLevel | undefined>(data ? openingLevel(data.tangles, linked) : undefined);
const selected = ref<string>();
const tangleRows = computed(() => data?.tangles.filter((t) => t.level === level.value) ?? []);

function openLevel(next: TangleLevel) {
  level.value = next;
  selected.value = undefined;
}
// The list selects its first row, or the linked one, when it is built: on opening and on every change of the tab.
function onReady(grid: GridApi) {
  pickRow(grid);
  // the grid may sort and lay out after it is ready: what is not selected by then is picked again
  requestAnimationFrame(() => {
    if (grid.isDestroyed() || grid.getSelectedNodes().length > 0) return;
    pickRow(grid);
  });
}
function pickRow(grid: GridApi) {
  let node: IRowNode | undefined;
  grid.forEachNode((n) => { if (linked !== undefined && (n.data as Row | undefined)?.id === linked) node = n; });
  linked = undefined;
  node ??= grid.getDisplayedRowAtIndex(0) ?? undefined;
  if (node) {
    grid.setNodesSelected({ nodes: [node], newValue: true, source: 'api' });
    // the first row is in view already, and a scroll before the list has its height would hide it under the header
    if (node.rowIndex) void nextTick(() => grid.ensureNodeVisible(node));
  }
  selected.value = node ? String((node.data as Row).id) : undefined;
  void nextTick(measure);
}
function select(row: object | null) {
  selected.value = row ? String((row as Row).id) : undefined;
  // below each other the details are out of view: a choice brings them up
  if (stacked.value) void nextTick(() => details.value?.scrollIntoView({ block: 'start', behavior: 'smooth' }));
}

const showDsm = ref(false);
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

const tangle = computed(() => data?.tangles.find((c) => c.id === selected.value));
const members = computed(() => data?.members.filter((r) => r.tangle === selected.value) ?? []);
const backEdges = computed(() => data?.backEdges.filter((r) => r.tangle === selected.value) ?? []);

// A back edge between packages stands for class dependencies: those are what a developer has to cut.
const packageOf = computed(() => new Map((data?.nodes ?? []).filter((n) => n.level === 'class').map((n) => [String(n.name), String(n.package)])));
// A member or an edge end is a package or a class name; the package it belongs to names its shard.
const packageNamed = (name: unknown): string => packageOf.value.get(String(name)) ?? String(name);

// The table of the dependencies to cut waits for the shards of the packages the listed back edges start in.
const needed = computed(() => (tangle.value ? fromPackages(String(tangle.value.level), backEdges.value, packageOf.value) : []));
const waiting = computed(() => needed.value.some((p) => !loadedPackages.value.has(p)));
watch(needed, (packages) => void loadDependenciesOf(packages), { immediate: true });
const cuts = computed(() => (tangle.value && !waiting.value ? dependenciesToCut(String(tangle.value.level), backEdges.value, classDependencies.value as Row[], packageOf.value) : []));

const LIST_WIDTHS: Record<string, number> = { size: 105, parentChildOnly: 90, backEdgeTotal: 110 };
const listColumns = data ? columnsFor(data.keys.tangles, data.tangles, { file: 'tangles', hide: ['level', 'cycles', 'hubs', 'backEdges', 'backEdgeClassDependencies', 'members'] }).map((column) => {
  const key = String(column.colId);
  // the biggest tangles first, and among equal ones those with the most dependencies to cut
  if (key === 'size') Object.assign(column, { sort: 'desc', sortIndex: 0 });
  if (key === 'backEdgeTotal') Object.assign(column, { sort: 'desc', sortIndex: 1 });
  if (key === 'id') return { ...column, flex: 1, minWidth: 110 };
  return key in LIST_WIDTHS ? { ...column, width: LIST_WIDTHS[key], flex: undefined } : column;
}) : [];
const memberColumns = data ? columnsFor(data.keys.members, data.members, { file: 'tangle-members', hide: ['tangle'] }) : [];
const CUT_WIDTHS: Record<string, number> = { type: 120, weight: 80 };
const cutColumns = computed(() => {
  if (!data) return [];
  const first = ['from', 'to', 'type', 'weight'].filter((k) => data.keys.classDependencies.includes(k));
  const rest = data.keys.classDependencies.filter((k) => !first.includes(k));
  const defs = columnsFor([...first, ...rest], cuts.value, {
    file: 'class-dependencies',
    links: { from: { page: 'metrics', param: 'class' }, to: { page: 'metrics', param: 'class' } },
    hide: rest,
    share: ['from', 'to']
  });
  return defs.map((column) => (String(column.colId) in CUT_WIDTHS ? { ...column, width: CUT_WIDTHS[String(column.colId)] } : column));
});

const HELP: HelpBlock[] = [
  {
    heading: 'What a tangle is',
    text: 'A tangle is a set of packages or classes that depend on each other in a cycle, so none can be understood, tested or changed alone. The tabs split them into package and class tangles, and the list shows those of one tab, the biggest first and among equal ones those with the most dependencies to cut. The first one is selected when the page opens, and the arrow keys move through the list.'
  },
  {
    heading: 'Dependencies to cut first',
    text: 'The title of the selected tangle gives its size, its cycles and its dependencies to cut, for packages also the class dependencies behind them. The table lists up to ten of them, first those from a more stable to a less stable member. The tangle is acyclic only when all dependencies counted in the title are cut, and in a large tangle the listed ones are only a start.'
  },
  {
    heading: 'What a row says',
    text: 'Each row is a class dependency. For a package tangle it lies behind one of the package dependencies to cut, so the table names the classes to change. Type is the strongest kind of the dependency, from inheritance to a plain use, and Weight is the number of members of the first class that name the second.'
  },
  {
    heading: 'Members, DSM and Graph',
    text: 'A low weight and a plain use are the cheapest to cut. The members of the tangle are folded at the end, and a click on their title opens them. DSM opens the Dependency Structure Matrix of the tangle and Graph shows it in the graph.'
  },
  SORT_HELP
];

const dsmFilter = computed(() => {
  const names = members.value.map((m) => String(m.member));
  return tangle.value?.level === 'class' ? { classes: names } : { packages: names };
});

const cutsOpen = ref(true);
const membersOpen = ref(false);

// Side by side the list is as high as the window leaves room, and sticky. Below each other it shows at most six rows.
const ROW = 40;
const STACKED_ROWS = 6;
const BOTTOM_GAP = 16;
const split = ref<HTMLElement>();
const details = ref<HTMLElement>();
const stacked = ref(false);
const listHeight = ref('420px');
function measure() {
  const box = split.value;
  if (!box) return;
  stacked.value = getComputedStyle(box).gridTemplateColumns.trim().split(/\s+/).length < 2;
  // the header wraps its names to up to three lines
  const header = Math.max(ROW, box.querySelector<HTMLElement>('.list .ag-header')?.offsetHeight ?? 0);
  const own = tangleRows.value.length * ROW + header + 2;
  if (stacked.value) {
    listHeight.value = `${Math.min(own, STACKED_ROWS * ROW + header + 2)}px`;
    return;
  }
  const top = box.getBoundingClientRect().top + window.scrollY;
  listHeight.value = `${Math.max(2 * ROW, Math.min(own, window.innerHeight - top - BOTTOM_GAP))}px`;
}
let observer: ResizeObserver | undefined;
onMounted(() => {
  window.addEventListener('resize', measure);
  observer = new ResizeObserver(measure);
  observer.observe(document.body);
  measure();
});
onBeforeUnmount(() => {
  window.removeEventListener('resize', measure);
  observer?.disconnect();
});
</script>

<template>
  <Layout page="tangles" wide title="Tangles" :error="loaded.error" :help="HELP">
    <template v-if="data">
      <div class="page">
        <div class="tabs" role="tablist">
          <button v-for="t in tabs" :key="t.level" type="button" role="tab" class="tab" :class="{ on: t.level === level }" :aria-selected="t.level === level" @click="openLevel(t.level)">
            <span><span class="name">{{ t.label }}</span> <span class="count">{{ t.count }}</span></span>
          </button>
        </div>
        <p v-if="tabs.length === 0" class="muted">No tangles found</p>
        <div v-else ref="split" class="split">
          <div class="list" :style="{ height: listHeight }">
            <DataGrid :key="level" :rows="tangleRows" :columns="listColumns" empty="No tangles found" selectable list @ready="onReady" @select="select" />
          </div>
          <div ref="details" class="details">
            <template v-if="tangle">
              <h2 class="title">{{ tangleTitle(tangle) }}</h2>
              <div class="actions">
                <button type="button" class="btn-tool" title="Open DSM of this tangle" aria-label="Open DSM of this tangle" :disabled="opening" @click="openDsm"><Icon name="dsm" />{{ opening ? 'Opening DSM ...' : 'DSM' }}</button>
                <a class="btn-tool" :href="link('graph', { tangle: selected })" title="Show this tangle in the graph" aria-label="Show this tangle in the graph"><Icon name="graph" />Graph</a>
              </div>
              <FoldPanel title="Dependencies to cut first" what="table" :open="cutsOpen" @toggle="cutsOpen = !cutsOpen">
                <template #title><span class="muted">({{ tangle.backEdgeTotal }} in total, {{ backEdges.length }} listed)</span></template>
                <p v-if="loadError" role="alert">{{ loadError }}</p>
                <p v-else-if="waiting" class="muted">Loading the class dependencies ...</p>
                <DataGrid v-else :rows="cuts" :columns="cutColumns" :page-size="10" height="240px" empty="No class dependencies to cut" />
              </FoldPanel>
              <FoldPanel class="members" title="Members" what="table" :open="membersOpen" @toggle="membersOpen = !membersOpen">
                <DataGrid :rows="members" :columns="memberColumns" :page-size="10" height="240px" empty="No members" />
              </FoldPanel>
            </template>
          </div>
        </div>
      </div>

      <Modal v-if="showDsm && selected" full :title="`DSM of ${selected}`" :help="DSM_HELP" help-label="How to read the DSM" @close="showDsm = false">
        <DsmMatrix :nodes="data.nodes" :package-dependencies="data.packageDependencies" :class-dependencies="classDependencies" :filter="dsmFilter" :internal="internal" />
      </Modal>
    </template>
  </Layout>
</template>

<style scoped>
.page { container-type: inline-size; }
.split { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--space-4); align-items: start; }
.list { min-width: 0; }
.details { min-width: 0; scroll-margin-top: var(--space-3); }
.title { margin: 0 0 var(--space-2); }
.actions { display: flex; justify-content: flex-end; gap: var(--space-2); margin-bottom: var(--space-2); }
.members { margin-top: var(--space-3); }
@container (min-width: 1060px) {
  .split { grid-template-columns: 440px minmax(0, 1fr); gap: var(--space-5); }
  .list { position: sticky; top: var(--space-3); }
}
</style>
