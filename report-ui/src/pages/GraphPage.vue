<script setup lang="ts">
import { SORT_HELP, type HelpBlock } from '../help';
import Icon from '../components/Icon.vue';
import { computed, onBeforeUnmount, onMounted, reactive, ref, shallowRef, watch } from 'vue';
import DataGrid from '../components/DataGrid.vue';
import GraphControls, { type GraphOptions, type SearchResult } from '../components/GraphControls.vue';
import GraphView from '../components/GraphView.vue';
import Layout from '../components/Layout.vue';
import { DataError, guard, loadFile, loadManifest, loadRows, loadScript, loadShardRows, shardOf, type Row } from '../data/loader';
import { columnsFor } from '../grid';
import {
  ancestorsOf, childrenOf, initialDrawCount, itemsOf, layoutOptions, levelNote, linksOfElements, orderClasses, packageOfClass, pathOf, presetLayout, startId
} from '../graph';
import { canUnfold, levelWithUnfolded, unfoldable, unfoldCost, planUnfoldAll, type Shard } from '../graphUnfold';
import { DEFAULTS, graphBudget, tuning } from '../graphBudget';
import { computeView } from '../graphFilters';
import { compileQuery, indexOf, matchesQuery, search, type Entry } from '../graphSearch';
import { link, parseParams } from '../links';
import { relativeName, rootPackage } from '../cells';

// The tree of packages with its aggregated dependencies; the classes of a package come from its shard when it is shown.
const loaded = guard(() => {
  const graph = loadFile('graph') as unknown as { nodes: Row[]; edges: Row[]; pairs?: Row[] };
  return {
    nodes: graph.nodes,
    edges: graph.edges,
    pairs: graph.pairs ?? [],
    manifest: loadManifest(),
    members: loadRows('tangle-members', 'tangleMembers')
  };
});
const data = loaded.value;
const root = rootPackage();
const text = (value: unknown) => String(value ?? '');

// What is shown: one level, the children of a package. A package holds packages and classes alike (a composite):
// its packages and its own classes stand side by side, and a package unfolds in place to the same.
const start = data ? startId(data.nodes) : '';
const viewId = ref(start);
const selected = ref<string>();
const options = reactive<GraphOptions>({
  search: '', searchScope: 'all', searchMode: 'dim', topPercent: 100, focusDepth: 0, hideIsolated: false, highlightCycles: true, highlightTop5: false, hideInternal: false
});
const budget = ref(graphBudget());
const compiled = computed(() => compileQuery(options.search, options.searchScope));

// the search looks at every package and class of the JAR, not only at the picture; the list comes from data/nodes.js,
// loaded when the first text is typed
const RESULT_LIMIT = 50;
const searchIndex = shallowRef<Entry[]>();
const indexError = ref('');
watch(() => options.search, (value) => {
  if (value.trim() === '' || searchIndex.value || indexError.value) return;
  loadScript('nodes').then((file) => {
    searchIndex.value = indexOf(file.nodes as Row[], start);
  }).catch((e: unknown) => {
    if (!(e instanceof DataError)) throw e;
    indexError.value = e.message;
  });
});

// the classes of the package of the level (all of them), and how many are drawn
const classes = ref<Row[]>([]);
const levelShard = shallowRef<Shard>({ classes: [], edges: [], external: [], dependencies: [] });
const drawnCount = ref(0);
const loadError = ref<string>();
const loading = ref(false);
// the first picture waits for the shard of the start level: drawn without its classes, the packages would move when they arrive
const ready = ref(false);

const nodeById = (id: string) => data?.nodes.find((n) => text(n.id) === id);
// the page lives inside the start package: the path begins there, and nothing above it is a place to go to
const within = (id: string) => start === '' || id === start || id.startsWith(`${start}.`);
const path = computed(() => (data ? pathOf(data.nodes, viewId.value).filter((n) => within(text(n.id))) : []));
const viewNode = computed(() => nodeById(viewId.value));

const children = computed(() => (data ? childrenOf(data.nodes, viewId.value) : []));
const ordered = computed(() => orderClasses(classes.value));
const drawn = computed(() => ordered.value.slice(0, drawnCount.value));
const drawnIds = computed(() => new Set(drawn.value.map((c) => text(c.class))));
const notDrawn = computed(() => ordered.value.slice(drawnCount.value));

