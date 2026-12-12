<script lang="ts">
// A column filter that lists the possible values (AG Grid Community has the set filter in Enterprise only).
import type { IDoesFilterPassParams, IFilterParams } from 'ag-grid-community';
import { defineComponent, type PropType } from 'vue';

type EnumFilterParams = IFilterParams & { values: string[] };

export default defineComponent({
  props: { params: { type: Object as PropType<EnumFilterParams>, required: true } },
  data() {
    return { value: '' };
  },
  methods: {
    isFilterActive(): boolean {
      return this.value !== '';
    },
    doesFilterPass(pass: IDoesFilterPassParams): boolean {
      const cell = this.params.getValue(pass.node);
      const text = Array.isArray(cell) ? cell.join('; ') : String(cell ?? '');
      return this.value === '' || text === this.value;
    },
    // The model is the one of the text filter ("equals"), so a link from another page can set it the same way.
    getModel() {
      return this.value === '' ? null : { filterType: 'text', type: 'equals', filter: this.value };
    },
    setModel(model: { filter?: string } | null) {
      this.value = model?.filter ?? '';
    },
    changed() {
      this.params.filterChangedCallback();
    }
  }
});
</script>

<template>
  <div class="enum">
    <select v-model="value" aria-label="Value" @change="changed">
      <option value="">(all)</option>
      <option v-for="v in params.values" :key="v" :value="v">{{ v }}</option>
    </select>
  </div>
</template>

<style scoped>
.enum { padding: var(--space-2); }
select { width: 100%; min-width: 160px; }
</style>
