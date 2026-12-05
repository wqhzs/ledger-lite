<script setup lang="ts">
import ledgerLogo from '../assets/ledger-logo.png'
</script>

<template>
  <div class="brand">
    <img class="mark" :src="ledgerLogo" alt="" width="37" height="37">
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
  display: block;
  flex: none;
  border-radius: 11px;
  object-fit: cover;
}
</style>
