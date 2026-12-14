<script setup lang="ts">
import { Construction } from '@lucide/vue'
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader } from '@/components/ui/card'

const route = useRoute()
const isProtected = computed(() => route.meta.requiresAuth === true)
</script>

<template>
  <section class="w-full py-12 sm:py-16">
    <Card class="mx-auto max-w-2xl border-primary/20 bg-surface shadow-soft">
      <CardHeader>
        <div class="mb-4 flex items-center justify-between gap-3">
          <span class="eyebrow">{{ route.meta.eyebrow || 'FOUNDATION' }}</span><Badge v-if="isProtected" variant="outline">需要登录</Badge>
        </div>
        <div class="mb-3 grid size-11 place-items-center rounded-md bg-accent text-primary"><Construction aria-hidden="true" /></div>
        <h1 class="text-2xl font-semibold">{{ route.meta.title }}</h1>
        <CardDescription class="text-base leading-7">{{ route.meta.description }}</CardDescription>
      </CardHeader>
      <CardContent class="flex flex-wrap gap-3">
        <Button as-child><RouterLink to="/">返回首页</RouterLink></Button>
        <Button v-if="route.meta.section !== 'auth'" as-child variant="outline"><RouterLink to="/login">前往登录入口</RouterLink></Button>
      </CardContent>
    </Card>
  </section>
</template>