// the packages unfolded in place, with the rows of their shards (a package without classes of its own has empty ones)
const unfolded = shallowRef<Map<string, Shard>>(new Map());
const unfolding = new Set<string>();
const unfoldMessage = ref('');

// the level is "unfolded" like a package, with the classes that are drawn; the picture of the analysis places them
const elements = computed(() => {
  const shard: Shard = {
    classes: drawn.value,
    edges: levelShard.value.edges.filter((e) => drawnIds.value.has(text(e.from)) && drawnIds.value.has(text(e.to))),
    external: levelShard.value.external,
    dependencies: levelShard.value.dependencies
  };
  return levelWithUnfolded(data?.nodes ?? [], data?.pairs ?? [], viewId.value, new Map(unfolded.value).set(viewId.value, shard));
});

// what is hidden, faded or marked: the filters over the nodes and dependencies of the picture
const view = computed(() => {
  const query = compiled.value.query;
  return computeView(itemsOf(elements.value), linksOfElements(elements.value), {
    topPercent: options.topPercent, search: query?.regex ?? null, searchMode: options.searchMode,
    matches: query ? (i) => matchesQuery(query, i.id, i.label ?? '', i.kind ?? 'class') : undefined,
    focusDepth: options.focusDepth, focusId: selected.value, hideIsolated: options.hideIsolated
  });
});
const found = computed(() => {
  const query = compiled.value.query;
  return query && searchIndex.value ? search(searchIndex.value, query, RESULT_LIMIT) : { hits: [], total: 0 };
});
const results = computed<SearchResult[]>(() =>
  found.value.hits.map((e) => ({ name: e.name, label: e.label, kind: e.kind, where: rel(e.pkg) || e.pkg })));
const resultsNote = computed(() => {
  if (indexError.value) return `The list of all packages and classes is not available: ${indexError.value} The picture is still searched.`;
  if (!searchIndex.value) return 'Loading the list of all packages and classes ...';
  const { total, hits } = found.value;
  if (total === 0) return 'Nothing found in the JAR.';
  return total > hits.length ? `${total} found, the first ${hits.length} are listed. Click one to show it.` : `${total} found. Click one to show it.`;
});
function setBudget(value: number) {
  budget.value = value;
  drawnCount.value = initialDrawCount(ordered.value.length, children.value.length);
}

// a picture opens as the analysis placed it; a browser layout runs only when it is asked for
const presetAvailable = true;
const layout: Record<string, unknown> = presetLayout();
const laying = ref(false);
const relayout = ref<{ id: number; options: Record<string, unknown> }>();
function applyLayout(name: string, spacing: number) {
  const options = name === 'preset' ? layout : layoutOptions(name, spacing);
  relayout.value = { id: (relayout.value?.id ?? 0) + 1, options };
}
const centre = ref<{ id: number; target: string }>();
const centreOn = (target: string) => {
  centre.value = { id: (centre.value?.id ?? 0) + 1, target };
};
const nodeCount = computed(() => elements.value.filter((e) => e.group === 'nodes').length);
const visibleNodes = computed(() => nodeCount.value - view.value.hidden.size);
const note = computed(() => levelNote(classes.value.length, drawn.value.length));

/** Shows the level of [id]: its packages and its own classes; the shard with the classes is a script loaded now. */
async function showLevel(id: string, select?: string) {
  if (!data) return;
  const level = within(id) ? id : start;
  loading.value = true;
  loadError.value = undefined;
  try {
    const shard = await loadShard(level);
    unfolded.value = new Map();
    unfoldMessage.value = '';
    levelShard.value = shard;
    classes.value = shard.classes;
    viewId.value = level;
    drawnCount.value = initialDrawCount(ordered.value.length, children.value.length);
    // a class that is asked for (a link from another page) is drawn even if it is not among the first
    const wanted = select ? ordered.value.findIndex((c) => text(c.class) === select) : -1;
    if (wanted >= drawnCount.value) drawnCount.value = wanted + 1;
    selected.value = select;
    ready.value = true;
  } catch (e) {
    if (!(e instanceof DataError)) throw e;
    loadError.value = e.message;
  } finally {
    loading.value = false;
  }
}

