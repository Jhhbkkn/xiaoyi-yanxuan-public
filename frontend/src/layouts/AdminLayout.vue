<script setup lang="ts">
import { ArrowLeft } from '@lucide/vue'
import { RouterLink, RouterView, useRouter } from 'vue-router'
import { auth, signOutSession } from '@/stores/auth'
const router = useRouter()
function signOut() { void signOutSession(); void router.push('/') }

import BrandMark from '@/components/BrandMark.vue'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
</script>

<template>
  <a class="skip-link" href="#app-main">跳到主要内容</a>
  <div class="min-h-screen">
    <header class="border-b bg-surface">
      <div class="admin-header page-shell flex items-center justify-between gap-4 py-4">
        <div class="flex items-center gap-3"><BrandMark /><Badge variant="outline">管理后台</Badge></div>
        <div class="admin-account flex items-center gap-3"><span class="admin-identity">{{ auth.user?.displayName || auth.user?.username }}</span><Button variant="ghost" as-child><RouterLink to="/"><ArrowLeft aria-hidden="true" />考生端</RouterLink></Button><Button variant="outline" @click="signOut">退出</Button></div>
      </div>
    </header>
    <main id="app-main" class="page-shell py-12" tabindex="-1"><RouterView /></main>
  </div>
</template>

<style scoped>
.admin-header,.admin-account{flex-wrap:wrap;min-width:0}.admin-identity{overflow-wrap:anywhere;max-width:100%;font-size:.875rem}@media(max-width:640px){.admin-account{width:100%}.admin-identity{flex:1 1 100%}}
</style>
