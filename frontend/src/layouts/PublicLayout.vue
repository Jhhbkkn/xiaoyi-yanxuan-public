<script setup lang="ts">
import { staticDemo } from '@/api/staticDemo'
import { RouterLink, RouterView, useRoute } from 'vue-router'
import SiteHeader from '@/components/SiteHeader.vue'

const route = useRoute()
</script>

<template>
  <a class="skip-link" href="#app-main">跳到主要内容</a>
  <div class="public-layout min-h-screen" :class="{ 'school-detail-layout': route.name === 'school-detail', 'recommend-layout': route.name === 'recommend', 'profile-layout': route.name === 'profile' }">
    <SiteHeader />
    <main id="app-main" tabindex="-1"><RouterView /></main>
    <footer class="border-t py-6 text-sm text-muted-foreground">
      <div class="page-shell flex flex-wrap items-center justify-between gap-2">
        <span>小怡研选 · 考研择校智能助手</span><div class="flex gap-5"><RouterLink v-if="!staticDemo" to="/feedback">问题反馈</RouterLink><span>让每一步选择都有依据</span></div>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.public-layout { background: #f7f1fd url('/brand/schools-campus-background.png') center top / 100% auto no-repeat; padding-top: 16px; }
.school-detail-layout { background-image: linear-gradient(to bottom, transparent 35%, #f7f1fd 100%), url('/brand/reference-assets/backgrounds/09-clouds-sunrise.png'); background-size: 100% 56.3vw, 100% auto; }
.recommend-layout { background-color: #f6edfc; background-image: url('/brand/reference-assets/backgrounds/06-cherry-lake.png'); background-position: left top; }
.recommend-layout :deep(.selection-page), .profile-layout :deep(.profile-page) { background: transparent; }
@media (max-width: 700px) {
  .public-layout { padding-top: 12px; background-size: auto 420px; }
  .school-detail-layout { background-size: 100% 420px, auto 420px; }
  .recommend-layout { background-size: auto 600px; }
}
</style>
