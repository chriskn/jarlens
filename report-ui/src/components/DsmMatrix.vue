<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue';
import type { Row } from '../data/loader';
import { blend, cellKind, cellsByPair, parseColor, strength, textOn, type CellKind } from '../dsmCells';
import { cellRect, clampPan, fitView, gutterOf, hitTest, revealIndex, visibleRange, zoomAt, zoomLimits, type CellPos, type Size, type View } from '../dsmLayout';
import { aggregate, buildFlatTree, buildTree, dependenciesByCell, displayName, outlineName, rowsOfNode, startExpansion, packageOfId, siblingDependencies, visibleRows, type ClassDep, type TreeFilter } from '../dsmTree';
import { link } from '../links';

const props = defineProps<{
  nodes: Row[];
  packageDependencies: Row[];
  classDependencies: Row[];
  filter?: TreeFilter;
  /** The classes of `filter.classes` as one flat list, without packages. */
  flat?: boolean;
  /** The diagonal: internal coupling by package or class name. */
  internal?: ReadonlyMap<string, number>;
}>();

const CELL = 24;
const LABEL_FONT = 'system-ui, sans-serif';
const ZOOM_STEP = 1.25;
const LIGHT_TEXT = '#ffffff';
const DARK_TEXT = '#14171c';

const tree = computed(() => (props.flat ? buildFlatTree(props.nodes, props.filter?.classes ?? []) : buildTree(props.nodes, props.filter, { groupOwnClasses: true })));
const deps = computed<ClassDep[]>(() => props.classDependencies.map((d) => ({ from: String(d.from), to: String(d.to), cyclic: d.cyclic === true })));
const siblings = computed(() => siblingDependencies(tree.value, deps.value));

// A package is in a tangle if a package dependency says so, a class if a class dependency does.
const componentOfId = computed(() => {
  const map = new Map<string, string>();
  for (const d of [...props.packageDependencies, ...props.classDependencies]) {
    if (d.component) {
      map.set(String(d.from), String(d.component));
      map.set(String(d.to), String(d.component));
    }
  }
  return map;
});
const componentOf = (id: string) => componentOfId.value.get(packageOfId(id)) ?? '';
const internalOfRow = (id: string) => props.internal?.get(packageOfId(id));

// The matrix starts with the top package level (a single root opened, its children closed); for a filter of classes
// (a class tangle) the classes are the rows.
const expanded = ref<Set<string>>(props.filter?.classes ? allParents() : startExpansion(tree.value));
// A single root is the whole matrix; closing it would leave one row, so it has no toggle and stays open.
const pinned = computed(() => startExpansion(tree.value));
function allParents() {
  return new Set([...tree.value.nodes.values()].filter((x) => x.children.length > 0).map((x) => x.id));
}
const ordering = ref<'layered' | 'alphabetical'>('layered');
const colorMode = ref<'type' | 'strength'>('type');
const showCycles = ref(false); // tangle cells are violet only when asked for
// The node of the outline whose rows and columns are marked in the matrix.
const mark = ref<string>();
const markedRows = computed(() => new Set(mark.value ? rowsOfNode(tree.value, rows.value, mark.value) : []));
function revealMarked() {
  const first = markedRows.value.size > 0 ? Math.min(...markedRows.value) : undefined;
  if (first !== undefined) view.value = revealIndex(view.value, first, area.value, n.value, CELL);
}
function markNode(id: string) {
  mark.value = mark.value === id ? undefined : id;
  revealMarked();
}

const rows = computed(() => (ordering.value === 'layered'
  ? visibleRows(tree.value, expanded.value, siblings.value, componentOf)
  : visibleRows(tree.value, expanded.value, new Map(), () => '')));
const n = computed(() => rows.value.length);
const cells = computed(() => aggregate(tree.value, rows.value, deps.value, componentOf));
const byPair = computed(() => cellsByPair(cells.value, n.value));
const behindCell = computed(() => dependenciesByCell(tree.value, rows.value, deps.value));
const maxCount = computed(() => Math.max(...cells.value.map((c) => c.count), 1));

