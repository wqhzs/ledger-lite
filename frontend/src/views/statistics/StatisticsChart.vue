<script setup lang="ts">
import { use, init } from 'echarts/core'
import type { EChartsType } from 'echarts/core'
import { LineChart, PieChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { SVGRenderer } from 'echarts/renderers'
import type { EChartsOption } from 'echarts'
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'

use([LineChart, PieChart, GridComponent, TooltipComponent, SVGRenderer])

const props = defineProps<{
  label: string
  options: (width: number) => EChartsOption
}>()
const element = ref<HTMLDivElement>()
let chart: EChartsType | undefined
let observer: ResizeObserver | undefined

function update() {
  if (!element.value?.clientWidth || !chart) return
  chart.resize()
  chart.setOption(props.options(element.value.clientWidth), { notMerge: true })
}

onMounted(() => {
  if (!element.value) return
  chart = init(element.value, undefined, { renderer: 'svg' })
  observer = new ResizeObserver(update)
  observer.observe(element.value)
  update()
})

watch(() => props.options, update, { flush: 'post' })
onBeforeUnmount(() => {
  observer?.disconnect()
  chart?.dispose()
})
</script>

<template>
  <div ref="element" class="chart" role="img" :aria-label="label"></div>
</template>

<style scoped>
.chart { width: 100%; min-width: 0; }
</style>
