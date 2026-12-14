<script setup lang="ts">
import type { StatisticsSummary } from '../../api/statistics'
import { formatMoney } from './statisticsFormat'

defineProps<{ summary: StatisticsSummary }>()
</script>

<template>
  <dl class="summary">
    <div class="balance"><dt>结余</dt><dd>{{ formatMoney(summary.balance) }}</dd></div>
    <div><dt>收入</dt><dd class="income">{{ formatMoney(summary.income) }}</dd></div>
    <div><dt>支出</dt><dd class="expense">{{ formatMoney(summary.expense) }}</dd></div>
  </dl>
</template>

<style scoped>
.summary { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 16px; margin: 0; }
.balance { grid-column: 1 / -1; }
dt { color: #50657b; font-size: 0.875rem; }
dd { margin: 0; font-size: 1.25rem; font-weight: 700; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.balance dd { font-size: clamp(1.6rem, 4vw, 2.25rem); }
.income { color: #07966f; }
.expense { color: #df5468; }
</style>
