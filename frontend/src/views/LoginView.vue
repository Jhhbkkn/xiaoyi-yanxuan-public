<script setup lang="ts">
import { ArrowLeft, ArrowRight, BarChart3, Bot, Database, Eye, EyeOff, GraduationCap, LockKeyhole, Sparkles, UserRound } from '@lucide/vue'
import { reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { login } from '@/stores/auth'
import { resolveSafeRedirect } from '@/router/guards'

import BrandMark from '@/components/BrandMark.vue'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'

const form = reactive({
  account: '',
  password: '',
  remember: false,
})

const errors = reactive({
  account: '',
  password: '',
})

const router = useRouter()
const route = useRoute()
const role = ref<'USER' | 'ADMIN'>('USER')
const pending = ref(false)
const showPassword = ref(false)
const notice = ref(route.query.registered === '1' ? '注册成功，请使用新账号登录。' : '')

const features = [
  { label: '计算机考研院校信息', icon: Database },
  { label: '智能择校推荐', icon: Bot },
  { label: '收藏对比 · 更懂你', icon: BarChart3 },
]

function clearFieldError(field: 'account' | 'password') {
  errors[field] = ''
  notice.value = ''
}

async function submitLogin() {
  errors.account = form.account.trim() ? '' : '请输入账号、邮箱或手机号'
  errors.password = form.password ? '' : '请输入密码'
  notice.value = ''
  if (errors.account || errors.password || pending.value) return
  pending.value = true
  try {
    await login(form.account.trim(), form.password, role.value, form.remember)
    const fallback = role.value === 'ADMIN' ? '/admin' : '/'
    await router.push(resolveSafeRedirect(route.query.redirect, fallback, role.value === 'ADMIN'))
  }
  catch (error) { notice.value = error instanceof Error ? error.message : '登录失败，请重试' }
  finally { pending.value = false }
}

</script>

<template>
  <a class="skip-link" href="#login-panel">跳到登录表单</a>
  <main id="app-main" class="landing-page" tabindex="-1">
    <header class="landing-header">
      <RouterLink class="login-brand" to="/" aria-label="返回小怡研选首页"><BrandMark size="large" /></RouterLink>
      <span class="header-divider" aria-hidden="true" />
      <p>计算机考研择校平台</p>
      <RouterLink class="back-home" to="/"><ArrowLeft aria-hidden="true" />返回首页</RouterLink>
    </header>

    <div class="landing-grid">
      <section class="brand-story" aria-labelledby="landing-title">
        <div class="headline-wrap">
          <p id="landing-title" class="login-slogan">好的选择，<br />让努力不被辜负。</p>
          <span class="headline-stroke" aria-hidden="true" />
          <Sparkles class="headline-sparkle" aria-hidden="true" />
        </div>
        <p class="brand-summary">专注计算机考研择校，<br />用数据与智能推荐，陪你找到更适合的方向。</p>

        <ul class="feature-list" aria-label="平台能力">
          <li v-for="feature in features" :key="feature.label">
            <span class="feature-icon"><component :is="feature.icon" aria-hidden="true" /></span>
            <span>{{ feature.label }}</span>
          </li>
        </ul>
      </section>

      <section class="character-stage" aria-label="小怡研选品牌形象">
        <div class="character-halo" aria-hidden="true" />
        <div class="brand-bubble" aria-hidden="true">
          <GraduationCap />
          <span>计算机考研择校</span>
        </div>
        <img
          class="character-image"
          src="/brand/xiaoyi-character.png"
          alt="小怡研选的 Q 版品牌形象正在记录择校笔记"
        />
        <span class="sparkle sparkle-one" aria-hidden="true">✦</span>
        <span class="sparkle sparkle-two" aria-hidden="true">✦</span>
      </section>

      <section id="login-panel" class="login-panel" aria-labelledby="login-title">
        <div class="login-heading">
          <h1 id="login-title">欢迎登录 小怡研选</h1>
          <span class="title-underline" aria-hidden="true" />
          <p>你的计算机考研择校助手</p>
        </div>

        <form class="login-form" novalidate @submit.prevent="submitLogin">
          <div class="role-tabs" aria-label="选择登录身份"><button type="button" :class="{ active: role === 'USER' }" @click="role = 'USER'">用户登录</button><button type="button" :class="{ active: role === 'ADMIN' }" @click="role = 'ADMIN'">管理员登录</button></div>
          <div class="form-field">
            <label class="sr-only" for="account">账号、邮箱或手机号</label>
            <UserRound class="field-icon" aria-hidden="true" />
            <Input
              id="account"
              v-model="form.account"
              class="login-input"
              autocomplete="username"
              placeholder="请输入账号/邮箱/手机号"
              :aria-invalid="Boolean(errors.account)"
              :aria-describedby="errors.account ? 'account-error' : undefined"
              @input="clearFieldError('account')"
            />
            <p v-if="errors.account" id="account-error" class="field-error" role="alert">{{ errors.account }}</p>
          </div>

          <div class="form-field">
            <label class="sr-only" for="password">密码</label>
            <LockKeyhole class="field-icon" aria-hidden="true" />
            <Input
              id="password"
              v-model="form.password"
              class="login-input password-input"
              :type="showPassword ? 'text' : 'password'"
              autocomplete="current-password"
              placeholder="请输入密码"
              :aria-invalid="Boolean(errors.password)"
              :aria-describedby="errors.password ? 'password-error' : undefined"
              @input="clearFieldError('password')"
            />
            <button
              class="password-toggle"
              type="button"
              :aria-label="showPassword ? '隐藏密码' : '显示密码'"
              :aria-pressed="showPassword"
              @click="showPassword = !showPassword"
            >
              <EyeOff v-if="showPassword" aria-hidden="true" />
              <Eye v-else aria-hidden="true" />
            </button>
            <p v-if="errors.password" id="password-error" class="field-error" role="alert">{{ errors.password }}</p>
          </div>

          <div class="form-options">
            <label class="remember-option">
              <input v-model="form.remember" type="checkbox" />
              <span>记住我</span>
            </label>
            <RouterLink to="/forgot-password">忘记密码？</RouterLink>
          </div>

          <Button class="login-button" type="submit" :disabled="pending">{{ pending ? '登录中…' : '登录' }}<ArrowRight aria-hidden="true" /></Button>

          <p class="register-line">
            还没有账号？
            <RouterLink to="/register">立即注册</RouterLink>
          </p>

          <p v-if="notice" class="login-notice" role="status" aria-live="polite">{{ notice }}</p>
        </form>
      </section>
    </div>
  </main>
</template>

<style scoped>
.role-tabs{display:flex;gap:.5rem;padding:.3rem;background:#f6effb;border-radius:1rem}.role-tabs button{flex:1;padding:.65rem;border-radius:.75rem;color:#78558b}.role-tabs button.active{background:white;color:#703992;font-weight:700;box-shadow:0 2px 8px #70438c1a}

.landing-page {
  position: relative;
  min-height: 100vh;
  overflow: hidden;
  background-color: #f8f3ff;
  background-image:
    linear-gradient(90deg, rgb(255 255 255 / 16%), rgb(248 243 255 / 4%) 48%, rgb(113 59 136 / 4%)),
    url('/brand/campus-background.png');
  background-position: center;
  background-size: cover;
}

.landing-header {
  position: relative;
  z-index: 5;
  display: flex;
  align-items: center;
  gap: 24px;
  width: min(calc(100% - 6rem), 102rem);
  height: 116px;
  margin-inline: auto;
}

.landing-header p {
  margin: 0;
  color: var(--muted-text);
  font-size: 1.15rem;
  letter-spacing: 0.04em;
}

.header-divider {
  width: 1px;
  height: 30px;
  background: #cdb9da;
}

.landing-grid {
  position: relative;
  z-index: 2;
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1fr) minmax(350px, 1fr);
  align-items: center;
  gap: clamp(18px, 2.2vw, 42px);
  width: min(calc(100% - 6rem), 102rem);
  min-height: calc(100vh - 116px);
  margin-inline: auto;
  padding-bottom: 52px;
}

.brand-story {
  align-self: center;
  padding-bottom: 42px;
}

.headline-wrap {
  position: relative;
  width: max-content;
  max-width: 100%;
}

.headline-wrap .login-slogan {
  position: relative;
  z-index: 1;
  margin: 0;
  color: var(--brand);
  font-family: var(--font-display);
  font-size: clamp(2.75rem, 3.65vw, 4.75rem);
  line-height: 1.13;
  font-weight: 800;
  letter-spacing: -0.055em;
  text-wrap: nowrap;
}

.headline-stroke {
  position: absolute;
  right: 7%;
  bottom: -13px;
  width: 55%;
  height: 10px;
  border-radius: 999px;
  background: var(--gold);
  transform: rotate(-1.4deg);
  opacity: 0.88;
}

.headline-sparkle {
  position: absolute;
  top: -24px;
  right: -22px;
  width: 46px;
  height: 46px;
  color: var(--gold);
  transform: rotate(8deg);
}

.brand-summary {
  margin: 34px 0 0;
  color: var(--muted-text);
  font-size: clamp(0.9rem, 1vw, 1.08rem);
  line-height: 1.75;
}

.feature-list {
  display: grid;
  gap: 16px;
  max-width: 350px;
  margin: 42px 0 0;
  padding: 0;
  list-style: none;
}

.feature-list li {
  display: flex;
  align-items: center;
  gap: 14px;
  min-height: 56px;
  padding: 7px 22px 7px 8px;
  color: #4b2c5d;
  border: 1px solid rgb(255 255 255 / 80%);
  border-radius: 999px;
  background: rgb(255 255 255 / 70%);
  box-shadow: 0 10px 32px rgb(113 59 136 / 7%);
  font-size: 1rem;
  font-weight: 700;
  backdrop-filter: blur(12px);
}

.feature-icon {
  display: grid;
  width: 42px;
  height: 42px;
  flex: none;
  place-items: center;
  color: var(--primary);
  border-radius: 50%;
  background: white;
}

.feature-icon :deep(svg) { width: 22px; height: 22px; }

.character-stage {
  position: relative;
  align-self: end;
  height: min(78vh, 810px);
  min-height: 570px;
}

.character-halo {
  position: absolute;
  inset: 18% 2% 4% 2%;
  border-radius: 48% 52% 46% 54%;
  background: radial-gradient(circle at 50% 44%, rgb(255 255 255 / 90%), rgb(245 217 237 / 40%) 45%, transparent 72%);
  filter: blur(2px);
}

.character-image {
  position: absolute;
  z-index: 2;
  right: 50%;
  bottom: -11%;
  width: min(52vw, 780px);
  max-width: none;
  height: 118%;
  object-fit: contain;
  object-position: center bottom;
  transform: translateX(50%);
  filter: drop-shadow(0 20px 24px rgb(80 42 91 / 14%));
}

.brand-bubble {
  position: absolute;
  z-index: 3;
  top: 6%;
  right: -8%;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 13px 20px;
  color: var(--brand);
  border: 3px solid #d6a2dc;
  border-radius: 999px;
  background: rgb(255 255 255 / 88%);
  box-shadow: 0 13px 30px rgb(113 59 136 / 12%);
  font-family: var(--font-display);
  font-size: 1.12rem;
  font-weight: 800;
  transform: rotate(2deg);
}

.brand-bubble::after {
  position: absolute;
  bottom: -13px;
  left: 30%;
  width: 20px;
  height: 20px;
  content: "";
  border-right: 3px solid #d6a2dc;
  border-bottom: 3px solid #d6a2dc;
  background: white;
  transform: rotate(45deg);
}

.brand-bubble svg { width: 28px; height: 28px; }

.sparkle {
  position: absolute;
  z-index: 4;
  color: var(--gold);
  line-height: 1;
  text-shadow: 0 0 18px rgb(255 200 92 / 70%);
}

.sparkle-one { top: 31%; left: 2%; font-size: 2.25rem; }
.sparkle-two { top: 37%; right: 2%; font-size: 1.25rem; }

.login-panel {
  position: relative;
  align-self: center;
  width: min(100%, 480px);
  margin-left: auto;
  padding: clamp(34px, 3vw, 54px);
  border: 1px solid rgb(255 255 255 / 82%);
  border-radius: 30px;
  background: rgb(255 255 255 / 88%);
  box-shadow: 0 28px 80px rgb(95 48 119 / 16%);
  backdrop-filter: blur(22px);
}

.login-heading { text-align: center; }

.login-heading h1 {
  margin: 0;
  color: var(--brand);
  font-family: var(--font-display);
  font-size: clamp(1.7rem, 2vw, 2.2rem);
  font-weight: 800;
  letter-spacing: -0.035em;
}

.title-underline {
  display: block;
  width: 44%;
  height: 7px;
  margin: 10px auto 14px;
  border-radius: 999px;
  background: var(--gold);
  transform: rotate(-2deg);
}

.login-heading p {
  margin: 0;
  color: var(--muted-text);
  font-size: 0.98rem;
}

.login-form {
  display: grid;
  gap: 23px;
  margin-top: 36px;
}

.form-field { position: relative; }

.field-icon {
  position: absolute;
  z-index: 2;
  top: 17px;
  left: 18px;
  width: 22px;
  height: 22px;
  color: var(--brand);
}

.login-input {
  height: 58px;
  padding-right: 18px;
  padding-left: 54px;
  color: var(--text);
  border: 1.5px solid #cdb7db;
  border-radius: 18px;
  background: rgb(255 255 255 / 72%);
  box-shadow: inset 0 1px 0 rgb(113 59 136 / 4%);
  font-size: 1rem;
}

.login-input::placeholder { color: #8f8098; }
.login-input:focus-visible { border-color: var(--primary); box-shadow: 0 0 0 4px rgb(146 83 173 / 13%); }
.password-input { padding-right: 54px; }

.password-toggle {
  position: absolute;
  z-index: 3;
  top: 8px;
  right: 8px;
  display: grid;
  width: 42px;
  height: 42px;
  padding: 0;
  color: var(--brand);
  border: 0;
  border-radius: 12px;
  background: transparent;
  place-items: center;
  cursor: pointer;
}

.password-toggle:hover { background: var(--accent); }
.password-toggle svg { width: 21px; height: 21px; }

.field-error {
  margin: 7px 4px 0;
  color: var(--destructive);
  font-size: 0.82rem;
  font-weight: 600;
}

.form-options {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: -3px;
  color: var(--muted-text);
  font-size: 0.92rem;
}

.form-options a, .register-line a {
  color: var(--primary);
  font-weight: 700;
  text-decoration: none;
}

.form-options a:hover, .register-line a:hover { text-decoration: underline; text-underline-offset: 4px; }

.remember-option {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  cursor: pointer;
}

.remember-option input {
  width: 20px;
  height: 20px;
  margin: 0;
  accent-color: var(--primary);
}

.login-button {
  width: 100%;
  height: 58px;
  border-radius: 18px;
  background: linear-gradient(135deg, #a25bc0, #8243a3);
  box-shadow: 0 16px 30px rgb(146 83 173 / 28%);
  font-size: 1.08rem;
  letter-spacing: 0.18em;
}

.login-button:hover { background: linear-gradient(135deg, #9253ad, #713b88); }

.register-line {
  margin: 2px 0 0;
  color: var(--muted-text);
  text-align: center;
  font-size: 0.92rem;
}

.login-notice {
  margin: -2px 0 0;
  padding: 12px 14px;
  color: #5e3471;
  border: 1px solid #dfc8ec;
  border-radius: 12px;
  background: #f7edf9;
  font-size: 0.82rem;
  line-height: 1.6;
}

@media (max-width: 1280px) {
  .landing-header, .landing-grid { width: calc(100% - 3rem); }
  .landing-grid { grid-template-columns: minmax(0, 0.85fr) minmax(0, 0.7fr) minmax(340px, 1fr); gap: 16px; }
  .headline-wrap .login-slogan { font-size: 2.8rem; }
  .brand-summary { font-size: 0.88rem; }
  .character-image { width: 520px; height: 108%; }
  .brand-bubble { top: 10%; right: -2%; padding: 10px 15px; font-size: 1.05rem; }
  .login-panel { padding: 34px; }
}

.login-brand { flex-shrink: 0; border-radius: 12px; }
.back-home { display: inline-flex; align-items: center; gap: 7px; margin-left: auto; flex-shrink: 0; color: var(--brand); font-size: 0.9rem; text-decoration: none; }
.back-home:hover { text-decoration: underline; text-underline-offset: 5px; }
.back-home svg { width: 18px; height: 18px; }
.brand-story, .character-stage, .login-panel { min-width: 0; }
.login-panel { z-index: 4; }
@media (min-width: 1025px) and (max-width: 1280px) {
  .headline-wrap .login-slogan { font-size: clamp(1.9rem, 3vw, 2.8rem); }
  .feature-list li { gap: 8px; padding-right: 10px; font-size: 0.87rem; }
  .brand-bubble { right: -16%; font-size: 0.85rem; padding: 9px 12px; }
  .brand-bubble svg { width: 22px; }
  .login-panel { padding: 28px; }
}
@media (max-width: 1024px) {
  .landing-header { height: 100px; gap: 16px; }
  .landing-header p, .header-divider { display: none; }
  .landing-grid { grid-template-columns: minmax(0, 1fr) minmax(340px, 1fr); min-height: calc(100vh - 100px); gap: 28px; padding-bottom: 40px; }
  .brand-story { padding-bottom: 0; }
  .character-stage { display: none; }
  .headline-wrap .login-slogan { font-size: clamp(2rem, 4.4vw, 2.8rem); }
  .feature-list { margin-top: 30px; }
}
@media (max-width: 640px) {
  .landing-header, .landing-grid { width: calc(100% - 2rem); }
  .landing-header { height: 88px; gap: 8px; }
  .login-brand :deep(.brand-logo--large) { width: 218px; height: 50px; }
  .login-brand :deep(.brand-logo--large img) { width: 250px; top: -1px; left: -19px; }
  .back-home { font-size: 0.8rem; gap: 3px; }
  .back-home svg { width: 15px; }
  .landing-grid { display: block; min-height: calc(100vh - 88px); padding-top: 12px; }
  .brand-story { display: none; }
  .login-panel { width: 100%; max-width: 440px; margin: 0 auto; padding: 30px 22px; border-radius: 24px; }
  .login-heading h1 { font-size: 1.65rem; }
  .login-form { margin-top: 28px; gap: 22px; }
  .login-input { font-size: 0.9rem; }
}
</style>