/** Zooms in on a package: its level, the packages and classes in it. */
function zoomIn(id: string) {
  const node = nodeById(id);
  if (node && unfoldable(node)) void showLevel(id);
}

const selectedNode = computed(() => (selected.value ? nodeById(selected.value) : undefined));
const selectedClass = computed(() => {
  if (!selected.value) return undefined;
  const found = classes.value.find((c) => text(c.class) === selected.value);
  if (found) return found;
  for (const shard of unfolded.value.values()) {
    const inBox = shard.classes.find((c) => text(c.class) === selected.value);
    if (inBox) return inBox;
  }
  return undefined;
});

/** The rows of the shard of a package; a package without classes of its own has none. */
async function loadShard(id: string): Promise<Shard> {
  const own = data && Number(nodeById(id)?.ownClasses) > 0;
  const keys = own ? (shardOf(data.manifest.graph, id)?.keys ?? []) : [];
  const dependencyKeys = own ? (shardOf(data.manifest.classDependencies, id)?.keys ?? []) : [];
  return {
    classes: await loadShardRows(keys, 'classes'),
    edges: await loadShardRows(keys, 'edges'),
    external: await loadShardRows(keys, 'external'),
    dependencies: await loadShardRows(dependencyKeys, 'dependencies')
  };
}

/** Unfolds [id] in place if its child packages and classes fit the node budget; says why not otherwise. */
async function unfoldPackage(id: string): Promise<boolean> {
  const node = nodeById(id);
  if (!node || !unfoldable(node) || unfolded.value.has(id) || unfolding.has(id)) return unfolded.value.has(id);
  const cost = unfoldCost(node);
  if (!canUnfold(nodeCount.value, cost, budget.value)) {
    unfoldMessage.value = `${text(node.package)} adds ${cost} nodes to the ${nodeCount.value} shown, over the node budget of ${budget.value}. Zoom in (double-click) to see it alone, or raise the budget.`;
    return false;
  }
  unfolding.add(id);
  loadError.value = undefined;
  try {
    const shard = await loadShard(id);
    unfolded.value = new Map(unfolded.value).set(id, shard);
    unfoldMessage.value = '';
    return true;
  } catch (e) {
    if (!(e instanceof DataError)) throw e;
    loadError.value = e.message;
    return false;
  } finally {
    unfolding.delete(id);
  }
}

/** Folds [id] and the packages unfolded inside it. */
function foldPackage(id: string) {
  const next = new Map(unfolded.value);
  [...next.keys()].filter((key) => key === id || key.startsWith(`${id}.`)).forEach((key) => next.delete(key));
  unfolded.value = next;
  unfoldMessage.value = '';
}

const toggleUnfold = (id: string) => (unfolded.value.has(id) ? foldPackage(id) : void unfoldPackage(id));

/** Unfolds the packages that fit, the most coupled first; says how many did not. */
async function unfoldAll() {
  const closed = elements.value
    .filter((e) => e.group === 'nodes' && e.data.unfoldable === true && e.data.isUnfolded !== true)
    .map((e) => nodeById(text(e.data.id)))
    .filter((n): n is Row => n !== undefined)
    .sort((a, b) => Number(b.ca) + Number(b.ce) - (Number(a.ca) + Number(a.ce)));
  const plan = planUnfoldAll(closed.map((n) => ({ id: text(n.id), cost: unfoldCost(n) })), nodeCount.value, budget.value);
  try {
    const shards = await Promise.all(plan.unfold.map(async (id) => [id, await loadShard(id)] as const));
    unfolded.value = new Map([...unfolded.value, ...shards]);
  } catch (e) {
    if (!(e instanceof DataError)) throw e;
    loadError.value = e.message;
    return;
  }
  unfoldMessage.value = plan.skipped > 0
    ? `${plan.unfold.length} of ${closed.length} packages unfolded, ${plan.skipped} did not fit the node budget of ${budget.value}.`
    : `${plan.unfold.length} of ${closed.length} packages unfolded.`;
}
const foldAll = () => {
  unfolded.value = new Map();
  unfoldMessage.value = '';
};

/**
 * Shows a package or class of the search list in the picture and selects it. When the package that holds it is the level
 * or lies below it, the packages on the way are unfolded in place (the level stays); when one does not fit the node
 * budget, or the package is elsewhere in the tree, the level of the package that holds it is shown instead.
 */
