<script setup lang="ts">
// Says which insights a page or a part of it needs and this run left out. Without it an empty table reads like a result.
import EmptyState from './EmptyState.vue';

defineProps<{ title: string; names: string[] }>();
</script>

<template>
  <EmptyState :title="title">
    <p>This run left out {{ names.length === 1 ? 'the insight' : 'the insights' }} <template v-for="(name, i) in names" :key="name">{{ i > 0 ? ' and ' : '' }}<span class="mono">{{ name }}</span></template>. Add {{ names.length === 1 ? 'it' : 'them' }} to the insights of the run to see this part.</p>
  </EmptyState>
</template>