const isExpandable = (id: string) => (tree.value.nodes.get(id)?.children.length ?? 0) > 0;
function toggle(id: string) {
  if (pinned.value.has(id)) return;
  const next = new Set(expanded.value);
  if (next.has(id)) next.delete(id);
  else next.add(id);
  expanded.value = next;
}
const collapseAll = () => { expanded.value = new Set(pinned.value); };
function expandLevel() {
  const next = new Set(expanded.value);
  for (const id of rows.value) if (isExpandable(id)) next.add(id);
  expanded.value = next;
}
const expandAll = () => { expanded.value = allParents(); };

function ancestors(id: string): string[] {
  const chain: string[] = [];
  for (let node = tree.value.nodes.get(id); node; node = node.parent ? tree.value.nodes.get(node.parent) : undefined) chain.unshift(node.id);
  return chain;
}

// The outline: every row with the expanded packages above it, indented by depth, with a +/- in front of a node that has children.
// The pinned root (the whole matrix, always open) is no line of its own: its children start at the left.
const outline = computed(() => {
  const out: { id: string; depth: number; expandable: boolean; open: boolean; size: number; level: string }[] = [];
  const emitted = new Set<string>();
  for (const row of rows.value) {
    const chain = ancestors(row);
    chain.forEach((id, index) => {
      if (emitted.has(id)) return;
      emitted.add(id);
      if (pinned.value.has(id)) return;
      const node = tree.value.nodes.get(id)!;
      const depth = index - chain.slice(0, index).filter((x) => pinned.value.has(x)).length;
      out.push({ id, depth, expandable: node.children.length > 0 && !pinned.value.has(id), open: expanded.value.has(id) && node.children.length > 0, size: node.size, level: node.level });
    });
  }
  return out;
});

const prefix = computed(() => {
  const names = rows.value;
  if (names.length < 2) return '';
  let p = names[0];
  for (const name of names) while (!name.startsWith(p)) p = p.slice(0, -1);
  return p.slice(0, p.lastIndexOf('.') + 1);
});
const labels = computed(() => rows.value.map((id) => displayName(id.slice(prefix.value.length) || id)));

// --- the canvas ---
const wrap = ref<HTMLElement>();
const canvas = ref<HTMLCanvasElement>();
const box = ref<Size>({ width: 900, height: 640 });
// The margins for the row and column labels follow the longest label (measured bold, as a marked label is), up to a cap.
// Labels are drawn from a cell size of LABEL_SIZE px on. Below that the margin shrinks to COMPACT, so the matrix gets the room.
const LABEL_SIZE = 11;
const COMPACT = { left: 8, top: 8 };
const labelGutter = computed(() => {
  const ctx = document.createElement('canvas').getContext('2d');
  if (!ctx) return { left: 200, top: 110 };
  ctx.font = `bold 12px ${LABEL_FONT}`;
  const longest = Math.max(0, ...labels.value.map((l) => ctx.measureText(l).width));
  return { left: gutterOf(longest, 80, 360, 14), top: gutterOf(longest, 60, 280, 14) };
});
// A margin at the right and the bottom shows where the matrix ends.
const EDGE = 16;
const areaOf = (g: { left: number; top: number }): Size => ({ width: Math.max(1, box.value.width - g.left - EDGE), height: Math.max(1, box.value.height - g.top - EDGE) });
const gutter = computed(() => (view.value.zoom * CELL >= LABEL_SIZE ? labelGutter.value : COMPACT));
const area = computed<Size>(() => areaOf(gutter.value));
const limits = computed(() => zoomLimits(n.value, area.value, CELL));
const view = shallowRef<View>({ zoom: 1, panX: 0, panY: 0 });
const hover = ref<CellPos | undefined>();
const hoverAt = ref({ x: 0, y: 0 });
const selected = ref<CellPos | undefined>();
// The fit with the label margin, if the cells are big enough for labels then. Else the fit without it, held below the label size,
// so the margin does not change at once (a fit just above the label size would need the label margin again).
function fit() {
  const withLabels = fitView(n.value, areaOf(labelGutter.value), CELL);
  if (withLabels.zoom * CELL >= LABEL_SIZE) {
    view.value = withLabels;
    return;
  }
  const compact = areaOf(COMPACT);
  const bare = fitView(n.value, compact, CELL);
  view.value = bare.zoom * CELL < LABEL_SIZE ? bare : clampPan({ ...bare, zoom: (LABEL_SIZE - 0.01) / CELL }, n.value, compact, CELL);
}
let fitted = true;
const percent = computed(() => Math.round(view.value.zoom * 100));

