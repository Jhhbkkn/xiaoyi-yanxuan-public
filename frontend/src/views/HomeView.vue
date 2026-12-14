<script setup lang="ts">
import { ArrowRight, Bot, Heart, Landmark, Layers, Laptop } from '@lucide/vue'
import { onBeforeUnmount } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import SiteHeader from '@/components/SiteHeader.vue'

const router = useRouter()
let navigationTimer: ReturnType<typeof setTimeout> | undefined

function followButton(event: MouseEvent, destination: string) {
  if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return
  event.preventDefault()
  if (navigationTimer !== undefined) return
  const delay = window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 200
  navigationTimer = setTimeout(() => {
    navigationTimer = undefined
    void router.push(destination)
  }, delay)
}

onBeforeUnmount(() => clearTimeout(navigationTimer))

const features = [
  { title: '计算机院校信息', description: `聚焦院校、专业与招生信息，
让择校有据可查`, icon: Landmark, to: '/schools' },
  { title: '智能择校推荐', description: `从成绩、方向与偏好出发，
探索适合自己的院校`, icon: Bot, to: '/recommend' },
  { title: '个性化收藏对比', description: `收藏心仪院校，多维度对比
院校与专业差异`, icon: Heart, to: '/compare' },
]
</script>

<template>
  <a class="skip-link" href="#app-main">跳到主要内容</a>
  <div class="home-page">
    <SiteHeader />
    <main id="app-main" class="home-hero" tabindex="-1">
      <div class="hero-character" aria-hidden="true">
        <div class="character-glow" />
        <img src="/brand/xiaoyi-character.png" alt="" fetchpriority="high" />
      </div>
      <section class="hero-story" aria-labelledby="home-title">
        <p class="platform-label"><Laptop aria-hidden="true" />计算机考研择校平台</p>
        <h1 id="home-title">好的选择，<span>让努力不被辜负</span></h1>
        <p class="hero-summary">专为计算机考研学子打造的择校平台，<br class="desktop-break" />帮你对比院校、专业，了解历年分数线与招生信息，<br class="desktop-break" />找到更适合自己的<span>计算机考研目标院校。</span></p>
        <div class="hero-actions">
          <RouterLink v-slot="{ href }" to="/recommend" custom><a :href="href" class="hero-button hero-button--primary" @click="followButton($event, '/recommend')">开始择校<ArrowRight aria-hidden="true" /></a></RouterLink>
          <RouterLink v-slot="{ href }" to="/schools" custom><a :href="href" class="hero-button hero-button--secondary" @click="followButton($event, '/schools')"><Layers aria-hidden="true" />查看院校库</a></RouterLink>
        </div>
        <ul class="home-features" aria-label="探索平台功能">
          <li v-for="feature in features" :key="feature.to">
            <RouterLink :to="feature.to" class="home-feature">
              <component :is="feature.icon" class="home-feature-icon" aria-hidden="true" />
              <h2>{{ feature.title }}</h2>
              <p>{{ feature.description }}</p>
            </RouterLink>
          </li>
        </ul>
      </section>
    </main>
  </div>
</template>

