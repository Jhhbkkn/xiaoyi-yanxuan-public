<script setup lang="ts">
import { LockKeyhole, MessageCircle, ShieldCheck } from '@lucide/vue'
import { RouterLink } from 'vue-router'
import { auth } from '@/stores/auth'
</script>

<template>
  <nav class="profile-account-tools" aria-label="账号工具">
    <RouterLink to="/account/security"><LockKeyhole :size="16" aria-hidden="true" />账号安全</RouterLink>
    <RouterLink to="/feedback"><MessageCircle :size="16" aria-hidden="true" />问题反馈</RouterLink>
    <RouterLink v-if="auth.user?.roles.some(role => role.toUpperCase() === 'ADMIN')" to="/admin"><ShieldCheck :size="16" aria-hidden="true" />管理后台</RouterLink>
  </nav>
</template>

<style scoped>
.profile-account-tools { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 14px; }
.profile-account-tools a { display: inline-flex; align-items: center; justify-content: center; gap: 6px; min-height: 40px; padding: 8px 12px; border: 1px solid #d8bce9; border-radius: 12px; background: #ffffffdb; color: #714194; font-size: .82rem; font-weight: 650; text-decoration: none; transition: background 160ms, border-color 160ms; }
.profile-account-tools a:hover { background: #fff; border-color: #a972cb; }
.profile-account-tools svg { flex-shrink: 0; }
</style>