const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

/** [text] cut to [width] pixels with an ellipsis, at its start (rows) or at its end (columns). */
function fitText(ctx: CanvasRenderingContext2D, text: string, width: number, cutAt: 'start' | 'end'): string {
  if (ctx.measureText(text).width <= width) return text;
  let keep = text;
  while (keep.length > 1 && ctx.measureText(cutAt === 'start' ? `…${keep}` : `${keep}…`).width > width) {
    keep = cutAt === 'start' ? keep.slice(1) : keep.slice(0, -1);
  }
  return cutAt === 'start' ? `…${keep}` : `${keep}…`;
}

function draw() {
  const el = canvas.value;
  const ctx = el?.getContext('2d');
  if (!el || !ctx) return;
  const dpr = window.devicePixelRatio || 1;
  const { width, height } = box.value;
  if (el.width !== Math.round(width * dpr) || el.height !== Math.round(height * dpr)) {
    el.width = Math.round(width * dpr);
    el.height = Math.round(height * dpr);
  }
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  const colors = {
    surface: css('--surface'), text: css('--text'), muted: css('--text-muted'), border: css('--border'), accent: css('--accent'),
    forward: css('--level-ok'), backward: css('--level-critical'), tangle: css('--cycle')
  };
  const fill: Record<CellKind, string> = { diagonal: colors.accent, forward: colors.forward, backward: colors.backward, tangle: colors.tangle };
  ctx.fillStyle = colors.surface;
  ctx.fillRect(0, 0, width, height);
  const v = view.value;
  const size = CELL * v.zoom;
  const range = visibleRange(v, area.value, n.value, CELL);
  const a = area.value;

  ctx.save();
  ctx.translate(gutter.value.left, gutter.value.top);
  ctx.beginPath();
  ctx.rect(0, 0, a.width, a.height);
  ctx.clip();

  // the row and column under the mouse
  if (hover.value) {
    ctx.fillStyle = colors.border;
    ctx.globalAlpha = 0.45;
    const r = cellRect(v, hover.value.row, hover.value.col, CELL);
    ctx.fillRect(0, r.y, a.width, r.height);
    ctx.fillRect(r.x, 0, r.width, a.height);
    ctx.globalAlpha = 1;
  }
  // the rows and columns of the node chosen in the outline
  ctx.fillStyle = colors.muted;
  ctx.globalAlpha = 0.14;
  for (let i = range.row0; i < range.row1; i++) {
    if (markedRows.value.has(i)) ctx.fillRect(0, v.panY + i * size, a.width, size);
  }
  for (let i = range.col0; i < range.col1; i++) {
    if (markedRows.value.has(i)) ctx.fillRect(v.panX + i * size, 0, size, a.height);
  }
  ctx.globalAlpha = 1;
  if (size >= 6) {
    ctx.strokeStyle = colors.border;
    ctx.lineWidth = 1;
    ctx.beginPath();
    for (let i = range.row0; i <= range.row1; i++) { const y = Math.round(v.panY + i * size) + 0.5; ctx.moveTo(v.panX, y); ctx.lineTo(v.panX + n.value * size, y); }
    for (let i = range.col0; i <= range.col1; i++) { const x = Math.round(v.panX + i * size) + 0.5; ctx.moveTo(x, v.panY); ctx.lineTo(x, v.panY + n.value * size); }
    ctx.stroke();
  }

  const showNumbers = size >= 18;
  ctx.font = `${Math.min(12, size * 0.5)}px ${LABEL_FONT}`;
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  const paint = (row: number, col: number, kind: CellKind, count: number, text: string) => {
    const r = cellRect(v, row, col, CELL);
    // by strength every cell is blue, except a tangle cell when cycles are coloured: it stays violet
    const byStrength = colorMode.value === 'strength' && kind !== 'diagonal' && kind !== 'tangle';
    ctx.fillStyle = byStrength ? colors.accent : fill[kind];
    ctx.globalAlpha = kind === 'diagonal' ? 0.18 : strength(count, maxCount.value);
    const alpha = ctx.globalAlpha;
    ctx.fillRect(r.x + 1, r.y + 1, r.width - 1, r.height - 1);
    ctx.globalAlpha = 1;
    if (showNumbers && text) {
      // the number is light or dark, whichever reads better on the color the cell really has over the surface
      const solid = parseColor(String(ctx.fillStyle));
      const ground = parseColor(colors.surface);
      ctx.fillStyle = solid && ground ? textOn(blend(solid, ground, alpha), LIGHT_TEXT, DARK_TEXT) : colors.text;
      ctx.fillText(text, r.x + r.width / 2, r.y + r.height / 2);
    }
  };
  for (let i = range.row0; i < range.row1; i++) {
    const own = internalOfRow(rows.value[i]);
    paint(i, i, 'diagonal', 1, own ? String(own) : '');
  }
  for (const c of cells.value) {
    if (c.row < range.row0 || c.row >= range.row1 || c.col < range.col0 || c.col >= range.col1) continue;
    paint(c.row, c.col, cellKind(c.row, c.col, c.cyclic && showCycles.value), c.count, String(c.count));
  }
  if (selected.value) {
    const r = cellRect(v, selected.value.row, selected.value.col, CELL);
    ctx.strokeStyle = colors.text;
    ctx.lineWidth = 2;
    ctx.strokeRect(r.x + 1, r.y + 1, r.width - 2, r.height - 2);
  }
  ctx.restore();

  // the labels of the visible rows and columns
  if (size >= LABEL_SIZE) {
    const font = `${Math.min(12, size - 3)}px ${LABEL_FONT}`;
    ctx.font = font;
    ctx.fillStyle = colors.text;
    ctx.save();
    ctx.beginPath();
    ctx.rect(0, gutter.value.top, gutter.value.left, a.height);
    ctx.clip();
    ctx.textAlign = 'right';
    ctx.textBaseline = 'middle';
    for (let i = range.row0; i < range.row1; i++) {
      ctx.fillStyle = hover.value?.row === i ? colors.accent : colors.text;
      ctx.font = markedRows.value.has(i) ? `bold ${font}` : font;
      ctx.fillText(fitText(ctx, labels.value[i], gutter.value.left - 10, 'start'), gutter.value.left - 6, gutter.value.top + v.panY + (i + 0.5) * size);
    }
    ctx.restore();
    ctx.save();
    ctx.beginPath();
    ctx.rect(gutter.value.left, 0, a.width, gutter.value.top);
    ctx.clip();
    ctx.textAlign = 'left';
    ctx.textBaseline = 'middle';
    for (let i = range.col0; i < range.col1; i++) {
      ctx.save();
      ctx.translate(gutter.value.left + v.panX + (i + 0.5) * size, gutter.value.top - 6);
      ctx.rotate(-Math.PI / 2);
      ctx.fillStyle = hover.value?.col === i ? colors.accent : colors.text;
      ctx.font = markedRows.value.has(i) ? `bold ${font}` : font;
      ctx.fillText(fitText(ctx, labels.value[i], gutter.value.top - 10, 'end'), 0, 0);
      ctx.restore();
    }
    ctx.restore();
  }
}

