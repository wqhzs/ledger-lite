<script setup lang="ts">
import { ElButton, ElConfigProvider, ElDatePicker, ElPopover } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/es/components/date-picker/style/css'
import 'element-plus/es/components/popover/style/css'
import type { EChartsOption } from 'echarts'
import { computed, defineAsyncComponent, ref, shallowRef, watch } from 'vue'
import { getApiError } from '../../api/client'
import type { EntryType } from '../../api/entries'
import { getCategoryBreakdown, getLifetimeSummary, getMonthlySummary, getMonthlyTrend } from '../../api/statistics'
import StatisticsSummary from './StatisticsSummary.vue'
import { currentBeijingMonth, formatMoney, yearText } from './statisticsFormat'

const StatisticsChart = defineAsyncComponent(() => import('./StatisticsChart.vue'))
const props = defineProps<{ ledgerId: string }>()
const currentMonth = currentBeijingMonth()
const currentYear = Number(currentMonth.slice(0, 4))
const month = ref(currentMonth)
const year = ref(currentYear)
const entryType = ref<EntryType>(0)
const yearPickerOpen = ref(false)
const decade = ref(Math.floor(currentYear / 10) * 10)
const years = computed(() => Array.from({ length: 10 }, (_, index) => decade.value + index).filter((value) => value > 0))
watch(yearPickerOpen, (visible) => {
  if (visible) decade.value = Math.floor(year.value / 10) * 10
})
const palette = ['#508484', '#8ab09a', '#dca871', '#6f8cc0', '#bc7982', '#a190bb', '#7fa7bd', '#bfac6f']
const incomeColor = '#07966f'
const expenseColor = '#df5468'

function useStatistics<T>(query: () => (signal: AbortSignal) => Promise<T>) {
  const data = shallowRef<T>()
  const loading = ref(true)
  const error = ref('')
  const revision = ref(0)
  watch([query, revision], async ([load], _, onCleanup) => {
    const controller = new AbortController()
    onCleanup(() => controller.abort())
    data.value = undefined
    loading.value = true
    error.value = ''
    try {
      const result = await load(controller.signal)
      if (!controller.signal.aborted) data.value = result
    } catch (cause) {
      if (!controller.signal.aborted) error.value = getApiError(cause)?.data.message || '统计加载失败，请重试。'
    } finally {
      if (!controller.signal.aborted) loading.value = false
    }
  }, { immediate: true })
  return { data, loading, error, reload: () => { revision.value++ } }
}

const monthly = useStatistics(() => {
  const selected = month.value
  return (signal) => getMonthlySummary(props.ledgerId, selected, signal)
})
const lifetime = useStatistics(() => (signal) => getLifetimeSummary(props.ledgerId, signal))
const breakdown = useStatistics(() => {
  const selected = month.value
  const type = entryType.value
  return (signal) => getCategoryBreakdown(props.ledgerId, selected, type, signal)
})
const trend = useStatistics(() => {
  const selected = yearText(year.value)
  return (signal) => getMonthlyTrend(props.ledgerId, selected, signal)
})

const slices = computed(() => (breakdown.data.value?.items ?? []).map((item, index) => ({
  ...item, color: palette[index % palette.length]!, percent: `${(Number(item.ratio) * 100).toFixed(1)}%`,
})))
const pieOptions = computed(() => {
  const items = slices.value
  return (width: number): EChartsOption => ({
    animation: false,
    series: [{
      type: 'pie',
      radius: Math.min(76, Math.floor(width * (width < 360 ? 0.15 : 0.17))),
      avoidLabelOverlap: true,
      label: {
        show: true, position: 'outside', color: '#676b70', fontSize: 13,
        overflow: 'truncate', formatter: ({ dataIndex }) => {
          const item = items[dataIndex]
          return item ? `${item.categoryName} ${item.percent}` : ''
        },
      },
      labelLine: { length: 12, length2: 9 },
      emphasis: { scale: false },
      data: items.map((item) => ({
        name: item.categoryName, value: Number(item.amount),
        itemStyle: { color: item.color }, labelLine: { lineStyle: { color: item.color } },
      })),
    }],
  })
})

