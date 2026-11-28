<template>
  <div class="brand">
    <span class="mark" aria-hidden="true">简</span>
    <span class="brand-name">简账</span>
  </div>
</template>

<style scoped>
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 22px;
  font-weight: 750;
  white-space: nowrap;
}

.mark {
  display: grid;
  place-items: center;
  flex: 0 0 37px;
  height: 37px;
  border-radius: 10px;
  color: #133b37;
  background: #a8e9d7;
  font-weight: 800;
}
</style>
