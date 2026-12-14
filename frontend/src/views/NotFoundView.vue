<script setup lang="ts">
import { ArrowLeft } from '@lucide/vue'
import { RouterLink } from 'vue-router'

import { Button } from '@/components/ui/button'
</script>

<template>
  <main id="app-main" class="page-shell grid min-h-screen place-items-center py-16" tabindex="-1">
    <div class="max-w-xl">
      <p class="eyebrow">404 · TRAIL ENDS HERE</p><h1 class="mt-4 text-4xl font-semibold tracking-tight sm:text-6xl">这条路暂时走不通。</h1>
      <p class="mt-5 leading-7 text-muted-foreground">页面不存在，或地址已经发生变化。</p>
      <Button class="mt-8" as-child><RouterLink to="/"><ArrowLeft aria-hidden="true" />返回首页</RouterLink></Button>
    </div>
  </main>
</template>
