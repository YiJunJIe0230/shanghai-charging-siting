<template>
  <div ref="el" :style="{ height: height + 'px', width: '100%' }"></div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import * as echarts from 'echarts'

const emit = defineEmits(['chartClick'])

const props = defineProps({
  option: { type: Object, required: true },
  height: { type: Number, default: 320 }
})

const el = ref(null)
let chart = null
let ro = null

function render() {
  if (!chart || !props.option) return
  chart.setOption(props.option, true)
}

onMounted(() => {
  chart = echarts.init(el.value)
  chart.on('click', (params) => emit('chartClick', params))
  render()
  ro = new ResizeObserver(() => {
    if (chart) chart.resize()
  })
  ro.observe(el.value)
})

watch(
  () => props.option,
  () => nextTick(render),
  { deep: true }
)

onBeforeUnmount(() => {
  if (ro) ro.disconnect()
  if (chart) chart.dispose()
  chart = null
})
</script>
