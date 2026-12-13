<script setup lang="ts">
import { computed, ref } from 'vue';
import Layout from '../components/Layout.vue';
import { guard, loadFile } from '../data/loader';
import { filterColumns, fileLabel, groupSettings, orderFiles, settingValue, type LegendFile, type Rule } from '../legendModel';
import { SORT_HELP, type HelpBlock } from '../help';
import { rule } from '../format';
import { withSeverityNames } from '../levels';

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

const HELP: HelpBlock[] = [
  {
    heading: 'What this page is',
    text: 'The Legend is the reference for the other pages. It has three tabs.'
  },
  {
    heading: 'Thresholds',
    text: 'Thresholds lists the acceptable range of each metric and the severity of a value outside it. The steps are checked from the top down.'
  },
  {
    heading: 'Settings',
    text: 'Settings lists every other setting of this run, in groups: the tangles, what is suppressed, the hotspot rules and lists, and the distributions. They are the defaults or those of the thresholds file.'
  },
  {
    heading: 'Columns',
    text: 'Columns lists every column of every table: its name, its key in the data and what it means. The tables of the pages come first, the other tables follow as data files. A column header in a table shows the same text as a tooltip.'
  }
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
            <td>{{ t.metric }}</td><td><code>{{ rule(t.acceptable) }}</code></td><td>{{ withSeverityNames(rule(t.severity)) }}</td>
          </tr>
        </tbody>
      </table>

      <template v-else-if="tab === 'Settings'">
        <section v-for="g in settings" :key="g.group">
          <h3>{{ g.group }}</h3>
          <table>
            <tbody>
              <tr v-for="item in g.items" :key="item.key"><td><strong>{{ item.title }}</strong><div class="muted small">{{ item.meaning }}</div></td><td><code>{{ settingValue(item.value) }}</code></td><td class="muted small"><code>{{ item.key }}</code></td></tr>
            </tbody>
          </table>
        </section>
      </template>

      <template v-else>
        <div class="files">
          <button v-for="f in files" :key="f.file" type="button" class="type" :class="{ on: f.file === file }" @click="file = f.file">
            {{ fileLabel(f.file) }} <span class="count">{{ f.columns.length }}</span>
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
input[type='search'] { min-width: 260px; }
</style>
