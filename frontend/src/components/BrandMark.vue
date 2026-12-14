<script setup lang="ts">
withDefaults(defineProps<{ size?: 'compact' | 'large' }>(), { size: 'compact' })
</script>

<template>
  <span class="brand-logo" :class="`brand-logo--${size}`">小怡研选</span>
</template>

<style scoped>
.brand-logo {
  display: inline-block;
  color: #513576;
  font-size: 1.65rem;
  font-weight: 800;
  white-space: nowrap;
}
.brand-logo--large { font-size: 2.5rem; }
</style>
