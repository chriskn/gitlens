<script setup lang="ts">
export interface Kpi { label: string; value: string; note?: string; href?: string }
defineProps<{ items: Kpi[] }>();
</script>

<template>
  <div class="kpis">
    <component :is="k.href ? 'a' : 'div'" v-for="k in items" :key="k.label" :href="k.href" class="card tile">
      <div class="kpi-label">{{ k.label }}</div>
      <div class="kpi">{{ k.value }}</div>
      <div v-if="k.note" class="kpi-label">{{ k.note }}</div>
    </component>
  </div>
</template>

<style scoped>
.kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(176px, 1fr)); gap: var(--space-3); margin-bottom: var(--space-3); }
.tile { color: inherit; text-decoration: none; }
a.tile:hover { border-color: var(--accent); background: var(--accent-bg); }
.kpi { font-variant-numeric: normal; margin: 2px 0; }
</style>
