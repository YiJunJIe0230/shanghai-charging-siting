<template>
  <div class="kpi" :style="{ '--accent': accent }">
    <div class="kpi-label">{{ label }}</div>
    <div class="kpi-value">{{ display }}<small v-if="unit">{{ unit }}</small></div>
    <div class="kpi-foot" v-if="foot">{{ foot }}</div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { fmt } from '../utils/theme'

const props = defineProps({
  label: { type: String, default: '' },
  value: { type: [Number, String], default: 0 },
  digits: { type: Number, default: 0 },
  unit: { type: String, default: '' },
  foot: { type: String, default: '' },
  accent: { type: String, default: '#2457d6' }
})

const display = computed(() => {
  if (typeof props.value === 'number') return fmt(props.value, props.digits)
  return props.value
})
</script>