async function reveal(name: string) {
  const entry = searchIndex.value?.find((e) => e.name === name);
  if (!data || !entry) return;
  unfoldMessage.value = '';
  const drawnNow = (id: string) => elements.value.some((e) => e.group === 'nodes' && e.data.id === id);
  if (drawnNow(name)) {
    selected.value = name;
    centreOn(name);
    return;
  }
  const holder = entry.pkg;
  const level = viewId.value;
  const below = level === '' || holder === level || holder.startsWith(`${level}.`);
  if (below) {
    const chain = ancestorsOf(holder).filter((p) => p !== level && (level === '' || p.startsWith(`${level}.`)));
    let fits = true;
    for (const id of chain) {
      if (!(await unfoldPackage(id))) {
        fits = false;
        break;
      }
    }
    if (fits) {
      // a class of the level beyond the drawn ones is drawn now
      const index = holder === level ? ordered.value.findIndex((c) => text(c.class) === name) : -1;
      if (index >= drawnCount.value) drawnCount.value = index + 1;
      selected.value = name;
      centreOn(name);
      return;
    }
  }
  await showLevel(holder, name);
  if (selected.value === name) centreOn(name);
  if (below) unfoldMessage.value = `${rel(holder) || holder} did not fit beside what is shown, so its level is shown.`;
}

function drawMore() {
  drawnCount.value = Math.min(ordered.value.length, drawnCount.value + tuning('drawMore'));
}
function drawClass(row: object | null) {
  const index = row ? ordered.value.findIndex((c) => c.class === (row as Row).class) : -1;
  if (index >= drawnCount.value) drawnCount.value = index + 1;
  if (row) selected.value = text((row as Row).class);
}

// Links from the other pages: a package or a tangle opens the level that holds it, a class the level of its package.
function followLink() {
  if (!data) return;
  const params = parseParams(window.location.search);
  const target = params.focus ?? params.class ?? params.pkg ?? (params.cycle ? text(data.members.find((m) => m.tangle === params.cycle)?.member) : '');
  if (!target) void showLevel(start);
  else if (nodeById(target)) void showLevel(text(nodeById(target)?.parent), target);
  else void showLevel(packageOfClass(target), target);
}
followLink();

const notDrawnColumns = columnsFor(['class', 'kind', 'violations', 'ca', 'ce', 'tangle'], [], {});
const rel = (name: unknown) => relativeName(text(name), root);

// the picture fills the window below what stands above it; the controls stay up at the right
const split = ref<HTMLElement>();
const sideOpen = ref(true);
const fullscreen = ref(false);
const FRAME = 16;
function fitHeight() {
  if (!split.value) return;
  if (fullscreen.value) {
    split.value.style.setProperty('--graph-height', `${window.innerHeight - 2 * FRAME}px`);
    return;
  }
  const top = split.value.getBoundingClientRect().top + window.scrollY;
  split.value.style.setProperty('--graph-height', `${Math.max(360, window.innerHeight - top - 24)}px`);
}
// the picture and both boxes go fullscreen together, so the controls and the details stay in reach
function toggleFullscreen() {
  if (document.fullscreenElement) void document.exitFullscreen();
  else void split.value?.requestFullscreen?.();
}
function fullscreenChanged() {
  fullscreen.value = document.fullscreenElement !== null && document.fullscreenElement === split.value;
  fitHeight();
}
onMounted(() => {
  fitHeight();
  window.addEventListener('resize', fitHeight);
  document.addEventListener('fullscreenchange', fullscreenChanged);
});
onBeforeUnmount(() => {
  window.removeEventListener('resize', fitHeight);
  document.removeEventListener('fullscreenchange', fullscreenChanged);
});

