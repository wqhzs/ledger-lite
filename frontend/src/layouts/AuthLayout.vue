<script setup lang="ts">
import 'element-plus/es/components/form/style/css'
import 'element-plus/es/components/form-item/style/css'
import { useRoute } from 'vue-router'
import AppBrand from '../components/AppBrand.vue'

const route = useRoute()
</script>

<template>
  <main class="auth-layout">
    <section class="auth-panel" aria-labelledby="auth-title">
      <AppBrand />
      <h1 id="auth-title">{{ route.meta.title }}</h1>
      <RouterView />
      <RouterLink v-if="route.name === 'login'" :to="{ name: 'register' }">创建账号</RouterLink>
      <RouterLink v-else :to="{ name: 'login' }">已有账号，返回登录</RouterLink>
    </section>
  </main>
</template>

<style scoped>
.auth-layout {
  display: grid;
  min-height: 100dvh;
  box-sizing: border-box;
  place-items: center;
  padding: 20px;
  background: radial-gradient(at 16% 22%, #dcefe9, transparent 58%), #edf3f9;
}

.auth-panel {
  width: min(100%, 440px);
  box-sizing: border-box;
  padding: 30px;
  border: 1px solid #dce5ef;
  border-radius: 14px;
  background: white;
}

h1 {
  margin: 20px 0 16px;
  font-size: clamp(26px, 7vw, 34px);
  line-height: 1.2;
}

a {
  color: #12685d;
}

:deep(.auth-form) {
  --auth-input-height: 43px;
}

:deep(.auth-form .el-form-item) {
  --el-form-item-margin-bottom: 26px;
}

:deep(.auth-form .last-field) {
  --el-form-item-margin-bottom: 30px;
}

:deep(.auth-form .el-form-item__label) {
  height: var(--auth-input-height);
  line-height: var(--auth-input-height);
  white-space: nowrap;
}

:deep(.auth-form .el-form-item__error) {
  position: static;
  flex: 0 0 100%;
  padding-top: 6px;
  line-height: 1.4;
}

:deep(.auth-form .el-input) {
  --el-input-height: var(--auth-input-height);
  --el-input-border-radius: 8px;
  font-size: 16px;
}

:deep(.auth-form .submit-error) {
  margin: 0 0 12px;
  color: #a12737;
  font-size: 14px;
}

:deep(.auth-form .submit) {
  width: 100%;
  margin: 0 0 16px;
}
</style>
