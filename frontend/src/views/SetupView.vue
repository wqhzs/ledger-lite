<script setup lang="ts">
import { ElAlert, ElButton } from 'element-plus'
import { onMounted, ref } from 'vue'
import { initializeCsrfToken } from '../api/client'

const status = ref<'checking' | 'ready' | 'unavailable'>('checking')

async function checkConnection() {
  status.value = 'checking'
  try {
    await initializeCsrfToken()
    status.value = 'ready'
  } catch {
    status.value = 'unavailable'
  }
}

onMounted(checkConnection)
</script>

<template>
  <main class="setup">
    <section class="panel" aria-labelledby="setup-title">
      <h1 id="setup-title">简账</h1>
      <div aria-live="polite">
        <p v-if="status === 'checking'">正在连接后端…</p>
        <ElAlert
          v-else-if="status === 'ready'"
          title="后端已连接，安全凭证初始化成功"
          type="success"
          :closable="false"
        />
        <template v-else>
          <ElAlert title="无法连接后端，请检查 Spring Boot 服务" type="error" :closable="false" />
          <ElButton type="primary" @click="checkConnection">重试</ElButton>
        </template>
      </div>
    </section>
  </main>
</template>

<style scoped>
.setup {
  min-height: 100dvh;
  display: grid;
  place-items: center;
  padding: 20px;
  box-sizing: border-box;
  background: radial-gradient(at 16% 22%, #dcefe9, transparent 58%);
}

.panel {
  width: min(100%, 440px);
  padding: 30px;
  box-sizing: border-box;
  border: 1px solid #dce5ef;
  border-radius: 14px;
  background: white;
}

h1 {
  margin: 0 0 20px;
  font-size: 30px;
}

.el-button {
  margin-top: 16px;
}
</style>
