<script setup lang="ts">
import { ElForm } from 'element-plus'

defineProps<{ disabled?: boolean }>()
const emit = defineEmits<{ submit: [] }>()
</script>

<template>
  <div @submit.prevent="emit('submit')">
    <ElForm label-position="left" label-width="72px" :disabled="disabled">
      <slot />
    </ElForm>
  </div>
</template>
