<script setup lang="ts">
// The icons of the report (style guide: Lucide, 16 px, currentColor). One fixed set, bundled into the page, no network.
import {
  ChartScatter,
  ChevronLeft,
  ChevronRight,
  ChevronsLeft,
  ChevronsRight,
  CircleHelp,
  Columns3,
  Download,
  Grid3x3,
  LayoutDashboard,
  Network,
  Maximize2,
  Minimize2,
  PanelLeftClose,
  PanelLeftOpen,
  PanelRightClose,
  PanelRightOpen,
  RotateCcw,
  Scan,
  X
} from 'lucide-vue-next';

const ICONS = {
  columns: Columns3,
  reset: RotateCcw,
  maximize: Maximize2,
  minimize: Minimize2,
  dsm: Grid3x3,
  graph: Network,
  treemap: LayoutDashboard,
  scatter: ChartScatter,
  help: CircleHelp,
  close: X,
  download: Download,
  fit: Scan,
  navClose: PanelLeftClose,
  navOpen: PanelLeftOpen,
  sideClose: PanelRightClose,
  sideOpen: PanelRightOpen,
  first: ChevronsLeft,
  prev: ChevronLeft,
  next: ChevronRight,
  last: ChevronsRight
};

export type IconName = keyof typeof ICONS;

defineProps<{ name: IconName }>();
</script>

<template>
  <component :is="ICONS[name]" class="icon" :size="16" :stroke-width="2" aria-hidden="true" />
</template>