const HELP: HelpBlock[] = [
  {
    heading: 'What it shows',
    text: 'The graph shows the dependencies of the code one level at a time. A node is a package or a class, and a level shows the packages and the own classes of one package side by side. The arrows are dependencies: inheritance, composition, dependency and annotation.'
  },
  {
    heading: 'Arrows',
    text: 'The number on an arrow between packages is how many class dependencies run from one package to the other, counting everything below them. A violet arrow is part of a tangle, and a violet frame means the package has a tangle inside.'
  },
  {
    heading: 'Unfold and zoom',
    text: 'A package with a plus in its corner unfolds in place: its packages and classes appear inside it, and the packages around it move aside. The minus folds it again, and Unfold all and Fold all do it for every package. To see one package alone, double-click it to zoom in (or select it and use Zoom in), and the path at the top goes back out.'
  },
  {
    heading: 'Dependencies of unfolded packages',
    text: 'A dependency between two classes that are both shown connects the two classes. Otherwise it ends at the package, drawn from the classes of an unfolded package, and what they do not account for stays on the package.'
  },
  {
    heading: 'Node budget',
    text: `The node budget (${DEFAULTS.budget} by default, a field in the controls) is how many nodes, packages and classes together, one picture shows. A package that would go over it does not unfold and says so, and Unfold all unfolds what fits and says how many did not.`
  },
  {
    heading: 'Classes over the budget',
    text: 'A level draws its packages first and then as many of its own classes as the budget leaves, most important first (tangles, then violations, then coupling). The others are listed below the picture, and Draw more adds them. Nothing is dropped silently.'
  },
  {
    heading: 'Search',
    text: 'Search takes a regular expression, or capitals for a camel-case name (HRW finds HtmlReportWriter), in packages, classes or both. It fades or hides what does not match, or with Focus the matches it keeps the matches and what lies within the focus depth of them clear. While the cursor is in the field it lists every match in the JAR, even in a package that is not drawn, and a click on one shows it.'
  },
  {
    heading: 'Filters',
    text: 'The slider keeps the most coupled nodes (Ca + Ce). Focus depth keeps a selected node and the nodes within one to three dependencies of it clear. Hide isolated drops nodes without a dependency, Hide internal package dependencies hides the arrows between siblings, and Highlight tangles and Highlight the 5 most coupled can be switched on and off.'
  },
  {
    heading: 'Layout',
    text: 'Nodes stand where the analysis put them. Apply layout draws them again in the browser with Dagre, fCoSE, CoSE, Breadthfirst, Circle or Grid. The first three cost much time on big pictures and are off above the node budget.'
  },
  {
    heading: 'Links from other pages',
    text: 'A link to a package, a class or a tangle on another page opens this page at that place.'
  },
  SORT_HELP
];
</script>

