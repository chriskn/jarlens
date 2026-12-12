<script setup lang="ts">
import { computed } from 'vue';
import { relativeName, rootPackage } from '../cells';
import type { MatrixRow } from '../hotspotMap';

export interface MatrixColumn { key: string; title: string; color: string; full?: string }

const props = withDefaults(defineProps<{ columns: MatrixColumn[]; rows: MatrixRow[]; nameLabel: string; nameHref?: (name: string) => string; limit?: number; markable?: boolean; marked?: string }>(), { limit: 12, nameHref: undefined, markable: false, marked: undefined });
const emit = defineEmits<{ pick: [name: string] }>();

// names show relative to the root package of the JAR; the tooltip has the whole name
const root = rootPackage();
const shown = computed(() => props.rows.slice(0, props.limit));
const hidden = computed(() => props.rows.length - shown.value.length);
</script>

<template>
  <div class="scroll"><table>
    <colgroup><col /><col v-for="c in columns" :key="c.key" class="markcol" /></colgroup>
    <thead>
      <tr>
        <th>{{ nameLabel }}</th>
        <th v-for="c in columns" :key="c.key" class="mark" :title="c.full">{{ c.title }}</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="row in shown" :key="row.name" :class="{ marked: marked === row.name }">
        <td class="name mono" :title="row.name">
          <button v-if="markable" type="button" class="pick mono" :aria-pressed="marked === row.name" @click="emit('pick', row.name)">{{ relativeName(row.name, root) }}</button>
          <a v-else :href="nameHref?.(row.name)">{{ relativeName(row.name, root) }}</a>
        </td>
        <td v-for="(c, i) in columns" :key="c.key" class="mark" :title="row.marks[i] ? `In ${c.title}` : undefined">
          <span v-if="row.marks[i]" class="dot" :style="{ background: c.color }" />
          <span v-else class="muted">·</span>
        </td>
      </tr>
      <tr v-if="rows.length === 0"><td :colspan="columns.length + 1" class="muted">Nothing is in a hotspot list.</td></tr>
    </tbody>
    <tfoot v-if="hidden > 0">
      <tr><td :colspan="columns.length + 1" class="muted">and {{ hidden }} more, each in fewer lists</td></tr>
    </tfoot>
  </table></div>
</template>

<style scoped>
.scroll { overflow-x: auto; }
table { border-collapse: collapse; width: 100%; table-layout: fixed; font-size: 12px; }
.markcol { width: 4.6em; }
th, td { padding: var(--space-1) var(--space-2); text-align: left; border-bottom: 1px solid var(--border); }
th { font-weight: 600; color: var(--text-muted); font-size: 11px; vertical-align: bottom; }
tfoot td { font-size: var(--fs-1); border-bottom: 0; padding-left: 0; }
tr > :first-child { padding-left: 0; }
tr > :last-child { padding-right: 0; }
.name { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.mark { text-align: center; }
.pick { all: unset; cursor: pointer; color: var(--accent); }
.pick:hover, .pick:focus-visible { text-decoration: underline; }
.marked { background: var(--ag-hover); }
.marked .pick { font-weight: 700; }
.dot { display: inline-block; width: 12px; height: 12px; border-radius: 50%; vertical-align: middle; }
</style>
