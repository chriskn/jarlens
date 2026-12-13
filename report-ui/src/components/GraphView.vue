<script setup lang="ts">
import Icon from './Icon.vue';
// One picture of the dependency graph: the boxes of a level or the classes of a package. The page decides what is drawn;
// this component draws it, marks the selection and the search hits, and reports clicks.
import cytoscape from 'cytoscape';
import type { Core, ElementDefinition, NodeSingular } from 'cytoscape';
import dagre from 'cytoscape-dagre';
import fcose from 'cytoscape-fcose';
import { onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { BOX_PADDING, CLASS_HEIGHT } from '../graphUnfold';
import { tuning } from '../graphBudget';
import { isInert, type ViewSets } from '../graphFilters';
import { NODE_HEIGHT } from '../graph';

cytoscape.use(dagre);
cytoscape.use(fcose);
const MAX_FIT_ZOOM = 1.2;
const BUTTON = 26;

const props = defineProps<{
  elements: ElementDefinition[]; layout: Record<string, unknown>; view: ViewSets; highlightTangles: boolean; highlightTop5: boolean; hideInternal: boolean; budget: number; fullscreen?: boolean; selected?: string; relayout?: { id: number; options: Record<string, unknown> }; centre?: { id: number; target: string }
}>();
const emit = defineEmits<{ select: [id: string | undefined]; zoomIn: [id: string]; toggle: [id: string]; laying: [busy: boolean]; fullscreen: [] }>();

const main = ref<HTMLElement>();
const container = ref<HTMLElement>();
const counts = ref('');
let cy: Core | undefined;

const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

function style(): cytoscape.StylesheetJson {
  const text = css('--text');
  const surface = css('--surface');
  const border = css('--border-strong');
  const edge = '#8a919c';
  const cycle = css('--cycle');
  return [
    { selector: 'node.package', style: { shape: 'roundrectangle', width: 'data(width)', height: NODE_HEIGHT, 'background-color': surface, 'border-width': 2, 'border-color': border, label: 'data(label)', 'text-wrap': 'wrap', 'text-valign': 'center', 'text-halign': 'center', 'font-size': 16.5, color: text } },
    { selector: 'node[icon]', style: { 'background-image': 'data(icon)', 'background-fit': 'none', 'background-width': '16px', 'background-height': '16px', 'background-position-x': '100%', 'background-position-y': '0%', 'background-offset-x': -5, 'background-offset-y': 5, 'background-clip': 'none' } },
    { selector: 'node.package.unfolded', style: { 'background-color': css('--accent'), 'background-opacity': 0.05, 'border-style': 'dashed', 'border-width': 2, 'border-color': css('--accent'), padding: BOX_PADDING, 'text-valign': 'top', 'text-halign': 'center', 'text-margin-y': 24 } },
    { selector: 'edge.cross', style: { 'line-style': 'solid' } },
    { selector: 'node.class', style: { shape: 'rectangle', width: 'data(width)', height: CLASS_HEIGHT, 'background-color': surface, 'border-width': 1.5, 'border-color': border, label: 'data(label)', 'text-wrap': 'wrap', 'text-valign': 'center', 'text-halign': 'center', 'font-size': 14.3, color: text } },
    { selector: 'node.package.tangle.hl', style: { 'border-color': cycle, 'border-width': 3 } },
    { selector: 'node.top5.hl5', style: { 'border-style': 'double', 'border-width': 6, 'border-color': css('--level-high') } },
    { selector: 'node:selected', style: { 'border-color': css('--accent'), 'border-width': 5 } },
    { selector: 'edge', style: { width: 'data(width)', 'line-color': edge, 'target-arrow-color': edge, 'target-arrow-shape': 'triangle', 'curve-style': 'bezier', label: 'data(label)', 'font-size': 14, color: text, 'text-background-color': surface, 'text-background-opacity': 1, 'text-background-padding': '3px' } },
    { selector: 'edge.class-edge', style: { width: 1.2, label: '', opacity: 0.6 } },
    { selector: 'edge[type = "INHERITANCE"]', style: { 'line-style': 'solid', 'line-color': '#2c3e50', 'target-arrow-color': '#2c3e50', 'target-arrow-shape': 'triangle', 'target-arrow-fill': 'hollow', width: 2 } },
    { selector: 'edge[type = "DEPENDENCY"]', style: { 'line-style': 'dashed', 'line-color': '#7f8c8d', 'target-arrow-color': '#7f8c8d', 'target-arrow-shape': 'vee' } },
    { selector: 'edge[type = "COMPOSITION"]', style: { 'line-style': 'dotted', 'line-color': '#16a085', 'target-arrow-color': '#16a085', 'target-arrow-shape': 'vee' } },
    { selector: 'edge[type = "ANNOTATION"]', style: { 'line-style': 'dashed', 'line-color': '#e67e22', 'target-arrow-color': '#e67e22', 'target-arrow-shape': 'diamond', 'target-arrow-fill': 'hollow' } },
    { selector: 'edge.cycle.hl', style: { 'line-color': cycle, 'target-arrow-color': cycle, 'z-index': 999 } },
    { selector: 'edge.class-edge.cycle.hl', style: { width: 1.5 } },
    { selector: '.hover', style: { 'underlay-color': css('--accent'), 'underlay-opacity': 0.18, 'underlay-padding': 6 } },
    { selector: 'edge.hover', style: { width: 3, opacity: 1, 'z-index': 1000 } },
    { selector: '.dim', style: { opacity: 0.15 } },
    { selector: '.out', style: { opacity: 0.08 } },
    { selector: '.hidden', style: { display: 'none' } }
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
  applyView();
  applySelection();
}

const VIEW_CLASSES = ['hidden', 'dim', 'out', 'top5', 'hl', 'hl5'];

/**
 * Sets the state of the whole picture in one batch, by classes: hidden (display none, no new layout), dim (search),
 * out (further than the focus depth), top5, and whether cycles and the top 5 are highlighted. An edge follows its
 * ends; a hidden node hides its edges.
 */
function applyView() {
  if (!cy) return;
  const graph = cy;
  const { hidden, dim, far, top5 } = props.view;
  graph.batch(() => {
    graph.elements().removeClass(VIEW_CLASSES.join(' '));
    if (props.highlightTangles) graph.elements().addClass('hl');
    if (props.highlightTop5) graph.elements().addClass('hl5');
    graph.nodes().forEach((n) => {
      const id = n.id();
      if (hidden.has(id)) n.addClass('hidden');
      else if (dim.has(id)) n.addClass('dim');
      if (far.has(id)) n.addClass('out');
      if (top5.has(id)) n.addClass('top5');
    });
    graph.edges().forEach((e) => {
      const a = e.source().id();
      const b = e.target().id();
      if (hidden.has(a) || hidden.has(b) || (props.hideInternal && e.hasClass('internal'))) e.addClass('hidden');
      else if (dim.has(a) || dim.has(b)) e.addClass('dim');
      if (far.has(a) || far.has(b)) e.addClass('out');
    });
  });
  const total = graph.nodes().length;
  const shown = graph.nodes().not('.hidden').length;
  counts.value = shown < total
    ? `${shown} of ${total} nodes shown (${total - shown} hidden), node budget ${props.budget}`
    : `${total} of ${props.budget} nodes (node budget)`;
}

// the events of the picture run in one animation frame, so a burst of them costs one pass
let frame = 0;
const later = (job: () => void) => {
  cancelAnimationFrame(frame);
  frame = requestAnimationFrame(job);
};

function hover(node: NodeSingular | undefined) {
  if (!cy) return;
  const graph = cy;
  later(() => {
    graph.batch(() => {
      graph.elements().removeClass('hover');
      if (node && node.connectedEdges().length <= tuning('hoverEdgeLimit')) node.closedNeighborhood().addClass('hover');
    });
  });
}

/** The selected node is marked; nothing else changes (what fades around it is the focus depth of the controls). */
function applySelection() {
  if (!cy) return;
  const graph = cy;
  graph.elements().unselect();
  const node = props.selected ? graph.getElementById(props.selected) : undefined;
  if (node && node.nonempty()) node.select();
}

function build() {
  cy = cytoscape({ container: container.value!, style: style(), minZoom: 0.1, maxZoom: 3, wheelSensitivity: 0.6 });
  // a node the filters hid, dimmed or faded is not part of the view: it neither lights up nor takes a click
  const inert = (node: NodeSingular) => isInert((name) => node.hasClass(name));
  cy.on('tap', 'node', (event) => {
    const node = event.target as NodeSingular;
    if (inert(node)) return;
    // the button of a box sits in its top right corner
    const box = node.boundingBox({ includeLabels: false, includeOverlays: false });
    const corner = event.position.x >= box.x2 - BUTTON && event.position.y <= box.y1 + BUTTON;
    if (node.data('unfoldable') && corner) emit('toggle', node.id());
    else emit('select', node.id());
  });
  cy.on('tap', (event) => {
    if (event.target === cy) emit('select', undefined);
  });
  cy.on('dbltap', 'node', (event) => {
    if (!inert(event.target as NodeSingular)) emit('zoomIn', (event.target as NodeSingular).id());
  });
  cy.on('mouseout', 'node', () => hover(undefined));
  cy.on('mouseover', 'node', (event) => {
    const node = event.target as NodeSingular;
    hover(inert(node) ? undefined : node);
  });
  draw();
}

/** A layout the user asked for: "laying out" is shown first, so the browser paints it before the work blocks it. */
async function relayout() {
  if (!cy || !props.relayout) return;
  const graph = cy;
  const { options } = props.relayout;
  emit('laying', true);
  await new Promise<void>((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve())));
  try {
    graph.layout({ ...options, animate: false } as unknown as cytoscape.LayoutOptions).run();
  } finally {
    emit('laying', false);
  }
}

function fit() {
  cy?.fit(undefined, 40);
}

onMounted(build);
onBeforeUnmount(() => {
  cancelAnimationFrame(frame);
  cy?.destroy();
});
watch(() => props.elements, draw);
watch(() => [props.view, props.highlightTangles, props.highlightTop5, props.hideInternal], () => later(applyView));
watch(() => props.selected, applySelection);
watch(() => props.relayout?.id, () => void relayout());
// a node that was asked for (a search hit) is brought to the middle; selecting one by click does not move the picture
watch(() => props.centre?.id, () => {
  const node = cy && props.centre ? cy.getElementById(props.centre.target) : undefined;
  if (node && node.nonempty()) cy?.animate({ center: { eles: node } }, { duration: 250 });
});
</script>

<template>
  <div ref="main" class="graph">
    <div class="info">
      <slot />
      <span class="actions">
        <button type="button" class="btn-icon" title="Fit the picture to the window" aria-label="Fit the picture to the window" @click="fit"><Icon name="fit" /></button>
        <button type="button" class="btn-icon" :title="fullscreen ? 'Close the fullscreen' : 'Open in fullscreen'" :aria-label="fullscreen ? 'Close the fullscreen' : 'Open in fullscreen'" @click="emit('fullscreen')"><Icon :name="fullscreen ? 'minimize' : 'maximize'" /></button>
      </span>
    </div>
    <div ref="container" class="canvas" role="img" aria-label="Dependency graph" />
    <div class="legend">
      <span class="counts muted">{{ counts }}</span>
      <span title="A dependency between two members of the same tangle"><i class="line cycle" />Dependency in a tangle</span>
      <span title="A package that is unfolded: its packages and classes are inside it. The minus at its corner folds it"><i class="mark unfolded" />Unfolded package</span>
      <span title="The five most coupled nodes (Ca + Ce) that are shown"><i class="mark top5" />5 most coupled</span>
      <span title="Inheritance (extends/implements): is-a"><i class="line inheritance" />Inheritance</span>
      <span title="Dependency (method calls, parameters, instantiation): uses-a"><i class="line dependency" />Dependency</span>
      <span title="Composition (field type declarations): has-a"><i class="line composition" />Composition</span>
      <span title="Annotation usage"><i class="line annotation" />Annotation</span>
    </div>
  </div>
</template>

<style scoped>
.graph { display: flex; flex-direction: column; height: var(--graph-height, calc(100vh - 220px)); min-height: 360px; border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden; background: var(--surface); }
.info { display: flex; justify-content: space-between; align-items: center; gap: var(--space-2); padding: var(--space-2) var(--space-3); background: var(--ag-header-bg); }
.actions { display: inline-flex; gap: var(--space-2); }
.counts { order: 99; margin-left: auto; }
.canvas { flex: 1; min-height: 0; background: var(--surface); }
.legend { display: flex; flex-wrap: wrap; gap: var(--space-3); align-items: center; padding: var(--space-2); background: var(--ag-header-bg); border-top: 1px solid var(--border); font-size: 0.85em; color: var(--text-muted); }
.legend span { display: inline-flex; align-items: center; gap: var(--space-1); }
.line { display: inline-block; width: 24px; height: 0; border-top: 3px solid; }
.line.inheritance { border-color: #2c3e50; border-top-width: 2px; }
.line.dependency { border-color: #7f8c8d; border-top-style: dashed; }
.line.composition { border-color: #16a085; border-top-style: dotted; }
.line.annotation { border-color: #e67e22; border-top-style: dashed; }
.line.cycle { border-color: var(--cycle); }
.mark.unfolded { display: inline-block; width: 18px; height: 12px; border: 2px dashed var(--accent); border-radius: 3px; background: var(--accent-bg); }
.mark.top5 { display: inline-block; width: 18px; height: 12px; border: 4px double var(--level-high); border-radius: 3px; }
</style>
