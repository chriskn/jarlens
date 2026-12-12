<script setup lang="ts">
import * as echarts from 'echarts/core';
import { HeatmapChart, PieChart, ScatterChart, TreemapChart } from 'echarts/charts';
import { GridComponent, LegendComponent, MarkAreaComponent, MarkLineComponent, TooltipComponent, VisualMapComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import { onBeforeUnmount, onMounted, ref, watch } from 'vue';

echarts.use([HeatmapChart, PieChart, ScatterChart, TreemapChart, GridComponent, LegendComponent, MarkAreaComponent, MarkLineComponent, TooltipComponent, VisualMapComponent, CanvasRenderer]);

const props = defineProps<{ option: echarts.EChartsCoreOption; height?: string }>();
const emit = defineEmits<{ pick: [name: string]; point: [data: unknown] }>();
const el = ref<HTMLElement>();
let chart: echarts.ECharts | undefined;
let observer: ResizeObserver | undefined;

onMounted(() => {
  chart = echarts.init(el.value!);
  chart.setOption(props.option);
  chart.on('click', (event) => emit('point', event.data));
  chart.on('click', (event) => emit('pick', String((event.data as { name?: string } | undefined)?.name ?? event.name)));
  observer = new ResizeObserver(() => chart?.resize());
  observer.observe(el.value!);
});
watch(() => props.option, (option) => chart?.setOption(option, true));
onBeforeUnmount(() => {
  observer?.disconnect();
  chart?.dispose();
});
</script>

<template>
  <div ref="el" class="chart" :style="{ height: height ?? '360px' }" />
</template>

<style scoped>
.chart { width: 100%; }
</style>