const trendOptions = computed(() => {
  const items = trend.data.value?.items ?? []
  return (width: number): EChartsOption => ({
    animation: false,
    grid: { left: 12, right: 12, top: 14, bottom: 25 },
    xAxis: {
      type: 'category', boundaryGap: true,
      data: items.map((_, index) => `${index + 1}月`),
      axisLabel: { interval: 0, color: '#676b70', fontSize: width < 360 ? 10 : 12 },
      axisTick: { show: false }, axisLine: { show: false },
    },
    yAxis: {
      min: 0, max: ({ max }) => max > 0 ? undefined : 1, splitNumber: 3,
      axisLabel: { show: true}, splitLine: { lineStyle: { color: '#dce5ef' } },
    },
    tooltip: {
      trigger: 'item', confine: true,
      formatter: (params) => {
        const item = items[Array.isArray(params) ? params[0]?.dataIndex ?? -1 : params.dataIndex]
        return item ? `${item.month}<br>收入 ${formatMoney(item.income)}<br>支出 ${formatMoney(item.expense)}` : ''
      },
    },
    series: (['income', 'expense'] as const).map((key) => ({
      type: 'line', data: items.map((item) => Number(item[key])),
      symbol: 'circle', symbolSize: 7, showSymbol: true,
      itemStyle: { color: key === 'income' ? incomeColor : expenseColor },
      lineStyle: { width: 3 },
    })),
  })
})

function selectMonth(value: unknown) {
  if (typeof value === 'string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(value)
    && value >= '0001-01' && value <= currentMonth) month.value = value
}

function shiftMonth(offset: number) {
  const [selectedYear, selectedMonth] = month.value.split('-').map(Number) as [number, number]
  const index = selectedYear * 12 + selectedMonth - 1 + offset
  selectMonth(`${yearText(Math.floor(index / 12))}-${String(index % 12 + 1).padStart(2, '0')}`)
}

function disabledMonth(date: Date) {
  const value = `${yearText(date.getFullYear())}-${String(date.getMonth() + 1).padStart(2, '0')}`
  return date.getFullYear() < 1 || value > currentMonth
}

function selectYear(value: number) {
  if (value < 1 || value > currentYear) return
  year.value = value
  yearPickerOpen.value = false
}
</script>

<template>
  <div class="statistics">
    <section class="panel overview monthly">
      <div class="heading">
        <h2>月度收支概览</h2>
        <div class="period-control">
          <button type="button" aria-label="上个月" :disabled="month === '0001-01'" @click="shiftMonth(-1)">‹</button>
          <ElConfigProvider :locale="zhCn">
            <ElDatePicker class="month-picker" type="month" :model-value="month" format="YYYY年M月" value-format="YYYY-MM"
              :clearable="false" :editable="false" :disabled-date="disabledMonth" v-bind="{ 'aria-label': '选择月份' }"
              @update:model-value="selectMonth" />
          </ElConfigProvider>
          <button type="button" aria-label="下个月" :disabled="month >= currentMonth" @click="shiftMonth(1)">›</button>
        </div>
      </div>
      <p v-if="monthly.loading.value" class="status" role="status">正在加载…</p>
      <p v-else-if="monthly.error.value" class="status" role="alert">{{ monthly.error.value }} <ElButton link @click="monthly.reload">重试</ElButton></p>
      <StatisticsSummary v-else-if="monthly.data.value" :summary="monthly.data.value.summary" />
    </section>

    <section class="panel breakdown">
      <div class="heading"><h2>分类占比</h2></div>
      <div class="category-tabs" role="group" aria-label="分类占比收支类型">
        <ElButton :plain="entryType !== 0" :type="entryType === 0 ? 'primary' : 'default'"
          v-bind="{ 'aria-pressed': entryType === 0 }" @click="entryType = 0">支出</ElButton>
        <ElButton :plain="entryType !== 1" :type="entryType === 1 ? 'primary' : 'default'"
          v-bind="{ 'aria-pressed': entryType === 1 }" @click="entryType = 1">收入</ElButton>
      </div>
      <p v-if="breakdown.loading.value" class="status" role="status">正在加载…</p>
      <p v-else-if="breakdown.error.value" class="status" role="alert">{{ breakdown.error.value }} <ElButton link @click="breakdown.reload">重试</ElButton></p>
      <template v-else-if="slices.length">
        <StatisticsChart label="分类占比饼图" :options="pieOptions" :style="{ height: `${Math.max(230, slices.length * 20 + 70)}px` }" />
        <ol class="ranking" aria-label="分类占比排名">
          <li v-for="item in slices" :key="item.categoryId">
            <div>
              <span><span :style="{ color: item.color }" aria-hidden="true">●</span> {{ item.categoryName }}</span>
              <span>{{ formatMoney(item.amount) }} · {{ item.percent }}</span>
            </div>
          </li>
        </ol>
      </template>
      <p v-else class="status">本月暂无此类型的流水</p>
    </section>

    <section class="panel overview lifetime">
      <div class="heading"><h2>账本累计概览</h2></div>
      <p v-if="lifetime.loading.value" class="status" role="status">正在加载…</p>
      <p v-else-if="lifetime.error.value" class="status" role="alert">{{ lifetime.error.value }} <ElButton link @click="lifetime.reload">重试</ElButton></p>
      <StatisticsSummary v-else-if="lifetime.data.value" :summary="lifetime.data.value.summary" />
    </section>

    <section class="panel trend">
      <div class="heading">
        <h2>年度收支趋势</h2>
        <div class="period-control">
          <button type="button" aria-label="上一年" :disabled="year <= 1" @click="selectYear(year - 1)">‹</button>
          <ElPopover v-model:visible="yearPickerOpen" trigger="click" placement="bottom" :width="230">
            <template #reference>
              <button type="button" class="year-button" :aria-label="`选择年份，当前 ${year} 年`"
                :aria-expanded="yearPickerOpen">{{ year }}年</button>
            </template>
            <div class="decade-heading">
              <button type="button" aria-label="前十年" :disabled="decade === 0" @click="decade -= 10">‹</button>
              <span aria-live="polite">{{ Math.max(1, decade) }}–{{ decade + 9 }}年</span>
              <button type="button" aria-label="后十年" :disabled="decade + 10 > currentYear" @click="decade += 10">›</button>
            </div>
            <div class="year-grid">
              <button v-for="value in years" :key="value" type="button" :disabled="value > currentYear"
                :aria-current="value === year ? 'true' : undefined" :aria-label="`${value}年`" @click="selectYear(value)">
                {{ value === currentYear ? '本年' : value }}
              </button>
            </div>
          </ElPopover>
          <button type="button" aria-label="下一年" :disabled="year >= currentYear" @click="selectYear(year + 1)">›</button>
        </div>
      </div>
      <p v-if="trend.loading.value" class="status" role="status">正在加载…</p>
      <p v-else-if="trend.error.value" class="status" role="alert">{{ trend.error.value }} <ElButton link @click="trend.reload">重试</ElButton></p>
      <template v-else-if="trend.data.value">
        <div class="legend">
          <span :style="{ color: incomeColor }">● 收入</span>
          <span :style="{ color: expenseColor }">● 支出</span>
        </div>
        <StatisticsChart class="trend-chart" label="年度收入和支出折线图" :options="trendOptions" />
      </template>
    </section>
  </div>