<template>
  <Layout page="graph" wide title="Graph" :error="loaded.error" :help="HELP">
    <template v-if="data">
      <p v-if="note" class="muted note">{{ note }}</p>
      <p v-if="unfoldMessage" class="muted note" role="status">{{ unfoldMessage }}</p>
      <p v-if="loadError" role="alert">{{ loadError }}</p>
      <p v-if="loading" class="muted">Loading the classes of {{ viewId }} ...</p>

      <div ref="split" :class="['split', { closed: !sideOpen }]">
        <GraphView v-if="ready" :elements="elements" :layout="layout" :view="view" :highlight-cycles="options.highlightCycles" :highlight-top5="options.highlightTop5" :selected="selected" :hide-internal="options.hideInternal" :fullscreen="fullscreen" :budget="budget" :relayout="relayout" :centre="centre" @select="selected = $event" @zoom-in="zoomIn" @toggle="toggleUnfold" @laying="laying = $event" @fullscreen="toggleFullscreen">
          <nav class="crumbs" aria-label="Path in the package tree">
            <a v-if="start === ''" href="#" @click.prevent="showLevel('')">all packages</a>
            <template v-for="(node, i) in path" :key="text(node.id)"><template v-if="start === '' || i > 0"> › </template><a href="#" @click.prevent="showLevel(text(node.id))">{{ rel(node.id) || text(node.id) }}</a></template>
          </nav>
        </GraphView>
        <div class="side">
        <button v-if="!sideOpen" type="button" class="reopen" title="Show the controls and the details" aria-label="Show the controls and the details" aria-expanded="false" @click="sideOpen = true"><Icon name="sideOpen" /></button>
        <div v-show="sideOpen" class="panels">
        <GraphControls :options="options" :budget="budget" :search-error="compiled.error" :results="results" :result-total="found.total" :results-note="resultsNote" :focus-possible="selected !== undefined" :visible-nodes="visibleNodes" :preset-available="presetAvailable" :laying="laying" @budget="setBudget" @apply="applyLayout" @unfold-all="unfoldAll" @fold-all="foldAll" @reveal="reveal" @hide="sideOpen = false" />
        <aside class="details" aria-label="Selection">
          <header><h3>Details</h3></header>
          <div class="body">
          <template v-if="selectedNode">
            <h4>{{ text(selectedNode.package) }}</h4>
            <dl>
              <dt>Classes</dt><dd>{{ selectedNode.classes }} ({{ selectedNode.ownClasses }} in the package itself)</dd>
              <dt>Sub-packages</dt><dd>{{ selectedNode.children }}</dd>
              <dt>Violations</dt><dd>{{ selectedNode.violations }}</dd>
              <dt>Ca / Ce</dt><dd>{{ selectedNode.ca }} / {{ selectedNode.ce }}</dd>
              <dt>Instability</dt><dd>{{ selectedNode.instability }}</dd>
              <dt>In a tangle</dt><dd>{{ selectedNode.tangle ? 'yes' : 'no' }}</dd>
            </dl>
            <p class="row">
              <button v-if="unfoldable(selectedNode)" type="button" @click="toggleUnfold(text(selectedNode.id))">{{ unfolded.has(text(selectedNode.id)) ? 'Fold' : 'Unfold' }}</button>
              <button v-if="unfoldable(selectedNode)" type="button" @click="zoomIn(text(selectedNode.id))">Zoom in</button>
            </p>
            <p>
              <a :href="link('metrics', { pkg: text(selectedNode.id) })">Metrics</a> ·
              <a :href="link('violations', { pkg: text(selectedNode.id) })">Violations</a>
            </p>
          </template>
          <template v-else-if="selectedClass">
            <h4>{{ text(selectedClass.class) }}</h4>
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
          <p v-else class="muted">Select a package or a class to see its details. Double-click a package to zoom in.</p>
          </div>
        </aside>
        </div>
        </div>
      </div>

      <template v-if="notDrawn.length > 0">
        <h2>Classes not drawn ({{ notDrawn.length }})</h2>
        <p><button type="button" @click="drawMore">Draw {{ Math.min(tuning('drawMore'), notDrawn.length) }} more</button></p>
        <DataGrid :rows="notDrawn" :columns="notDrawnColumns" empty="No more classes" selectable @select="drawClass" />
      </template>
    </template>
  </Layout>
</template>

<style scoped>
.crumbs { margin: 0; }
.note { margin-bottom: var(--space-2); }
.tools { display: flex; flex-wrap: wrap; gap: var(--space-3); align-items: center; margin-bottom: var(--space-2); }
.tools input { font: inherit; background: var(--surface); color: var(--text); border: 1px solid var(--border-strong); border-radius: var(--radius); padding: var(--space-1) var(--space-2); }
.side { grid-column: 2; display: flex; flex-direction: column; gap: var(--space-3); max-height: var(--graph-height, none); overflow-y: auto; position: sticky; top: var(--space-2); }
.split { display: grid; grid-template-columns: minmax(0, 1fr) 300px; gap: var(--space-3); align-items: start; }
.panels { display: flex; flex-direction: column; gap: var(--space-3); }
.details { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden; }
.details header { padding: var(--space-2) var(--space-3); background: var(--ag-header-bg); }
.details h3 { margin: 0; }
.details .body { padding: var(--space-3); }
.details h4 { margin: 0 0 var(--space-2); overflow-wrap: anywhere; }
.reopen {  height: 28px; width: 28px; padding: 0; }
.split.closed { grid-template-columns: minmax(0, 1fr) 36px; }
.split.closed .side { height: var(--graph-height); align-items: center; padding-top: var(--space-2); box-sizing: border-box; background: var(--ag-header-bg); border: 1px solid var(--border); border-radius: var(--radius); }
.split:fullscreen { background: var(--bg); padding: 16px; box-sizing: border-box; }
dl { display: grid; grid-template-columns: auto 1fr; gap: 2px var(--space-3); margin: 0 0 var(--space-2); }
dt { color: var(--text-muted); }
dd { margin: 0; }
.row { display: flex; flex-wrap: nowrap; gap: var(--space-2); }
@media (max-width: 1000px) { .split { grid-template-columns: minmax(0, 1fr); } .side { grid-column: 1; } }
</style>