let frame = 0;
function schedule() {
  if (frame) return;
  frame = requestAnimationFrame(() => { frame = 0; draw(); });
}

function resize() {
  if (!wrap.value) return;
  box.value = { width: Math.max(320, wrap.value.clientWidth), height: Math.max(420, wrap.value.clientHeight) };
}

let observer: ResizeObserver | undefined;
onMounted(() => {
  resize();
  fit();
  if (wrap.value && typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(resize);
    observer.observe(wrap.value);
  }
  schedule();
});
onBeforeUnmount(() => {
  observer?.disconnect();
  if (frame) cancelAnimationFrame(frame);
});

// A new set of rows or a new window size opens the fit again, as long as the user has not moved the view.
watch([n, ordering], () => { selected.value = undefined; hover.value = undefined; fitted = true; fit(); });
watch(area, () => { if (fitted) fit(); else view.value = clampPan(view.value, n.value, area.value, CELL); });
watch([view, hover, selected, rows, cells, colorMode, showCycles, markedRows, box], schedule, { flush: 'post' });

// --- the mouse ---
let drag: { x: number; y: number; view: View; moved: boolean } | undefined;
const pointOf = (e: PointerEvent | WheelEvent) => {
  const r = canvas.value!.getBoundingClientRect();
  return { x: e.clientX - r.left - gutter.value.left, y: e.clientY - r.top - gutter.value.top };
};
function resetView() {
  fitted = true;
  fit();
}
function setView(next: View) {
  fitted = false;
  view.value = clampPan(next, n.value, area.value, CELL);
}
function zoomBy(factor: number, x = area.value.width / 2, y = area.value.height / 2) {
  setView(zoomAt(view.value, factor, x, y, limits.value));
}
function onWheel(e: WheelEvent) {
  const p = pointOf(e);
  zoomBy(e.deltaY < 0 ? ZOOM_STEP : 1 / ZOOM_STEP, p.x, p.y);
}
function onDown(e: PointerEvent) {
  const p = pointOf(e);
  drag = { x: p.x, y: p.y, view: view.value, moved: false };
  canvas.value?.setPointerCapture(e.pointerId);
}
function onMove(e: PointerEvent) {
  const p = pointOf(e);
  if (drag) {
    if (Math.abs(p.x - drag.x) + Math.abs(p.y - drag.y) > 3) drag.moved = true;
    if (drag.moved) setView({ ...drag.view, panX: drag.view.panX + p.x - drag.x, panY: drag.view.panY + p.y - drag.y });
    return;
  }
  const hit = p.x >= 0 && p.y >= 0 ? hitTest(view.value, p.x, p.y, n.value, CELL) : undefined;
  hover.value = hit && hover.value?.row === hit.row && hover.value?.col === hit.col ? hover.value : hit;
  hoverAt.value = { x: p.x + gutter.value.left, y: p.y + gutter.value.top };
}
function onUp(e: PointerEvent) {
  const p = pointOf(e);
  if (drag && !drag.moved && p.x >= 0 && p.y >= 0) {
    const hit = hitTest(view.value, p.x, p.y, n.value, CELL);
    // a click on an empty cell or on the diagonal shows no details (and closes the ones shown)
    const filled = hit && hit.row !== hit.col && (behindCell.value.get(hit.row * n.value + hit.col)?.length ?? 0) > 0;
    selected.value = filled ? hit : undefined;
  }
  drag = undefined;
  canvas.value?.releasePointerCapture(e.pointerId);
}
// A double click opens the row and the column of the cell into their children, and marks what was opened.
async function onDoubleClick(e: MouseEvent) {
  const p = pointOf(e as PointerEvent);
  const hit = p.x >= 0 && p.y >= 0 ? hitTest(view.value, p.x, p.y, n.value, CELL) : undefined;
  if (!hit) return;
  const opening = [...new Set([rows.value[hit.row], rows.value[hit.col]])].filter(isExpandable);
  if (opening.length === 0) return;
  const next = new Set(expanded.value);
  opening.forEach((id) => next.add(id));
  expanded.value = next;
  await nextTick(); // the rows are new now, and the view has been fitted again
  mark.value = opening[0];
  revealMarked();
}
const onLeave = () => { if (!drag) hover.value = undefined; };