</template>

<style scoped>
.statistics {
  display: grid;
  gap: 16px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  grid-template-areas: "monthly lifetime" "breakdown trend";
  align-items: start;
}
.monthly { grid-area: monthly; }
.lifetime { grid-area: lifetime; }
.breakdown { grid-area: breakdown; }
.trend { grid-area: trend; }
.panel { min-width: 0; padding: 20px; background: #fff; border: 1px solid #dce5ef; border-radius: 14px; }
.overview { align-self: stretch; }
.heading { display: flex; justify-content: space-between; align-items: center; gap: 8px 12px; flex-wrap: wrap; margin-bottom: 12px; }
.overview .heading { min-height: 34px; }
h2 { font-size: 1.25rem; margin: 0; }
.period-control { display: inline-flex; align-items: stretch; border: 1px solid #bacada; border-radius: 8px; }
.period-control button, .decade-heading button, .year-grid button {
  border: 0; border-radius: 6px; background: transparent; color: #12283e; font: inherit; cursor: pointer;
}
.period-control button { min-width: 30px; padding: 0 6px; font-size: 1.3rem; }
.period-control .year-button { padding: 4px 8px; font-size: 0.875rem; }
.period-control button:disabled, .decade-heading button:disabled, .year-grid button:disabled { color: #8896a3; cursor: default; }
.period-control button:hover:not(:disabled), .decade-heading button:hover:not(:disabled),
.year-grid button:hover:not(:disabled), .year-grid [aria-current] { background: #e2f3ee; color: #12685d; }
.period-control :deep(.month-picker) { --el-date-editor-width: 112px; }
.period-control :deep(.el-input__wrapper) { box-shadow: none; }
.period-control :deep(.el-input__inner) { text-align: center; }
.period-control :deep(.el-input__prefix) { display: none; }
.decade-heading { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
.decade-heading button { padding: 0 8px; font-size: 1.25rem; }
.year-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 4px; }
.year-grid button { padding: 5px 0; }
.category-tabs { margin-bottom: 8px; }
.category-tabs :deep(.el-button--primary) {
  --el-button-hover-bg-color: #0b5148;
  --el-button-hover-border-color: var(--el-button-hover-bg-color);
}
.status { margin: 16px 0; color: #50657b; }
.ranking { margin: 0; padding-inline-start: 28px; }
.ranking li::marker { color: #676b70; font-weight: 700; font-variant-numeric: tabular-nums; }
.ranking li + li { border-top: 1px solid #dce5ef; }
.ranking li > div { display: flex; justify-content: space-between; flex-wrap: wrap; gap: 2px 12px; padding: 7px 0; }
.ranking span { overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
.legend { display: flex; gap: 16px; font-size: 0.875rem; }
.trend-chart { height: 195px; }
@media (max-width: 900px) {
  .statistics { grid-template-columns: minmax(0, 1fr); grid-template-areas: "monthly" "breakdown" "lifetime" "trend"; }
}
</style>
