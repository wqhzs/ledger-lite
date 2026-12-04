<script setup>
import { ElInput } from 'element-plus'
import 'element-plus/es/components/input/style/css'
import { ref } from 'vue'

defineProps({
  id: { type: String, required: true },
  label: { type: String, required: true },
  disabled: Boolean,
})

const password = defineModel({ type: String, required: true })
const visible = ref(false)
</script>

<template>
  <ElInput :id="id" v-model="password" :type="visible ? 'text' : 'password'" :disabled="disabled">
    <template #suffix>
      <button
        class="password-toggle"
        type="button"
        :aria-label="'显示' + label"
        :aria-controls="id"
        :aria-pressed="visible"
        :title="(visible ? '隐藏' : '显示') + label"
        :disabled="disabled"
        @mousedown.prevent
        @click="visible = !visible"
      >
        <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7"
          stroke-linecap="round" stroke-linejoin="round">
          <path d="M2 12s3.6-6 10-6 10 6 10 6-3.6 6-10 6S2 12 2 12Z" />
          <circle cx="12" cy="12" r="2.5" />
          <path v-if="visible" d="m4 4 16 16" />
        </svg>
      </button>
    </template>
  </ElInput>
</template>

<style scoped>
.password-toggle {
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  padding: 0;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #50657b;
  cursor: pointer;
}

.password-toggle:hover:not(:disabled) {
  background: #e2f3ee;
  color: #12685d;
}

.password-toggle:focus-visible {
  outline: 2px solid #12685d;
  outline-offset: 1px;
}

.password-toggle:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.password-toggle svg {
  width: 20px;
  height: 20px;
}
</style>
