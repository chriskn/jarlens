<script lang="ts">
// A column filter that lists the possible values (AG Grid Community has the set filter in Enterprise only). Any number
// of values can be chosen, and the rows without a value when the column has such rows; nothing chosen is "(all)".
import type { IDoesFilterPassParams, IFilterParams } from 'ag-grid-community';
import { defineComponent, type PropType } from 'vue';
import { fromModel, isActive, NO_CHOICE, passes, toggled, toModel, type Choice } from '../enumFilter';

type EnumFilterParams = IFilterParams & { values: string[]; hasEmpty?: boolean };

export default defineComponent({
  props: { params: { type: Object as PropType<EnumFilterParams>, required: true } },
  data() {
    return { choice: NO_CHOICE as Choice };
  },
  computed: {
    all(): boolean {
      return !isActive(this.choice);
    }
  },
  methods: {
    isFilterActive(): boolean {
      return isActive(this.choice);
    },
    doesFilterPass(pass: IDoesFilterPassParams): boolean {
      return passes(this.choice, this.params.getValue(pass.node));
    },
    getModel() {
      return toModel(this.choice);
    },
    setModel(model: { type?: string; filter?: string; values?: string[]; blank?: boolean } | null) {
      this.choice = fromModel(model);
    },
    change(next: Choice) {
      this.choice = next;
      this.params.filterChangedCallback();
    },
    toggle(value: string) {
      this.change(toggled(this.choice, value));
    },
    toggleBlank() {
      this.change({ ...this.choice, blank: !this.choice.blank });
    }
  }
});
</script>

<template>
  <div class="enum-filter" role="group" aria-label="Values">
    <label class="special" :class="{ chosen: all }">
      <input type="checkbox" :checked="all" @change="change({ values: [], blank: false })" />
      <span>(all)</span>
    </label>
    <label v-if="params.hasEmpty" class="special" :class="{ chosen: choice.blank }">
      <input type="checkbox" :checked="choice.blank" @change="toggleBlank" />
      <span>(no value)</span>
    </label>
    <label v-for="v in params.values" :key="v" :class="{ chosen: choice.values.includes(v) }">
      <input type="checkbox" :checked="choice.values.includes(v)" @change="toggle(v)" />
      <span>{{ v }}</span>
    </label>
  </div>
</template>

<style>
/* not scoped: AG Grid renders the filter itself, without the scope attribute of this component */
.enum-filter { box-sizing: border-box; width: 100%; min-width: 220px; max-height: 280px; overflow-y: auto; padding: var(--space-1) 0; }
.enum-filter label { display: flex; align-items: center; gap: var(--space-2); width: 100%; box-sizing: border-box; padding: var(--space-1) var(--space-3); cursor: pointer; white-space: nowrap; }
.enum-filter label:hover { background: var(--ag-hover); }
.enum-filter label.chosen { background: var(--accent-bg); }
.enum-filter label.special { color: var(--text-muted); font-style: italic; }
.enum-filter input { margin: 0; }
</style>