// --- the tooltip and the list behind a cell ---
const KIND_TEXT: Record<CellKind, string> = {
  diagonal: 'internal coupling', forward: 'forward, along the layers', backward: 'against the layering', tangle: 'inside a tangle'
};
const tip = computed(() => {
  const h = hover.value;
  if (!h) return undefined;
  if (h.row === h.col) {
    const own = internalOfRow(rows.value[h.row]);
    return { title: displayName(rows.value[h.row]), line: own === undefined ? 'no internal coupling known' : `${own} internal coupling`, pairs: [] as ClassDep[] };
  }
  const cell = byPair.value.get(h.row * n.value + h.col);
  if (!cell) return { title: `${displayName(rows.value[h.row])} → ${displayName(rows.value[h.col])}`, line: 'no dependency', pairs: [] as ClassDep[] };
  const kind = cellKind(h.row, h.col, cell.cyclic);
  return {
    title: `${displayName(rows.value[h.row])} depends on ${displayName(rows.value[h.col])}`,
    line: `${cell.count} class ${cell.count === 1 ? 'dependency' : 'dependencies'}, ${KIND_TEXT[kind]}`,
    pairs: (behindCell.value.get(h.row * n.value + h.col) ?? []).slice(0, 5)
  };
});
const tipStyle = computed(() => {
  const right = hoverAt.value.x > box.value.width - 360;
  return { top: `${hoverAt.value.y + 14}px`, ...(right ? { right: `${box.value.width - hoverAt.value.x + 14}px` } : { left: `${hoverAt.value.x + 14}px` }) };
});
const short = (name: string) => name.slice(name.lastIndexOf('.') + 1);

