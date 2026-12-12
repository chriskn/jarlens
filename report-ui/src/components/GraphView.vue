<script setup lang="ts">
// One picture of the dependency graph: the boxes of a level or the classes of a package. The page decides what is drawn;
// this component draws it, marks the selection and the search hits, and reports clicks.
import cytoscape from 'cytoscape';
import type { Core, ElementDefinition, NodeSingular } from 'cytoscape';
import dagre from 'cytoscape-dagre';
import { onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { compileRegex, matches } from '../regex';
import { CYCLE_COLOR, NODE_HEIGHT, NODE_WIDTH } from '../graph';

cytoscape.use(dagre);
const MAX_FIT_ZOOM = 1.2;

const props = defineProps<{ elements: ElementDefinition[]; layout: Record<string, unknown>; search: string; selected?: string }>();
const emit = defineEmits<{ select: [id: string | undefined]; open: [id: string] }>();

const main = ref<HTMLElement>();
const container = ref<HTMLElement>();
const info = ref('Click a box for its details.');
let cy: Core | undefined;

const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

function style(): cytoscape.StylesheetJson {
  const text = css('--text');
  const surface = css('--surface');
  const border = css('--border-strong');
  const edge = '#8a919c';
  return [
    { selector: 'node.package', style: { shape: 'roundrectangle', width: NODE_WIDTH, height: NODE_HEIGHT, 'background-color': surface, 'border-width': 2, 'border-color': border, label: 'data(label)', 'text-wrap': 'wrap', 'text-valign': 'center', 'text-halign': 'center', 'font-size': 15, color: text } },
    { selector: 'node.package.opens', style: { 'border-color': css('--accent'), 'border-width': 3 } },
    { selector: 'node.class', style: { shape: 'roundrectangle', width: 170, height: 34, 'background-color': surface, 'border-width': 1.5, 'border-color': border, label: 'data(label)', 'text-wrap': 'ellipsis', 'text-max-width': '160px', 'text-valign': 'center', 'text-halign': 'center', 'font-size': 13, color: text } },
    { selector: 'node.class.violations', style: { 'background-color': css('--level-medium-bg') } },
    { selector: 'node.tangle', style: { 'border-color': CYCLE_COLOR, 'border-width': 3 } },
    { selector: 'node:selected', style: { 'border-color': css('--accent'), 'border-width': 5 } },
    { selector: 'edge', style: { width: 'data(width)', 'line-color': edge, 'target-arrow-color': edge, 'target-arrow-shape': 'triangle', 'curve-style': 'bezier', label: 'data(label)', 'font-size': 14, color: text, 'text-background-color': surface, 'text-background-opacity': 1, 'text-background-padding': '3px' } },
    { selector: 'edge.class-edge', style: { width: 1.2, label: '', opacity: 0.6 } },
    { selector: 'edge[type = "INHERITANCE"]', style: { 'line-style': 'solid', 'line-color': '#2c3e50', 'target-arrow-color': '#2c3e50', 'target-arrow-shape': 'triangle', 'target-arrow-fill': 'hollow', width: 2 } },
    { selector: 'edge[type = "DEPENDENCY"]', style: { 'line-style': 'dashed', 'line-color': '#7f8c8d', 'target-arrow-color': '#7f8c8d', 'target-arrow-shape': 'vee' } },
    { selector: 'edge[type = "COMPOSITION"]', style: { 'line-style': 'dotted', 'line-color': '#16a085', 'target-arrow-color': '#16a085', 'target-arrow-shape': 'vee' } },
    { selector: 'edge[type = "ANNOTATION"]', style: { 'line-style': 'dashed', 'line-color': '#e67e22', 'target-arrow-color': '#e67e22', 'target-arrow-shape': 'diamond', 'target-arrow-fill': 'hollow' } },
    { selector: 'edge.cycle', style: { 'line-color': CYCLE_COLOR, 'target-arrow-color': CYCLE_COLOR, 'z-index': 999 } },
    { selector: 'edge.class-edge.cycle', style: { width: 1.5 } },
    { selector: '.dim', style: { opacity: 0.15 } },
    { selector: '.far', style: { opacity: 0.08 } }
  ] as cytoscape.StylesheetJson;
}

/** Draws the elements and lays them out; the layout of the boxes is the JVM's, of the classes dagre's. */
function draw() {
  if (!cy) return;
  const graph = cy;
  graph.batch(() => {
    graph.elements().remove();
    graph.add(props.elements);
  });
  graph.layout(props.layout as unknown as cytoscape.LayoutOptions).run();
  // a picture of two boxes is not blown up to the window
  if (graph.zoom() > MAX_FIT_ZOOM) {
    graph.zoom(MAX_FIT_ZOOM);
    graph.center();
  }
  applySearch();
  applySelection();
}

/** The nodes that do not match the search fade; an empty or invalid search leaves everything as it is. */
function applySearch() {
  if (!cy) return;
  const { regex } = compileRegex(props.search.trim());
  cy.batch(() => {
    cy!.elements().removeClass('dim');
    if (regex === null) return;
    const hits = cy!.nodes().filter((n) => matches(regex, n.data('label')) || matches(regex, n.id()));
    cy!.nodes().not(hits).addClass('dim');
    cy!.edges().filter((e) => !(hits.contains(e.source()) && hits.contains(e.target()))).addClass('dim');
  });
}

/** The selected node and what it is connected to stay clear; the rest of a big picture fades. */
function applySelection() {
  if (!cy) return;
  const graph = cy;
  graph.elements().unselect();
  const node = props.selected ? graph.getElementById(props.selected) : undefined;
  graph.batch(() => {
    graph.elements().removeClass('far');
    if (node && node.nonempty()) {
      node.select();
      graph.elements().not(node.closedNeighborhood()).addClass('far');
    }
  });
}

function build() {
  cy = cytoscape({ container: container.value!, style: style(), minZoom: 0.1, maxZoom: 3, wheelSensitivity: 0.3 });
  cy.on('tap', 'node', (event) => emit('select', (event.target as NodeSingular).id()));
  cy.on('tap', (event) => {
    if (event.target === cy) emit('select', undefined);
  });
  cy.on('dbltap', 'node', (event) => emit('open', (event.target as NodeSingular).id()));
  cy.on('mouseover', 'node', (event) => {
    info.value = String((event.target as NodeSingular).data('title') ?? event.target.id()).replace(/\n/g, ' · ');
  });
  draw();
}

function fit() {
  cy?.fit(undefined, 40);
}
function fullscreen() {
  void main.value?.requestFullscreen?.();
}

onMounted(build);
onBeforeUnmount(() => cy?.destroy());
watch(() => props.elements, draw);
watch(() => props.search, applySearch);
watch(() => props.selected, applySelection);
</script>

<template>
  <div ref="main" class="graph">
    <div class="info">
      <span class="muted">{{ info }}</span>
      <span class="actions">
        <button type="button" title="Fit the picture to the window" @click="fit">Fit</button>
        <button type="button" title="Open in fullscreen" @click="fullscreen">Fullscreen</button>
      </span>
    </div>
    <div ref="container" class="canvas" role="img" aria-label="Dependency graph" />
    <div class="legend">
      <span title="A dependency that closes a cycle"><i class="line cycle" />Cycle (tangle)</span>
      <span title="Inheritance (extends/implements): is-a"><i class="line inheritance" />Inheritance</span>
      <span title="Dependency (method calls, parameters, instantiation): uses-a"><i class="line dependency" />Dependency</span>
      <span title="Composition (field type declarations): has-a"><i class="line composition" />Composition</span>
      <span title="Annotation usage"><i class="line annotation" />Annotation</span>
    </div>
  </div>
</template>

<style scoped>
.graph { display: flex; flex-direction: column; height: calc(100vh - 340px); min-height: 480px; border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden; background: var(--surface); }
.info { display: flex; justify-content: space-between; align-items: center; gap: var(--space-2); padding: var(--space-2) var(--space-3); background: var(--ag-header-bg); }
.actions { display: inline-flex; gap: var(--space-2); }
.canvas { flex: 1; min-height: 0; background: var(--surface); }
.legend { display: flex; flex-wrap: wrap; gap: var(--space-3); align-items: center; padding: var(--space-2); background: var(--ag-header-bg); border-top: 1px solid var(--border); font-size: 0.85em; color: var(--text-muted); }
.legend span { display: inline-flex; align-items: center; gap: var(--space-1); }
.line { display: inline-block; width: 24px; height: 0; border-top: 3px solid; }
.line.inheritance { border-color: #2c3e50; border-top-width: 2px; }
.line.dependency { border-color: #7f8c8d; border-top-style: dashed; }
.line.composition { border-color: #16a085; border-top-style: dotted; }
.line.annotation { border-color: #e67e22; border-top-style: dashed; }
.line.cycle { border-color: #b3261e; }
</style>
