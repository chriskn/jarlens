<script setup lang="ts">
// The hierarchical dependency graph of the old report: packages are compound nodes that start collapsed, a double
// click opens one, and the sidebar filters, highlights and lays out the graph.
import cytoscape from 'cytoscape';
import type { Core, ElementDefinition, NodeSingular } from 'cytoscape';
import dagre from 'cytoscape-dagre';
import expandCollapse from 'cytoscape-expand-collapse';
import fcose from 'cytoscape-fcose';
import { onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { compileRegex, matches } from '../regex';
import { couplingThreshold, CYCLE_COLOR, defaultAlgorithm, layoutOptions, type LayoutName } from '../graph';

cytoscape.use(fcose);
cytoscape.use(dagre);
cytoscape.use(expandCollapse);

const props = defineProps<{ elements: ElementDefinition[]; focusIds?: string[] }>();
const emit = defineEmits<{ pick: [id: string, isPackage: boolean] }>();

const container = ref<HTMLElement>();
const main = ref<HTMLElement>();
let cy: Core | undefined;
let api: { collapseAll: () => void; expandAll: () => void; collapse: (n: NodeSingular) => void; expand: (n: NodeSingular) => void } | undefined;

const nodeCount = props.elements.filter((e) => e.group === 'nodes').length;
const couplingPct = ref(nodeCount > 300 ? 10 : 100); // the old report started at 10 %; a small graph is shown whole
const search = ref('');
const focusDepth = ref(0);
const highlightCycles = ref(true);
const top5Packages = ref(true);
const top5Classes = ref(true);
const hideIsolated = ref(false);
const hideInternal = ref(false);
const algorithm = ref<LayoutName>(defaultAlgorithm(nodeCount));
const spacing = ref(150);
const sidebar = ref(true);
const info = ref('Hierarchical view: double-click a package to open or close it');
const searchError = ref(false);
let selected: NodeSingular | undefined;

const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
const isCollapsed = (n: NodeSingular) => n.hasClass('cy-expand-collapse-collapsed-node');

/** Which nodes and edges show, from the coupling filter, the search, the isolated filter and the expansion state. */
function applyView() {
  if (!cy) return;
  const graph = cy;
  const { regex, error } = compileRegex(search.value.trim());
  searchError.value = error;
  graph.batch(() => {
    const leaves = graph.nodes().filter((n) => !n.isParent() && n.data('coupling') !== undefined);
    const threshold = couplingThreshold(leaves.map((n) => Number(n.data('coupling'))), couplingPct.value);
    const hiddenIds = new Set<string>();
    graph.nodes().forEach((n) => {
      if (n.isParent()) return;
      const coupling = Number(n.data('coupling') ?? 0);
      const found = matches(regex, n.data('label')) || matches(regex, n.data('id'));
      if (coupling < threshold || !found || (hideIsolated.value && n.connectedEdges().length === 0)) hiddenIds.add(n.id());
    });
    // an open package shows if one of its classes does (or it matches the search itself)
    graph.nodes().filter((n) => n.isParent()).forEach((p) => {
      const anyChild = p.children().toArray().some((c: NodeSingular) => !hiddenIds.has(c.id()));
      const own = regex === null || matches(regex, p.data('label'));
      if (!anyChild && !(own && regex !== null && p.children().length === 0)) hiddenIds.add(p.id());
    });
    graph.nodes().forEach((n) => { n.toggleClass('hidden', hiddenIds.has(n.id())); });

    const collapsed = new Set(graph.nodes('.package').toArray().filter(isCollapsed).map((n) => n.id()));
    graph.nodes('.package').forEach((n) => { n.toggleClass('expanded', !isCollapsed(n) && n.isParent()); });
    graph.edges().forEach((edge) => {
      let hidden: boolean;
      if (edge.hasClass('cy-expand-collapse-meta-edge')) hidden = true; // the aggregated package edges of the data replace them
      else if (edge.source().empty() || edge.target().empty()) hidden = true;
      else if (edge.hasClass('package-edge')) hidden = !(collapsed.has(edge.source().id()) || collapsed.has(edge.target().id()));
      else if (edge.source().hasClass('hidden') || edge.target().hasClass('hidden')) hidden = true;
      else hidden = hideInternal.value && (edge.source().parent().first().id() ?? '') === (edge.target().parent().first().id() ?? '');
      if (edge.hasClass('package-edge')) hidden ||= edge.source().hasClass('hidden') || edge.target().hasClass('hidden');
      edge.toggleClass('hidden', hidden);
    });
  });
  applyHighlights();
  applyFocus();
}

/** Cycle edges in purple, and the five most coupled visible packages and classes in red. */
function applyHighlights() {
  if (!cy) return;
  const graph = cy;
  graph.batch(() => {
    graph.edges().forEach((e) => { e.toggleClass('cycle', highlightCycles.value && e.data('isCycle') === true); });
    const top = (selector: string, on: boolean, cls: string) => {
      graph.nodes(selector).removeClass(cls);
      if (!on) return;
      graph.nodes(selector).filter((n) => !n.hasClass('hidden')).sort((a, b) => Number(b.data('coupling')) - Number(a.data('coupling'))).slice(0, 5).addClass(cls);
    };
    top('.package', top5Packages.value, 'top5');
    top('.class', top5Classes.value, 'top5');
  });
}

/** With a selected node and a depth, only the nodes within that many hops stay at full opacity. */
function applyFocus() {
  if (!cy) return;
  const graph = cy;
  graph.batch(() => {
    graph.elements().removeClass('dim');
    if (focusDepth.value === 0 || !selected || selected.removed()) return;
    let keep: cytoscape.NodeCollection = selected.union(selected) as cytoscape.NodeCollection;
    for (let i = 0; i < focusDepth.value; i++) keep = keep.union(keep.connectedEdges().connectedNodes());
    keep = keep.union(keep.parents());
    const inside = keep.connectedEdges().filter((e) => keep.contains(e.source()) && keep.contains(e.target()));
    graph.elements().not(keep).not(inside).addClass('dim');
  });
}

function runLayout(apply: boolean) {
  cy?.layout(layoutOptions(algorithm.value, spacing.value, true, apply) as unknown as cytoscape.LayoutOptions).run();
  setTimeout(applyView, 600);
}

function clearSearch() {
  search.value = '';
  focusDepth.value = 0;
  selected = undefined;
  cy?.elements().unselect();
  applyView();
}
function expandAll() {
  api?.expandAll();
  setTimeout(applyView, 100);
}
function collapseAll() {
  api?.collapseAll();
  setTimeout(applyView, 100);
}
function fit() {
  cy?.fit(undefined, 50);
}
function fullscreen() {
  void main.value?.requestFullscreen?.();
}

function build() {
  const style = [
    { selector: 'node.package', style: { shape: 'roundrectangle', 'background-color': '#f0f8ff', 'background-opacity': 0.05, 'border-width': 3, 'border-color': '#2B7CE9', 'border-style': 'dashed', label: 'data(label)', 'text-valign': 'center', 'text-halign': 'center', 'font-size': 18, 'font-weight': 'bold', color: css('--text'), padding: 25, 'compound-sizing-wrt-labels': 'exclude' } },
    { selector: 'node.class', style: { shape: 'roundrectangle', 'background-color': '#97c2fc', 'border-width': 1, 'border-color': '#2B7CE9', label: 'data(label)', 'font-size': 10, color: '#000', 'text-valign': 'center', 'text-halign': 'center', 'text-wrap': 'wrap', 'text-max-width': 180, width: 200, height: 60 } },
    { selector: 'node.top5', style: { 'border-color': '#ff6b6b', 'border-width': 4 } },
    { selector: 'node.class.top5', style: { 'background-color': '#ffb3b3' } },
    { selector: 'edge', style: { width: 'data(width)', 'line-color': '#ccc', 'target-arrow-color': '#ccc', 'target-arrow-shape': 'triangle', 'curve-style': 'bezier' } },
    { selector: 'edge.package-edge', style: { 'curve-style': 'straight', label: 'data(label)', 'font-size': 10, color: '#000', 'text-background-color': '#fff', 'text-background-opacity': 1, 'text-background-padding': '3px' } },
    { selector: 'edge[dependencyType = "INHERITANCE"]', style: { 'line-style': 'solid', 'line-color': '#2c3e50', 'target-arrow-shape': 'triangle', 'target-arrow-color': '#2c3e50', 'target-arrow-fill': 'hollow', width: 2 } },
    { selector: 'edge[dependencyType = "DEPENDENCY"]', style: { 'line-style': 'dashed', 'line-color': '#7f8c8d', 'target-arrow-shape': 'vee', 'target-arrow-color': '#7f8c8d', width: 1.5 } },
    { selector: 'edge[dependencyType = "COMPOSITION"]', style: { 'line-style': 'dotted', 'line-color': '#16a085', 'target-arrow-shape': 'vee', 'target-arrow-color': '#16a085', width: 1.5 } },
    { selector: 'edge[dependencyType = "ANNOTATION"]', style: { 'line-style': 'dashed', 'line-color': '#e67e22', 'target-arrow-shape': 'diamond', 'target-arrow-color': '#e67e22', 'target-arrow-fill': 'hollow', width: 1.5 } },
    { selector: 'edge.cycle', style: { 'line-color': CYCLE_COLOR, 'target-arrow-color': CYCLE_COLOR, width: 5, 'z-index': 999 } },
    { selector: 'node:selected', style: { 'border-width': 4, 'border-color': '#ff9800' } },
    { selector: '.highlighted', style: { 'border-color': '#ff9800' } },
    { selector: 'edge.highlighted', style: { 'line-color': '#ff9800', 'target-arrow-color': '#ff9800', width: 3 } },
    { selector: 'node.cy-expand-collapse-collapsed-node', style: { shape: 'roundrectangle', 'background-color': '#2B7CE9', 'background-opacity': 0.8, 'border-width': 3, 'border-color': '#333', 'border-style': 'solid', label: 'data(label)', 'font-size': 14, 'font-weight': 'bold', color: '#000', width: 120, height: 60 } },
    { selector: 'node.cy-expand-collapse-collapsed-node.top5', style: { 'background-color': '#ff6b6b' } },
    { selector: 'edge.cy-expand-collapse-meta-edge', style: { display: 'none' } },
    { selector: 'node.package.expanded', style: { 'text-valign': 'top', 'text-margin-y': -10, 'text-outline-color': css('--surface'), 'text-outline-width': 2 } },
    { selector: '.dim', style: { opacity: 0.15 } },
    { selector: '.hidden', style: { display: 'none' } }
  ] as cytoscape.StylesheetJson;

  cy = cytoscape({
    container: container.value!,
    elements: props.elements,
    style,
    layout: layoutOptions(algorithm.value, 150, false, true) as unknown as cytoscape.LayoutOptions,
    minZoom: 0.1,
    maxZoom: 3
  });
  api = (cy as unknown as { expandCollapse: (o: object) => typeof api }).expandCollapse({
    layoutBy: layoutOptions(algorithm.value, 150, true, false), fisheye: false, animate: true, undoable: false, cueEnabled: true,
    expandCollapseCuePosition: 'top-left', expandCollapseCueSize: 20, expandCollapseCueLineSize: 14, expandCollapseCueSensitivity: 1
  });
  api!.collapseAll();

  cy.on('dblclick', 'node.package', (event) => {
    const node = event.target as NodeSingular;
    if (isCollapsed(node)) api?.expand(node);
    else if (node.isParent()) api?.collapse(node);
    setTimeout(applyView, 100);
  });
  cy.on('expandcollapse.afterexpand expandcollapse.aftercollapse', () => setTimeout(applyView, 100));
  cy.on('mouseover', 'node', (event) => {
    const node = event.target as NodeSingular;
    node.addClass('highlighted');
    node.connectedEdges().addClass('highlighted').connectedNodes().addClass('highlighted');
    info.value = String(node.data('title') ?? node.id()).replace(/\n/g, ' · ');
  });
  cy.on('mouseout', 'node', () => {
    cy?.elements('.highlighted').removeClass('highlighted');
  });
  cy.on('select', 'node', (event) => {
    selected = event.target as NodeSingular;
    emit('pick', selected.id(), selected.hasClass('package'));
    applyFocus();
  });
  cy.on('unselect', 'node', () => {
    selected = undefined;
    applyFocus();
  });

  setTimeout(() => {
    applyView();
    focusOn(props.focusIds ?? []);
    fit();
  }, 150);
}

/** Opens the packages of the given classes and selects the nodes, for the links from the other pages. */
function focusOn(ids: string[]) {
  if (!cy || ids.length === 0) return;
  for (const id of ids) {
    const node = cy.getElementById(id);
    if (node.nonempty() && node.hasClass('class')) continue;
    const parent = cy.nodes('.package').filter((p) => ids.some((i) => i.startsWith(p.id() + '.')) && p.id() !== id);
    parent.forEach((p) => isCollapsed(p) && api?.expand(p));
  }
  setTimeout(() => {
    ids.forEach((id) => cy?.getElementById(id).select());
    applyView();
  }, 120);
}

onMounted(build);
onBeforeUnmount(() => cy?.destroy());
watch([couplingPct, search, hideIsolated, hideInternal], applyView);
watch([highlightCycles, top5Packages, top5Classes], applyHighlights);
watch(focusDepth, applyFocus);
</script>

<template>
  <div class="graph">
    <div ref="main" class="main">
      <div class="info">
        <span class="muted">{{ info }}</span>
        <button type="button" class="icon" title="Open in fullscreen" @click="fullscreen">⛶</button>
      </div>
      <div ref="container" class="canvas" role="img" aria-label="Dependency graph" />
      <div class="legend">
        <strong>Edge styles</strong>
        <span title="Inheritance (extends/implements): is-a"><i class="line inheritance" />Inheritance</span>
        <span title="Dependency (method calls, parameters, instantiation): uses-a"><i class="line dependency" />Dependency</span>
        <span title="Composition (field type declarations): has-a"><i class="line composition" />Composition</span>
        <span title="Annotation usage"><i class="line annotation" />Annotation</span>
        <span><i class="line cycle" />Cycle</span>
      </div>
    </div>

    <button v-if="!sidebar" type="button" class="reopen" title="Show controls" @click="sidebar = true">»</button>
    <aside v-show="sidebar" class="side" aria-label="Graph controls">
      <header>
        <strong>Graph controls</strong>
        <button type="button" class="icon" title="Collapse sidebar" @click="sidebar = false">«</button>
      </header>

      <h3>Explore</h3>
      <div class="row">
        <button type="button" @click="expandAll">Expand all packages</button>
        <button type="button" @click="collapseAll">Collapse all packages</button>
      </div>
      <label class="field">Show top: <b>{{ couplingPct }}%</b>
        <input v-model.number="couplingPct" type="range" min="0" max="100" step="5" aria-label="Show the top percent by coupling" />
      </label>
      <label class="field">Search:
        <input v-model="search" type="text" placeholder="regex for packages and classes" aria-label="Search" />
        <span v-if="searchError" class="bad">Not a valid regular expression</span>
      </label>
      <div class="row"><button type="button" @click="clearSearch">Clear</button></div>
      <label class="field">Focus depth: <b>{{ focusDepth === 0 ? 'Off' : focusDepth + (focusDepth > 1 ? ' hops' : ' hop') }}</b>
        <input v-model.number="focusDepth" type="range" min="0" max="5" step="1" aria-label="Focus depth around the selected node" />
      </label>

      <h3>Analysis</h3>
      <label class="check"><input v-model="highlightCycles" type="checkbox" /> Highlight cycle dependencies</label>
      <label class="check"><input v-model="top5Packages" type="checkbox" /> Highlight top 5 coupled packages</label>
      <label class="check"><input v-model="top5Classes" type="checkbox" /> Highlight top 5 coupled classes (relative)</label>
      <label class="check"><input v-model="hideIsolated" type="checkbox" /> Hide isolated nodes</label>
      <label class="check"><input v-model="hideInternal" type="checkbox" /> Hide internal package dependencies</label>

      <h3>Layout</h3>
      <label class="field">Algorithm:
        <select v-model="algorithm" aria-label="Layout algorithm">
          <option value="dagre">Dagre</option>
          <option value="fcose">fCoSE</option>
          <option value="cose">CoSE</option>
          <option value="breadthfirst">Breadthfirst</option>
          <option value="circle">Circle</option>
          <option value="grid">Grid</option>
        </select>
      </label>
      <div class="row"><button type="button" @click="runLayout(true)">Apply</button></div>
      <label class="field">Node spacing: <b>{{ spacing }}</b>
        <input v-model.number="spacing" type="range" min="50" max="400" step="10" aria-label="Node spacing" @change="runLayout(false)" />
      </label>
      <div class="row"><button type="button" @click="fit">Fit graph to view</button></div>
    </aside>
  </div>
</template>

<style scoped>
.graph { display: flex; height: 720px; position: relative; border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden; background: var(--surface); }
.main { flex: 1; min-width: 0; display: flex; flex-direction: column; background: var(--surface); }
.info { display: flex; justify-content: space-between; align-items: center; gap: var(--space-2); padding: var(--space-2) var(--space-3); background: var(--ag-header-bg); }
.canvas { flex: 1; min-height: 0; background: var(--surface); }
.legend { display: flex; flex-wrap: wrap; gap: var(--space-3); align-items: center; padding: var(--space-2); background: var(--ag-header-bg); border-top: 1px solid var(--border); font-size: 0.85em; color: var(--text-muted); }
.legend span { display: inline-flex; align-items: center; gap: var(--space-1); }
.line { display: inline-block; width: 24px; height: 0; border-top: 3px solid; }
.line.inheritance { border-color: #2c3e50; border-top-width: 2px; }
.line.dependency { border-color: #7f8c8d; border-top-style: dashed; }
.line.composition { border-color: #16a085; border-top-style: dotted; }
.line.annotation { border-color: #e67e22; border-top-style: dashed; }
.line.cycle { border-color: #9b59b6; }
.side { flex: 0 0 280px; overflow: auto; padding: var(--space-3); border-left: 1px solid var(--border); background: var(--bg); display: flex; flex-direction: column; gap: var(--space-2); }
.side header { display: flex; justify-content: space-between; align-items: center; }
.side h3 { margin: var(--space-2) 0 0; font-size: 0.8em; text-transform: uppercase; letter-spacing: 0.04em; color: var(--text-muted); }
.row { display: flex; flex-wrap: wrap; gap: var(--space-2); }
.field { display: flex; flex-direction: column; gap: var(--space-1); }
.field input[type='text'], .field select { font: inherit; background: var(--surface); color: var(--text); border: 1px solid var(--border); border-radius: var(--radius); padding: var(--space-1) var(--space-2); }
.check { display: flex; gap: var(--space-2); align-items: flex-start; cursor: pointer; }
.bad { color: var(--level-critical); font-size: 0.85em; }
.icon { padding: 0 var(--space-2); }
.reopen { position: absolute; top: 50%; right: 0; transform: translateY(-50%); background: var(--accent); color: var(--accent-text); border-radius: var(--radius) 0 0 var(--radius); z-index: 5; padding: var(--space-3) var(--space-2); }
@media (max-width: 800px) { .side { flex-basis: 220px; } }
</style>
