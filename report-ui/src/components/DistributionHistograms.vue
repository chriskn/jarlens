<script setup lang="ts">
// One histogram per metric: how many entities lie in each fixed bin, and where the limit is. The bins are the same for
// every JAR (0, 1, 2, 3-4, 5-9, ...), so two reports can be put side by side.
import type { Bin, Percentile } from '../summary';
import { binLabel, binRange, limitPosition, withCounts } from '../summary';
import { count, percent } from '../format';

interface Item {
  name: string;
  noun: string;
  d: { n: number; lowN: boolean; p50?: Percentile | null; p75?: Percentile | null; p90?: Percentile | null; max: number | null; limit: number | null; shareAbove: number | null; histogram?: number[] };
}

defineProps<{ items: Item[]; bins: { from: number; to: number | null }[] }>();
const text = (value: number | null | undefined) => (value === null || value === undefined ? '–' : String(value));
const top = (counted: Bin[]) => Math.max(...counted.map((b) => b.count), 1);
const above = (bin: Bin, limit: number | null) => limit !== null && bin.from > limit;
</script>

<template>
  <div class="histograms">
    <div class="key muted small">
      <span><i class="swatch" />Classes or methods per range</span><span><i class="swatch over" />Ranges above the limit</span><span><i class="limit" />limit</span>
    </div>
    <div class="grid">
      <section v-for="item in items" :key="item.name" class="panel">
        <h3>{{ item.name }} <span v-if="item.d.lowN" class="chip lv-low" title="Too few entries for a reliable percentile">low n</span></h3>
        <p class="numbers small">
          <b>{{ count(item.d.n) }}</b> {{ item.noun }} ·
          <template v-if="item.d.p50">median <b>{{ item.d.p50.value }}</b> · </template>75th percentile <b>{{ text(item.d.p75?.value) }}</b> · 90th <b>{{ text(item.d.p90?.value) }}</b> · max <b>{{ text(item.d.max) }}</b>
          <template v-if="item.d.limit !== null"> · limit <b>{{ item.d.limit }}</b>, <b>{{ item.d.shareAbove === null ? '–' : percent(item.d.shareAbove) }}</b> above</template>
        </p>
        <div v-if="item.d.histogram?.length" class="plot" role="img" :aria-label="`${item.name}: ${withCounts(bins, item.d.histogram).map((b) => binRange(b) + ' ' + b.count).join(', ')}`">
          <div class="bins">
            <div v-for="bin in withCounts(bins, item.d.histogram)" :key="bin.from" class="bin" :title="`${binRange(bin)}: ${bin.count}`">
              <span class="bar">
                <span class="count">{{ bin.count || '' }}</span>
                <span :class="['fill', { over: above(bin, item.d.limit) }]" :style="{ '--share': bin.count / top(withCounts(bins, item.d.histogram)), minHeight: bin.count ? '2px' : '0' }" />
              </span>
              <span class="axis">{{ binLabel(bin) }}</span>
            </div>
            <span v-if="item.d.limit !== null && limitPosition(withCounts(bins, item.d.histogram), item.d.limit) !== undefined" class="limit" :style="{ left: limitPosition(withCounts(bins, item.d.histogram), item.d.limit) + '%' }" :title="`limit ${item.d.limit}`" />
          </div>
        </div>
        <p v-else class="muted small">No classes or methods.</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.histograms { display: grid; gap: var(--space-3); }
.key { display: flex; flex-wrap: wrap; gap: var(--space-3); align-items: center; }
.key span { display: inline-flex; align-items: center; gap: var(--space-1); }
.grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-3); }
@media (max-width: 800px) { .grid { grid-template-columns: minmax(0, 1fr); } }
.numbers { margin: 0 0 var(--space-2); white-space: nowrap; font-variant-numeric: tabular-nums; }
.plot { padding-top: var(--space-1); }
.bins { position: relative; display: flex; gap: 2px; }
.bin { flex: 1 1 0; min-width: 0; display: flex; flex-direction: column; align-items: stretch; text-align: center; }
.count { display: block; height: 18px; line-height: 18px; margin-bottom: 2px; font-size: var(--fs-1); color: var(--text-muted); font-variant-numeric: tabular-nums; }
.bar { display: flex; flex-direction: column; justify-content: flex-end; height: 140px; border-bottom: 1px solid var(--border-strong); }
.fill { display: block; flex: none; width: 100%; height: calc(var(--share) * 120px); background: var(--data); border-radius: 2px 2px 0 0; }
.fill.over { background: var(--level-high); }
.axis { font-size: var(--fs-1); color: var(--text-muted); padding-top: 2px; }
.limit { position: absolute; top: 0; bottom: 1.4em; width: 0; border-left: 2px dashed var(--level-critical); pointer-events: none; }
.key .limit { position: static; display: inline-block; height: 12px; }
.key .swatch { display: inline-block; width: 12px; height: 12px; background: var(--data); border-radius: 2px; }
.key .swatch.over { background: var(--level-high); }
</style>
