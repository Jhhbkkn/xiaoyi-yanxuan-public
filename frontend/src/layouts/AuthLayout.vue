<script setup lang="ts">
import { ArrowLeft } from '@lucide/vue'
import { RouterLink, RouterView } from 'vue-router'

import BrandMark from '@/components/BrandMark.vue'
import { Button } from '@/components/ui/button'
</script>

<template>
  <a class="skip-link" href="#app-main">跳到主要内容</a>
  <div class="grid min-h-screen grid-rows-[auto_1fr]">
    <header class="page-shell flex items-center justify-between gap-4 py-5">
      <RouterLink to="/" class="rounded-md" aria-label="小怡研选首页"><BrandMark /></RouterLink>
      <Button variant="ghost" as-child><RouterLink to="/"><ArrowLeft aria-hidden="true" />返回首页</RouterLink></Button>
    </header>
    <main id="app-main" class="page-shell grid place-items-center py-10" tabindex="-1"><RouterView :key="$route.path" /></main>
  </div>
</template>
