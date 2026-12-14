<script setup lang="ts">
import { useFavoritesStore } from '@/stores/favorites'
const props = defineProps<{ hideSignInHint?: boolean }>()
const favorites = useFavoritesStore()
</script>
<template>
  <div v-if="(!props.hideSignInHint && !favorites.signedIn) || favorites.loading || favorites.saving || favorites.error || favorites.notice" class="favorite-status">
    <p v-if="!props.hideSignInHint && !favorites.signedIn"><RouterLink :to="{ path: '/login', query: { redirect: $route.fullPath } }">登录后保存和查看账号收藏</RouterLink></p>
    <p v-if="favorites.loading" role="status">正在读取账号收藏…</p>
    <p v-else-if="favorites.saving" role="status">正在同步收藏…</p>
    <p v-if="favorites.error" role="alert">{{ favorites.error }} <button v-if="favorites.signedIn" :disabled="favorites.busy" type="button" @click="favorites.load">重新读取</button> <RouterLink to="/login">前往登录</RouterLink></p>
    <p v-if="favorites.notice" role="status">{{ favorites.notice }}</p>
  </div>
</template>
<style scoped>
.favorite-status{color:#795391;font-size:.85rem;line-height:1.8;margin:.7rem 0;overflow-wrap:anywhere}.favorite-status a,.favorite-status button{text-decoration:underline;margin-inline-end:.5rem}
</style>
