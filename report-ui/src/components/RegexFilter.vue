<script lang="ts">
// AG Grid Community has no regex filter; this is the own one (Options API, as the grid calls refresh).
// This is the panel only, the rows are tested in filters.ts.
import type { FilterDisplayParams } from 'ag-grid-community';
import { defineComponent, type PropType } from 'vue';
import { compileRegex } from '../regex';

export default defineComponent({
  props: { params: { type: Object as PropType<FilterDisplayParams>, required: true } },
  data() {
    return { text: (this.params.model?.text ?? '') as string };
  },
  computed: {
    compiled() {
      return compileRegex(this.text);
    }
  },
  methods: {
    refresh(next: FilterDisplayParams): boolean {
      // the own input comes back as null while the text is no regex yet: the text stays, so it can be finished
      if (next.source !== 'ui') {
        this.text = next.model?.text ?? '';
      }
      return true;
    },
    changed() {
      this.params.onModelChange(this.compiled.regex === null ? null : { text: this.text });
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
input { width: 100%; font-family: var(--mono); }
.bad { color: var(--level-critical); font-size: 0.85em; margin-top: var(--space-1); }
</style>