<style scoped>
.home-page {
  min-height: 100svh;
  padding-top: 16px;
  overflow: clip;
  background: linear-gradient(90deg, rgb(253 246 255 / 20%), transparent 75%), url('/brand/home-background.png') center / cover;
}
.home-hero {
  position: relative;
  width: min(calc(100% - 10vw), 1600px);
  min-height: max(720px, calc(100svh - 100px));
  margin: 0 auto;
  display: flex;
  align-items: center;
}
.hero-story { position: relative; z-index: 2; width: 66%; padding: 56px 0 74px; }
.platform-label {
  display: inline-flex; align-items: center; gap: 13px;
  margin: 0 0 27px; padding: 8px 22px;
  border: 1px solid rgb(255 255 255 / 90%); border-radius: 999px;
  background: linear-gradient(105deg, #eddbfbcc, #f4dffc99);
  color: #713b88; font-size: clamp(1rem, 1.5vw, 1.5rem); font-weight: 700; letter-spacing: 0.05em;
}
.platform-label svg { width: 30px; height: 30px; }
h1 {
  margin: 0; color: #66367e; font-family: var(--font-display);
  font-size: clamp(2.4rem, 3.45vw, 4rem); font-weight: 800; line-height: 1.45; letter-spacing: -0.025em;
  text-shadow: 0 2px 0 rgb(255 255 255 / 50%);
}
h1 span { position: relative; display: inline-block; white-space: nowrap; }
h1 span::after {
  position: absolute; bottom: -8px; right: 6%; width: 64%; height: 15px;
  content: ''; border-top: 6px solid #f5a5de; border-radius: 50%; transform: rotate(-3deg);
}
.hero-summary { margin: 28px 0 0; color: #6d567d; font-size: clamp(1rem, 1.36vw, 1.4rem); line-height: 1.85; letter-spacing: 0.045em; }
.hero-summary span { color: #73428d; font-weight: 650; }
.hero-actions { display: flex; flex-wrap: wrap; gap: 24px; margin-top: 44px; }
.hero-button {
  display: inline-flex; min-height: 60px; min-width: 224px; align-items: center; justify-content: center; gap: 16px;
  padding: 14px 30px; border: 1.5px solid transparent; border-radius: 999px;
  font-size: clamp(1rem, 1.55vw, 1.6rem); font-weight: 700; text-decoration: none;
  transition: background 180ms, box-shadow 180ms;
}
.hero-button svg { width: 27px; height: 27px; }
.hero-button--primary { color: white; background: linear-gradient(135deg, #ae67db, #8646b8); box-shadow: 0 12px 26px #ad6fd136, inset 0 1px 1px #ffffff66; }
.hero-button--primary:hover { background: linear-gradient(135deg, #9b52c9, #7534a3); box-shadow: 0 14px 30px #ad6fd155; }
.hero-button--secondary { color: #7843a5; border-color: #bd91e4; background: #ffffff88; }
.hero-button--secondary:hover { background: #fff; }
.home-features { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; width: 87%; padding: 0; margin: 54px 0 0; list-style: none; }
.home-feature {
  display: flex; height: 100%; min-height: 164px; flex-direction: column; align-items: center; justify-content: center;
  padding: 22px 10px 18px; border: 1.5px solid #ffffffdd; border-radius: 22px;
  background: #fff9ffad; box-shadow: 0 8px 30px #aa75c00c;
  text-align: center; text-decoration: none; backdrop-filter: blur(10px);
  transition: background 180ms, transform 180ms;
}
.home-feature:hover { background: #fff9fff2; transform: translateY(-4px); }
.home-feature-icon { width: 38px; height: 38px; margin-bottom: 13px; color: #a167d0; stroke-width: 1.8; }
.home-features li:nth-child(3) .home-feature-icon { color: #c46cba; }
.home-feature h2 { margin: 0; color: #523365; font-size: clamp(0.95rem, 1.35vw, 1.35rem); font-weight: 750; }
.home-feature p { margin: 9px 0 0; color: #755e83; font-size: clamp(0.77rem, 0.96vw, 1rem); line-height: 1.65; white-space: pre-line; }
.hero-character { position: absolute; z-index: 1; right: -7vw; bottom: 0; width: 58%; height: 100%; pointer-events: none; }
.hero-character img { position: absolute; right: 0; bottom: -9%; height: 104%; width: auto; max-width: none; filter: drop-shadow(0 10px 20px #824a8f16); }
.character-glow { position: absolute; inset: 12% 0 0; background: radial-gradient(ellipse, #fff9ffbb, transparent 68%); }
@media (min-width: 1600px) { .home-hero { min-height: max(800px, calc(100svh - 100px)); } .hero-story { padding-top: 64px; } .home-features { margin-top: 56px; } .home-feature { min-height: 184px; } .hero-button { min-width: 264px; min-height: 66px; } }
@media (max-width: 1200px) {
  .home-hero { width: calc(100% - 80px); }
  .hero-story { width: 70%; }
  h1 { font-size: 2.6rem; }
  .hero-character { right: -12vw; }
  .hero-character img { height: 91%; bottom: -5%; }
  .home-features { width: 90%; }
  .hero-actions { gap: 16px; }
  .hero-button { min-width: 200px; }
}
@media (max-width: 900px) {
  .hero-story { width: 82%; }
  .hero-character { right: -22vw; opacity: 0.4; }
  .home-feature { background: #fffaffdb; }
}
@media (max-width: 640px) {
  .home-hero { width: calc(100% - 40px); min-height: calc(100svh - 90px); }
  .hero-story { width: 100%; padding: 44px 0 36px; }
  .platform-label { gap: 8px; padding: 7px 12px; font-size: 0.87rem; margin-bottom: 23px; }
  .platform-label svg { width: 23px; height: 23px; }
  h1 { max-width: 360px; font-size: clamp(1.6rem, 6.5vw, 2.4rem); line-height: 1.6; }
  .hero-summary { margin-top: 24px; font-size: 0.9rem; letter-spacing: 0; }
  .desktop-break { display: none; }
  .hero-actions { gap: 12px; margin-top: 28px; }
  .hero-button { min-width: 0; min-height: 50px; padding: 12px 18px; gap: 9px; font-size: 0.95rem; }
  .hero-button svg { width: 21px; height: 21px; }
  .home-features { width: 100%; margin-top: 34px; gap: 9px; }
  .home-feature { min-height: 148px; padding: 16px 8px; border-radius: 16px; }
  .home-feature-icon { width: 29px; height: 29px; margin-bottom: 11px; }
  .home-feature h2 { font-size: 0.82rem; }
  .home-feature p { font-size: 0.7rem; white-space: normal; }
  .hero-character { right: -48vw; opacity: 0.12; }
}

@media (max-width: 700px) { .home-page { padding-top: 12px; } }
</style>
