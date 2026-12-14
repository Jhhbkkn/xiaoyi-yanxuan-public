<script setup lang="ts">
import { staticDemo } from '@/api/staticDemo'
import { Menu } from '@lucide/vue'
import { RouterLink } from 'vue-router'
import BrandMark from '@/components/BrandMark.vue'
import { auth, signOutSession } from '@/stores/auth'
import { useRouter } from 'vue-router'
const router = useRouter()
function signOut() { void signOutSession(); void router.push('/') }
import { Button } from '@/components/ui/button'
import { Sheet, SheetClose, SheetContent, SheetHeader, SheetTitle, SheetTrigger } from '@/components/ui/sheet'

const navigation = [
  { to: '/', label: '首页' },
  { to: '/schools', label: '院校搜索' },
  { to: '/recommend', label: '智能择校' },
  { to: '/compare', label: '院校对比' },
  { to: '/profile', label: '个人中心' },
].filter(item => !staticDemo || item.to !== '/profile')
</script>

<template>
  <div class="site-navigation">
    <RouterLink to="/" class="nav-brand" aria-label="小怡研选首页"><BrandMark /></RouterLink>
    <nav class="desktop-navigation" aria-label="主要导航">
      <RouterLink v-for="item in navigation" :key="item.to" :to="item.to" class="nav-item" active-class="nav-item--active" :exact-active-class="item.to === '/' ? 'nav-item--active' : ''">{{ item.label }}</RouterLink>
      <span class="nav-divider" aria-hidden="true" />
      <template v-if="auth.user"><RouterLink v-if="auth.user.roles.includes('ADMIN')" class="nav-item" to="/admin">管理后台</RouterLink><span class="nav-user">{{ auth.user.displayName || auth.user.username }}</span><button class="nav-login" type="button" @click="signOut">退出</button></template><RouterLink v-else-if="!staticDemo" class="nav-login" to="/login">登录</RouterLink>
    </nav>
    <div class="mobile-navigation">
      <Sheet>
        <SheetTrigger as-child><Button variant="outline" size="icon" aria-label="打开导航菜单"><Menu aria-hidden="true" /></Button></SheetTrigger>
        <SheetContent class="bg-surface">
          <SheetHeader><SheetTitle class="text-left">小怡研选导航</SheetTitle></SheetHeader>
          <nav class="grid gap-2 px-4" aria-label="移动端导航">
            <SheetClose v-for="item in navigation" :key="item.to" as-child><RouterLink class="rounded-md px-3 py-3 font-medium hover:bg-accent" :to="item.to">{{ item.label }}</RouterLink></SheetClose>
            <template v-if="auth.user"><span class="px-3 py-2">{{ auth.user.displayName || auth.user.username }}</span><SheetClose v-if="auth.user.roles.includes('ADMIN')" as-child><RouterLink class="px-3 py-3" to="/admin">管理后台</RouterLink></SheetClose><SheetClose as-child><button class="px-3 py-3 text-left" type="button" @click="signOut">退出</button></SheetClose></template><SheetClose v-else-if="!staticDemo" as-child><RouterLink class="rounded-md px-3 py-3 font-medium hover:bg-accent" to="/login">登录</RouterLink></SheetClose>
          </nav>
        </SheetContent>
      </Sheet>
    </div>
  </div>
</template>

<style scoped>
.site-navigation { display: flex; align-items: center; justify-content: space-between; gap: 20px; min-height: 50px; }
.nav-brand { flex-shrink: 0; border-radius: 8px; }
.desktop-navigation { display: flex; align-items: center; gap: clamp(8px, 1.5vw, 26px); }
.nav-item, .nav-login { display: inline-flex; align-items: center; justify-content: center; padding: 9px 19px; border-radius: 999px; color: #503166; font-size: clamp(0.9rem, 1.22vw, 1.2rem); font-weight: 650; text-decoration: none; white-space: nowrap; transition: background 180ms; }
.nav-item:hover, .nav-item--active { background: #eed8fb; color: #6d35a0; }
.nav-login { min-width: 94px; border: 1.5px solid #a16adc; color: #7843a5; }
.nav-login:hover { background: #f0e2fc; }
.nav-user { max-width: 150px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: #704b83; font-size: .85rem; }
.nav-divider { width: 1px; height: 23px; margin-inline: 4px; background: #c7a6e4; }
.mobile-navigation { display: none; }
@media (max-width: 1200px) { .desktop-navigation { gap: 4px; } .nav-item { padding-inline: 13px; } }
@media (max-width: 900px) { .desktop-navigation { display: none; } .mobile-navigation { display: block; } }
@media (max-width: 380px) { .nav-brand :deep(.brand-logo--compact) { width: 188px; height: 44px; } .nav-brand :deep(.brand-logo--compact img) { width: 218px; left: -17px; } }
</style>
