<script setup lang="ts">
import Layout from '../components/Layout.vue';
import { guard, loadFile } from '../data/loader';

interface Legend {
  files: { file: string; columns: { key: string; label?: string; description: string }[] }[];
  thresholds: { metric: string; acceptable: string; severity: string }[];
  rules: { id: string; text: string }[];
}

const loaded = guard(() => loadFile('legend') as unknown as Legend);
const legend = loaded.value;

const HELP = [
  'The legend is the reference for the other pages. Thresholds lists the acceptable range of each metric and the severity of a value outside it; the steps are checked from top to bottom. Rules lists the other settings of this run, such as what is suppressed or which classes are review candidates.',
  'Columns lists every column of every table: the name the pages show, the name in the data files, and what it means. A column header in a table shows the same text as a tooltip.'
];
</script>

<template>
  <Layout page="legend" title="Legend" :error="loaded.error" :help="HELP">
    <template v-if="legend">
      <h2>Thresholds</h2>
      <table>
        <thead><tr><th>Metric</th><th>Acceptable</th><th>Severity</th></tr></thead>
        <tbody>
          <tr v-for="t in legend.thresholds" :key="t.metric">
            <td>{{ t.metric }}</td><td><code>{{ t.acceptable }}</code></td><td>{{ t.severity }}</td>
          </tr>
        </tbody>
      </table>

      <h2>Rules</h2>
      <dl>
        <template v-for="rule in legend.rules" :key="rule.id"><dt><code>{{ rule.id }}</code></dt><dd>{{ rule.text }}</dd></template>
      </dl>

      <h2>Columns</h2>
      <section v-for="file in legend.files" :id="file.file" :key="file.file">
        <h3><code>{{ file.file }}</code></h3>
        <table>
          <tbody>
            <tr v-for="column in file.columns" :key="column.key"><td>{{ column.label }}</td><td><code>{{ column.key }}</code></td><td>{{ column.description }}</td></tr>
          </tbody>
        </table>
      </section>
    </template>
  </Layout>
</template>

<style scoped>
table { border-collapse: collapse; }
td, th { border: 0; border-bottom: 1px solid var(--border); padding: var(--space-1) var(--space-2); text-align: left; vertical-align: top; }
dt { margin-top: var(--space-2); }
dd { margin-left: var(--space-3); }
</style>
