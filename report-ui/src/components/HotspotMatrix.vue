<script setup lang="ts">
import { computed } from 'vue';
import { relativeName, rootPackage } from '../cells';
import type { MatrixRow } from '../hotspotMap';

export interface MatrixColumn { key: string; title: string; color: string }

const props = withDefaults(defineProps<{ columns: MatrixColumn[]; rows: MatrixRow[]; nameLabel: string; nameHref: (name: string) => string; limit?: number; split?: boolean }>(), { limit: 12, split: false });

// names show relative to the root package of the JAR; the tooltip has the whole name
const root = rootPackage();
const shown = computed(() => props.rows.slice(0, props.limit));
const hidden = computed(() => props.rows.length - shown.value.length);
</script>

<template>
  <table>
    <colgroup><col /><col v-for="c in columns" :key="c.key" class="markcol" /></colgroup>
    <thead>
      <tr>
        <th>{{ nameLabel }}</th>
        <th v-for="c in columns" :key="c.key" class="mark">{{ c.title }}</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="row in shown" :key="row.name">
        <td class="name mono" :title="row.name">
          <a :href="nameHref(row.name)">{{ split ? row.name.slice(row.name.lastIndexOf('.') + 1) : relativeName(row.name, root) }}</a>
          <span v-if="split" class="muted pkg">{{ relativeName(row.name.slice(0, Math.max(row.name.lastIndexOf('.'), 0)), root) }}</span>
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
  </table>
</template>

<style scoped>
table { border-collapse: collapse; width: 100%; table-layout: fixed; }
.markcol { width: 7.5em; }
th, td { padding: var(--space-1) var(--space-2); text-align: left; border-bottom: 1px solid var(--border); }
th { font-weight: 600; color: var(--text-muted); font-size: var(--fs-1); vertical-align: bottom; }
tfoot td { font-size: var(--fs-1); border-bottom: 0; padding-left: 0; }
tr > :first-child { padding-left: 0; }
tr > :last-child { padding-right: 0; }
.name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pkg { margin-left: var(--space-2); font-size: var(--fs-1); }
.mark { text-align: center; }
.dot { display: inline-block; width: 12px; height: 12px; border-radius: 50%; vertical-align: middle; }
</style>