const behind = computed(() => (selected.value ? behindCell.value.get(selected.value.row * n.value + selected.value.col) ?? [] : []));
const typeOf = (d: ClassDep) => props.classDependencies.find((x) => x.from === d.from && x.to === d.to)?.type ?? '';
</script>

<template>
  <div class="dsm">
    <div class="controls">
      <section v-if="!flat">
        <h4>Hierarchy</h4>
        <div class="row">
          <button type="button" :disabled="expanded.size === pinned.size" @click="collapseAll">Collapse all</button>
          <button type="button" @click="expandLevel">Expand one level</button>
          <button type="button" @click="expandAll">Expand all</button>
        </div>
      </section>
      <section>
        <h4>Order</h4>
        <select v-model="ordering" aria-label="Order">
          <option value="layered">Layered</option>
          <option value="alphabetical">Alphabetical</option>
        </select>
      </section>
      <section>
        <h4>Colors</h4>
        <div class="row">
          <select v-model="colorMode" aria-label="Colors">
            <option value="type">By type</option>
            <option value="strength">By strength</option>
          </select>
          <label class="inline"><input v-model="showCycles" type="checkbox"> Color tangles</label>
        </div>
      </section>
      <section>
        <h4>Zoom</h4>
        <div class="row">
          <button type="button" title="Zoom out" :disabled="view.zoom <= limits.min" @click="zoomBy(1 / ZOOM_STEP)">−</button>
          <span class="percent">{{ percent }} %</span>
          <button type="button" title="Zoom in" :disabled="view.zoom >= limits.max" @click="zoomBy(ZOOM_STEP)">+</button>
          <button type="button" title="Fit the matrix to the window" @click="resetView">Reset</button>
        </div>
      </section>
      <span class="muted count">{{ n }} rows, {{ cells.length }} cells</span>
    </div>
    <div class="body">
      <ul class="outline" aria-label="Hierarchy">
        <li v-for="item in outline" :key="item.id" :style="{ paddingLeft: item.depth * 14 + 'px' }">
          <button v-if="item.expandable" type="button" class="toggle" :aria-expanded="item.open" :title="item.open ? 'Collapse' : 'Expand'" @click="toggle(item.id)">{{ item.open ? '−' : '+' }}</button>
          <span v-else class="toggle none" />
          <span :class="['name', item.level, { marked: mark === item.id }]" :title="item.id" @click="markNode(item.id)">{{ outlineName(tree, item.id) }}</span>
          <span v-if="item.level === 'package'" class="muted size">{{ item.size }}</span>
        </li>
      </ul>
      <div ref="wrap" class="matrix">
        <canvas
          ref="canvas"
          :style="{ width: box.width + 'px', height: box.height + 'px' }"
          @wheel.prevent="onWheel"
          @pointerdown="onDown"
          @pointermove="onMove"
          @pointerup="onUp"
          @dblclick="onDoubleClick"
          @pointerleave="onLeave"
        />
        <div v-if="tip" class="tip" :style="tipStyle">
          <b>{{ tip!.title }}</b>
          <div>{{ tip!.line }}</div>
          <ul v-if="tip!.pairs.length">
            <li v-for="d in tip!.pairs" :key="d.from + d.to">{{ short(d.from) }} → {{ short(d.to) }}</li>
          </ul>
        </div>
      </div>
    </div>
    <ul class="legend" aria-label="Legend">
      <template v-if="colorMode === 'type'">
        <li><i class="swatch diagonal" />Internal coupling (diagonal)</li>
        <li><i class="swatch forward" />Forward, along the layers</li>
        <li><i class="swatch backward" />Against the layering</li>
      </template>
      <li v-else><i class="swatch strength" />More class dependencies, darker</li>
      <li v-if="showCycles"><i class="swatch tangle" />Inside a tangle</li>
    </ul>
    <section v-if="selected" class="behind card">
      <header>
        <h3>{{ displayName(rows[selected.row]) }} depends on {{ displayName(rows[selected.col]) }}</h3>
        <button type="button" aria-label="Close the details" @click="selected = undefined">Close</button>
      </header>
      <table>
        <thead><tr><th>From</th><th>To</th><th>Type</th></tr></thead>
        <tbody>
          <tr v-for="d in behind.slice(0, 100)" :key="d.from + d.to">
            <td><a :href="link('metrics', { class: d.from })">{{ d.from }}</a></td>
            <td><a :href="link('metrics', { class: d.to })">{{ d.to }}</a></td>
            <td>{{ typeOf(d) }}</td>
          </tr>
        </tbody>
      </table>
      <p v-if="behind.length > 100" class="muted">{{ behind.length - 100 }} more dependencies.</p>
    </section>
  </div>
