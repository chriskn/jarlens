<script setup lang="ts">
import { link, type LinkParams, type Page } from '../links';
import { relativeName, rootPackage } from '../cells';

export interface RankedColumn {
  key: string;
  label: string;
  /** Makes the value a link to a page, with the value as the parameter. */
  link?: { page: Page; param: keyof LinkParams };
  numeric?: boolean;
}

defineProps<{
  title: string; columns: RankedColumn[]; rows: Record<string, unknown>[]; definition?: { order: string; filter: string };
  /** The question the list answers. */
  question?: string;
  note?: string;
  /** The anchor of the section, so that a link can point at the list. */
  id?: string;
  /** A link to the whole list, shown under the rows. */
  more?: { href: string; label: string };
}>();

// names show relative to the root package of the JAR; the tooltip has the whole name
const root = rootPackage();
const show = (value: unknown) => (typeof value === 'string' ? relativeName(value, root) : value);
const href = (column: RankedColumn, row: Record<string, unknown>) =>
  column.link ? link(column.link.page, { [column.link.param]: String(row[column.key]) }) : undefined;
</script>

<template>
  <section :id="id" class="panel ranked">
    <h3>{{ title }}</h3>
    <p v-if="question" class="question">{{ question }}</p>
    <p v-if="note" class="muted note">{{ note }}</p>
    <div class="scroll">
      <table>
        <thead>
          <tr><th class="rank">#</th><th v-for="c in columns" :key="c.key" :class="{ num: c.numeric }">{{ c.label }}</th></tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="String(row.rank)">
            <td class="rank muted">{{ row.rank }}</td>
            <td v-for="c in columns" :key="c.key" :class="{ num: c.numeric }" :title="String(row[c.key])">
              <a v-if="c.link" :href="href(c, row)">{{ show(row[c.key]) }}</a>
              <template v-else>{{ show(row[c.key]) }}</template>
            </td>
          </tr>
          <tr v-if="rows.length === 0"><td :colspan="columns.length + 1" class="muted">Nothing in this list.</td></tr>
        </tbody>
      </table>
    </div>
    <p v-if="more" class="more"><a :href="more.href">{{ more.label }}</a></p>
    <details v-if="definition">
      <summary class="muted">How this list is made</summary>
      <p class="muted"><strong>Order:</strong> {{ definition.order }}<br /><strong>Filter:</strong> {{ definition.filter }}</p>
    </details>
  </section>
</template>

<style scoped>
.ranked { min-width: 0; }
.question { margin: 0 0 var(--space-1); font-weight: 600; }
.note { margin: 0 0 var(--space-2); font-size: var(--fs-1); }
.more { margin: var(--space-2) 0 0; font-size: var(--fs-1); }
.scroll { overflow-x: auto; }
table { border-collapse: collapse; width: 100%; }
th, td { padding: var(--space-1) var(--space-2); text-align: left; border-bottom: 1px solid var(--border); white-space: nowrap; }
th { font-weight: 600; color: var(--text-muted); font-size: var(--fs-1); }
tr > :first-child { padding-left: 0; }
tr > :last-child { padding-right: 0; }
.num { text-align: right; font-variant-numeric: tabular-nums; }
.rank { width: 2ch; }
details { margin-top: var(--space-2); font-size: var(--fs-1); }
summary { cursor: pointer; }
</style>
