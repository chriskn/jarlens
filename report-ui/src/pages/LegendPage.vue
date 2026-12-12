<script setup lang="ts">
import { computed, ref } from 'vue';
import Layout from '../components/Layout.vue';
import { guard, loadFile } from '../data/loader';
import { filterColumns, groupSettings, orderFiles, type LegendFile, type Rule } from '../legendModel';

interface Legend {
  files: LegendFile[];
  thresholds: { metric: string; acceptable: string; severity: string }[];
  rules: Rule[];
}

const loaded = guard(() => ({ legend: loadFile('legend') as unknown as Legend }));
const legend = loaded.value?.legend;

const TABS = ['Thresholds', 'Settings', 'Columns'] as const;
type TabName = (typeof TABS)[number];
// a link such as legend.html#classes opens the columns of that file
const hash = window.location.hash.slice(1);
const files = orderFiles(legend?.files ?? []);
const tab = ref<TabName>(files.some((f) => f.file === hash) ? 'Columns' : 'Thresholds');
const file = ref(files.some((f) => f.file === hash) ? hash : (files[0]?.file ?? ''));
const text = ref('');

const settings = groupSettings(legend?.rules ?? []);
const columns = computed(() => filterColumns(files.find((f) => f.file === file.value)?.columns ?? [], text.value));

const HELP = [
  'The legend is the reference for the other pages. It has three tabs.',
  'Thresholds lists the acceptable range of each metric and the severity of a value outside it. The steps are checked from top to bottom.',
  'Settings lists every other setting of this run, in groups: what is suppressed, which classes are review candidates, the limits of the summary lists and the cycle components. They are the defaults, or those of --thresholds.',
  'Columns lists every column of every table: the name the pages show, the name in the data files, and what it means. The first four files are the tables of the pages, the others are data files. A column header in a table shows the same text as a tooltip.'
];
</script>

<template>
  <Layout page="legend" title="Legend" :error="loaded.error" :help="HELP">
    <template v-if="legend">
      <div class="tabs" role="tablist">
        <button v-for="name in TABS" :key="name" type="button" role="tab" class="tab" :class="{ on: name === tab }" :aria-selected="name === tab" @click="tab = name">
          <span class="name">{{ name }}</span>
        </button>
      </div>

      <table v-if="tab === 'Thresholds'">
        <thead><tr><th>Metric</th><th>Acceptable</th><th>Severity</th></tr></thead>
        <tbody>
          <tr v-for="t in legend.thresholds" :key="t.metric">
            <td>{{ t.metric }}</td><td><code>{{ t.acceptable }}</code></td><td>{{ t.severity }}</td>
          </tr>
        </tbody>
      </table>

      <template v-else-if="tab === 'Settings'">
        <section v-for="g in settings" :key="g.group">
          <h3>{{ g.group }}</h3>
          <table>
            <tbody>
              <tr v-for="item in g.items" :key="item.key"><td><code>{{ item.key }}</code></td><td><code>{{ item.value }}</code></td></tr>
            </tbody>
          </table>
        </section>
      </template>

      <template v-else>
        <div class="files">
          <button v-for="f in files" :key="f.file" type="button" class="type" :class="{ on: f.file === file }" @click="file = f.file">
            {{ f.file }} <span class="count">{{ f.columns.length }}</span>
          </button>
        </div>
        <p><input v-model="text" type="search" placeholder="Filter the columns" aria-label="Filter the columns" /> <span class="muted small">{{ columns.length }} columns</span></p>
        <table>
          <thead><tr><th>Name</th><th>Key</th><th>Meaning</th></tr></thead>
          <tbody>
            <tr v-for="column in columns" :key="column.key"><td>{{ column.label }}</td><td><code>{{ column.key }}</code></td><td>{{ column.description }}</td></tr>
          </tbody>
        </table>
      </template>
    </template>
  </Layout>
</template>

<style scoped>
table { border-collapse: collapse; }
td, th { border: 0; border-bottom: 1px solid var(--border); padding: var(--space-1) var(--space-2); text-align: left; vertical-align: top; }
section + section { margin-top: var(--space-3); }
.files { display: flex; flex-wrap: wrap; gap: var(--space-2); margin-bottom: var(--space-3); }
input[type='search'] { height: 28px; min-width: 260px; padding: 0 var(--space-2); font: inherit; font-size: var(--fs-2); color: var(--text); background: var(--surface); border: 1px solid var(--border-strong); border-radius: var(--radius); }
</style>