</template>

<style scoped>
.dsm { display: flex; flex-direction: column; height: 100%; }
.controls { display: flex; flex-wrap: wrap; align-items: flex-end; gap: var(--space-2) var(--space-4); margin-bottom: var(--space-2); padding: var(--space-2) var(--space-3); background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); }
.controls section { display: flex; flex-direction: column; gap: var(--space-1); }
.controls section + section { padding-left: var(--space-4); border-left: 1px solid var(--border); }
h4 { margin: 0; color: var(--text-muted); font-size: var(--fs-2); font-weight: 600; }
.row { display: flex; align-items: center; gap: var(--space-2); }
label.inline { display: inline-flex; align-items: center; gap: var(--space-1); white-space: nowrap; }
select { font: inherit; background: var(--surface); color: var(--text); border: 1px solid var(--border-strong); border-radius: var(--radius); padding: var(--space-1) var(--space-2); }
.percent { min-width: 4ch; text-align: center; }
.count { margin-left: auto; }
.body { display: grid; grid-template-columns: minmax(180px, 260px) 1fr; grid-template-rows: minmax(0, 1fr); gap: var(--space-3); flex: 1; min-height: 420px; }
.outline { list-style: none; margin: 0; padding: var(--space-2); min-height: 0; overflow: auto; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); font-size: 0.9em; }
.outline li { display: flex; align-items: center; gap: var(--space-1); white-space: nowrap; }
.toggle { width: 18px; height: 18px; padding: 0; line-height: 1; display: inline-flex; align-items: center; justify-content: center; flex: none; }
.toggle.none { visibility: hidden; }
.name { cursor: pointer; padding: 0 2px; border-radius: 3px; }
.name.package { font-weight: 600; }
.name.marked { background: var(--border); }
.size { font-size: 0.85em; }
.matrix { position: relative; min-width: 0; min-height: 0; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden; }
canvas { position: absolute; inset: 0; display: block; cursor: grab; touch-action: none; }
canvas:active { cursor: grabbing; }
.tip { position: absolute; pointer-events: none; max-width: 340px; padding: var(--space-1) var(--space-2); background: var(--surface); color: var(--text); border: 1px solid var(--border-strong); border-radius: var(--radius); font-size: 0.85em; word-break: break-all; box-shadow: 0 2px 8px rgb(0 0 0 / 0.2); }
.tip ul { margin: var(--space-1) 0 0; padding-left: 1.1em; }
.legend { display: flex; flex-wrap: wrap; gap: var(--space-3); list-style: none; margin: var(--space-2) 0 0; padding: 0; font-size: 0.85em; color: var(--text-muted); flex: none; }
.legend li { display: inline-flex; align-items: center; gap: var(--space-1); }
.swatch { width: 14px; height: 14px; border: 1px solid var(--border-strong); display: inline-block; }
.swatch.diagonal { background: var(--accent); opacity: 0.4; }
.swatch.forward { background: var(--level-ok); }
.swatch.backward { background: var(--level-critical); }
.swatch.tangle { background: var(--cycle); }
.swatch.strength { background: linear-gradient(90deg, transparent, var(--accent)); }
.behind { margin-top: var(--space-3); flex: none; }
.behind header { display: flex; align-items: flex-start; justify-content: space-between; gap: var(--space-3); margin-bottom: var(--space-2); }
.behind h3 { margin: 0; font-size: 1rem; word-break: break-all; }
.behind header button { flex: none; }
table { border-collapse: collapse; width: 100%; }
th, td { padding: 2px var(--space-2); border-bottom: 1px solid var(--border); text-align: left; word-break: break-all; }
th { color: var(--text-muted); font-size: 0.85em; }
@media (max-width: 800px) {
  .body { grid-template-columns: 1fr; }
  .controls section + section { padding-left: 0; border-left: 0; }
}
</style>
