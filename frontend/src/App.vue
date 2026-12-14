<script setup lang="ts">
import { RouterView } from 'vue-router'
import EmailBindingReminder from '@/components/EmailBindingReminder.vue'
import GuestMigrationDialog from '@/components/GuestMigrationDialog.vue'
</script>

<template>
  <p class="demo-notice">公开演示版 · 院校、分数及招生计划均为虚构示例</p>
  <RouterView />
  <EmailBindingReminder />
  <GuestMigrationDialog />
</template>

<style scoped>
.demo-notice {
  margin: 0;
  padding: .45rem 1rem;
  background: #f2e8fc;
  color: #4f326d;
  text-align: center;
  font-size: .875rem;
}
</style>
