<script setup lang="ts">
import { count } from '../format';
export interface Tab { id: string; label: string; count?: number }
defineProps<{ tabs: Tab[]; modelValue: string }>();
const emit = defineEmits<{ 'update:modelValue': [id: string] }>();
</script>

<template>
  <div class="tabs" role="tablist">
    <button v-for="t in tabs" :key="t.id" type="button" role="tab" :class="['tab', { on: t.id === modelValue }]" :aria-selected="t.id === modelValue" @click="emit('update:modelValue', t.id)">
      <span><span class="name">{{ t.label }}</span><span v-if="t.count !== undefined" class="count">{{ count(t.count) }}</span></span>
    </button>
  </div>
</template>
