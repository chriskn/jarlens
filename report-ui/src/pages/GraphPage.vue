<script setup lang="ts">
import { ref } from 'vue';
import GraphView from '../components/GraphView.vue';
import Layout from '../components/Layout.vue';
import { guard, loadRows } from '../data/loader';
import { buildElements } from '../graph';
import { link, parseParams } from '../links';

const loaded = guard(() => {
  const members = loadRows('cycle-members', 'members');
  const params = parseParams(window.location.search);
  // ?cycle= focuses the members of a tangle, ?class= and ?pkg= and ?focus= one node
  const focusIds = params.cycle
    ? members.filter((m) => m.component === params.cycle).map((m) => String(m.member))
    : [params.focus ?? params.class ?? params.pkg].filter((id): id is string => Boolean(id));
  return {
    elements: buildElements({
      nodes: loadRows('nodes', 'nodes'),
      packages: loadRows('packages', 'packages'),
      classes: loadRows('classes', 'classes'),
      packageDependencies: loadRows('package-dependencies', 'dependencies'),
      classDependencies: loadRows('class-dependencies', 'dependencies')
    }),
    focusIds
  };
});
const data = loaded.value;
const picked = ref<{ id: string; isPackage: boolean } | undefined>();
</script>

<template>
  <Layout page="graph" wide title="Graph" :error="loaded.error">
    <template v-if="data">
      <p class="muted">
        Packages hold their classes; a double click opens or closes one. Red edges are part of a tangle. Package edges show the number of class dependencies.
        The graph keeps the most coupled classes of each package.
      </p>
      <GraphView :elements="data.elements" :focus-ids="data.focusIds" @pick="(id, isPackage) => (picked = { id, isPackage })" />
      <p v-if="picked" class="picked">
        <code>{{ picked.id }}</code> —
        <a :href="link('metrics', picked.isPackage ? { pkg: picked.id } : { class: picked.id })">metrics</a>,
        <a :href="link('violations', picked.isPackage ? { pkg: picked.id } : { class: picked.id })">violations</a>
      </p>
    </template>
  </Layout>
</template>

<style scoped>
.picked { margin-top: var(--space-2); }
</style>
