<script setup lang="ts">
import SiteNavigation from '@/components/SiteNavigation.vue'
</script>

<template>
  <header class="site-header"><SiteNavigation /></header>
</template>

<style scoped>
.site-header {
  position: relative;
  z-index: 5;
  width: calc(100% - 48px);
  max-width: 1800px;
  margin: 0 auto;
  padding: 10px 30px;
  border: 1px solid rgb(255 255 255 / 65%);
  border-radius: 24px;
  background: rgb(255 255 255 / 73%);
  backdrop-filter: blur(18px);
}
@media (max-width: 700px) {
  .site-header { width: calc(100% - 24px); padding: 8px 12px; border-radius: 18px; }
}
</style>
