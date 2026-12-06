<template>
  <RouterView />
</template>

<style>
:root {
  font: 16px/1.55 "Segoe UI", "Microsoft YaHei", sans-serif;
  color: #12283e;
  background: #edf3f9;
  --el-color-primary: #12685d;
}

body {
  margin: 0;
}

.el-button.auth-action {
  --el-button-hover-bg-color: #0b5148;
  --el-button-hover-border-color: var(--el-button-hover-bg-color);
  --el-button-active-bg-color: #083e37;
  --el-button-active-border-color: var(--el-button-active-bg-color);
  --el-button-disabled-bg-color: #6b9e97;
  --el-button-disabled-border-color: var(--el-button-disabled-bg-color);
  --el-button-outline-color: #43a696;
}
</style>
