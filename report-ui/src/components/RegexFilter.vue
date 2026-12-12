<script lang="ts">
// AG Grid Community has no regex filter; this is the own one (Options API, as the grid reads the methods).
import type { IDoesFilterPassParams, IFilterParams } from 'ag-grid-community';
import { defineComponent, type PropType } from 'vue';
import { compileRegex, matches } from '../regex';

export default defineComponent({
  props: { params: { type: Object as PropType<IFilterParams>, required: true } },
  data() {
    return { text: '' };
  },
  computed: {
    compiled() {
      return compileRegex(this.text);
    }
  },
  methods: {
    isFilterActive(): boolean {
      return this.compiled.regex !== null;
    },
    doesFilterPass(pass: IDoesFilterPassParams): boolean {
      return matches(this.compiled.regex, this.params.getValue(pass.node));
    },
    getModel() {
      return this.compiled.regex === null ? null : { text: this.text };
    },
    setModel(model: { text: string } | null) {
      this.text = model?.text ?? '';
    },
    changed() {
      this.params.filterChangedCallback();
    }
  }
});
</script>

<template>
  <div class="regex">
    <input v-model="text" type="text" placeholder="regex, e.g. ^com\.acme" aria-label="Regular expression" @input="changed" />
    <div v-if="compiled.error" class="bad">Not a valid regular expression</div>
  </div>
</template>

<style scoped>
.regex { padding: var(--space-2); }
input { width: 100%; font-family: var(--mono); background: var(--surface); color: var(--text); border: 1px solid var(--border); border-radius: var(--radius); padding: var(--space-1) var(--space-2); }
.bad { color: var(--level-critical); font-size: 0.85em; margin-top: var(--space-1); }
</style>
