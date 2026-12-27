<script setup lang="ts">
// Parts of a whole as one bar. The list under it names every part with its number, so no value hides in a tooltip.
import { computed } from 'vue';
import { count, percent } from '../format';

const props = defineProps<{ parts: { label: string; value: number; colour: string }[]; label: string }>();
const total = computed(() => props.parts.reduce((s, p) => s + p.value, 0) || 1);
</script>

<template>
  <div>
    <div class="bar" role="img" :aria-label="label">
      <span v-for="p in parts.filter((q) => q.value > 0)" :key="p.label" :style="{ flexGrow: p.value, background: `var(${p.colour})` }" :title="`${p.label}: ${count(p.value)} (${percent((100 * p.value) / total)})`" />
    </div>
    <ul>
      <li v-for="p in parts" :key="p.label"><i :style="{ background: `var(${p.colour})` }" />{{ p.label }} <b>{{ percent((100 * p.value) / total) }}</b> <span class="muted">({{ count(p.value) }})</span></li>
    </ul>
  </div>
</template>

<style scoped>
.bar { display: flex; gap: 2px; height: 20px; }
.bar span { flex: 0 0 2px; border-radius: 2px; }
ul { list-style: none; display: flex; flex-wrap: wrap; gap: var(--space-1) var(--space-4); margin: var(--space-2) 0 0; padding: 0; }
i { display: inline-block; width: 12px; height: 12px; border-radius: 2px; margin-right: 6px; vertical-align: -1px; }
</style>
