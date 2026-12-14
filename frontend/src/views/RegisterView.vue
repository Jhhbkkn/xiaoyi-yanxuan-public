<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter, RouterLink } from 'vue-router'
import { authRequest } from '@/stores/auth'
import BrandMark from '@/components/BrandMark.vue'
import { ArrowLeft, Building2, ChartNoAxesCombined, Target, Eye, EyeOff, Sparkles, Send } from '@lucide/vue'
const identity = ref(''), password = ref(''), confirm = ref(''), message = ref('')
const pending = ref(false), show = ref(false)
const router = useRouter()
const checks = computed(() => [
  { text: '8–72 个字符，密码不能和账号相同', valid: password.value.length >= 8 && password.value.length <= 72 && password.value.toLowerCase() !== identity.value.trim().toLowerCase() },
  { text: '只包含字母、数字或标点符号，不含空格', valid: /^[!-~]+$/.test(password.value) },
  { text: '字母、数字、标点至少包含两类', valid: [/[A-Za-z]/, /[0-9]/, /[^A-Za-z0-9]/].filter(r => r.test(password.value)).length >= 2 },
])
async function submit() {
  message.value = ''
  if (!identity.value.trim()) { message.value = '请输入手机号或邮箱'; return }
  if (!checks.value.every(c => c.valid)) { message.value = '请按提示设置密码'; return }
  if (password.value !== confirm.value) { message.value = '两次输入的密码不一致'; return }
  pending.value = true
  try { await authRequest('register', { identity: identity.value.trim(), password: password.value }); await router.push({ name: 'login', query: { registered: '1' } }) }
  catch (error) { message.value = error instanceof Error ? error.message : '注册失败，请重试' }
  finally { pending.value = false }
}
</script>
<template>
  <a class="skip-link" href="#register-panel">跳到注册表单</a>
  <main id="app-main" class="register-page" tabindex="-1">
    <header class="register-header">
      <RouterLink to="/" class="brand-link" aria-label="小怡研选首页"><BrandMark /></RouterLink>
      <RouterLink class="back-home" to="/"><ArrowLeft :size="18" />返回首页</RouterLink>
    </header>
    <div class="register-layout">
      <section class="welcome" aria-label="小怡研选介绍">
        <img class="character" src="/brand/register-xiaoyi.png" alt="" />
        <div class="welcome-content">
          <div class="headline"><h1>和小怡一起，<br />开启你的<span>择校之旅</span>！</h1><Sparkles class="sparkles" aria-hidden="true" /></div>
          <div class="feature-list">
            <div class="feature"><span class="feature-icon"><Building2 :size="29" /></span><div><strong>院校数据查询</strong><small>快速了解院校与招生信息</small></div></div>
            <div class="feature"><span class="feature-icon"><ChartNoAxesCombined :size="29" /></span><div><strong>专业对比分析</strong><small>对比专业方向与历年数据</small></div></div>
            <div class="feature"><span class="feature-icon"><Target :size="29" /></span><div><strong>个性化择校建议</strong><small>让备考规划更清晰</small></div></div>
          </div>
          <p class="quote">「每一次认真选择，<br />　都让梦想更近一点。」<Send :size="30" aria-hidden="true" /></p>
        </div>
      </section>
      <section id="register-panel" class="register" aria-labelledby="register-title">
        <h2 id="register-title">创建小怡研选账号</h2>
        <p class="subtitle">注册后登录，开启你的择校计划</p>
        <form @submit.prevent="submit" novalidate>
          <label for="register-identity">手机号或邮箱</label>
          <input id="register-identity" v-model="identity" autocomplete="username" placeholder="请输入手机号或邮箱" />
          <label for="register-password">设置密码</label>
          <span class="password-wrap"><input id="register-password" v-model="password" :type="show ? 'text' : 'password'" autocomplete="new-password" placeholder="设置登录密码" /><button type="button" :aria-label="show ? '隐藏密码' : '显示密码'" :aria-pressed="show" @click="show = !show"><EyeOff v-if="show" :size="21" /><Eye v-else :size="21" /></button></span>
          <ul class="rules" aria-label="密码要求"><li v-for="check in checks" :key="check.text" :class="{ valid: check.valid }"><span>{{ check.valid ? '✓' : '○' }}</span> {{ check.text }}</li></ul>
          <label for="register-confirm">确认密码</label>
          <input id="register-confirm" v-model="confirm" :type="show ? 'text' : 'password'" autocomplete="new-password" placeholder="再次输入密码" />
          <p v-if="message" class="error" role="alert">{{ message }}</p>
          <button class="submit" type="submit" :disabled="pending">{{ pending ? '注册中…' : '注册' }}</button>
          <p class="footer">已有账号？<RouterLink to="/login">立即登录</RouterLink></p>
        </form>
      </section>
    </div>
  </main>
</template>
<style scoped>
.register-page{min-height:100vh;overflow:hidden;color:#4f2874;background:#eee3fb url('/brand/register-background.png') center center / cover no-repeat;padding:0 5vw 3rem}
.register-header{max-width:1480px;height:88px;margin:auto;display:flex;align-items:center;justify-content:space-between;gap:1rem}.brand-link{border-radius:8px}.back-home{display:flex;align-items:center;gap:.4rem;color:#57277f;font-weight:700;white-space:nowrap}
.register-layout{max-width:1480px;min-height:calc(100vh - 136px);margin:auto;display:grid;grid-template-columns:minmax(0,1.22fr) minmax(370px,.88fr);gap:3.5vw;align-items:center}
.welcome{align-self:stretch;min-height:660px;position:relative;display:flex;justify-content:flex-end;align-items:center}.character{position:absolute;left:-8%;bottom:-3rem;width:min(69%,520px);height:110%;object-fit:contain;object-position:center bottom;filter:drop-shadow(0 14px 18px #825c9a1f);pointer-events:none}.welcome-content{position:relative;z-index:1;width:56%;align-self:center;padding-bottom:2rem}.headline{position:relative;margin-bottom:2rem}.headline h1{font-family:'Kaiti SC','STKaiti','KaiTi',serif;font-size:clamp(1.8rem,2.7vw,3rem);font-weight:800;line-height:1.35;color:#522276;transform:rotate(-3deg)}.headline h1 span{color:#a344aa}.headline:after{content:'';display:block;margin:.35rem 1rem 0 2rem;border-bottom:4px solid #ffc44c;border-radius:50%;transform:rotate(-4deg)}.sparkles{position:absolute;right:0;top:-.5rem;color:#f4b637;width:30px;height:30px}
.feature-list{display:grid;gap:1rem;margin-left:15%}.feature{display:flex;align-items:center;gap:1rem;padding:.85rem 1.1rem;border-radius:1.35rem;background:rgba(255,255,255,.7);border:1px solid #fff9;box-shadow:0 8px 20px #7f59901c}.feature-icon{display:grid;place-items:center;width:48px;height:48px;flex-shrink:0;color:#a15bc5;background:#f2e5fc;border-radius:1rem}.feature strong,.feature small{display:block}.feature strong{font-size:1.05rem;color:#522777}.feature small{margin-top:.2rem;font-size:.78rem;color:#907ca0}.quote{position:relative;margin:2.2rem 0 0 11%;color:#5c3078;font-family:'Kaiti SC','STKaiti','KaiTi',serif;font-weight:700;font-size:1.15rem;line-height:1.6;transform:rotate(-3deg)}.quote svg{display:inline-block;color:#a05dc4;vertical-align:middle}
.register{width:100%;max-width:540px;justify-self:end;padding:clamp(1.7rem,3vw,2.5rem);background:rgba(255,255,255,.92);border:1px solid #ffffffc9;border-radius:1.5rem;box-shadow:0 16px 45px #69417a1a}.register h2{font-size:clamp(1.55rem,2.2vw,2rem);font-weight:800;color:#4c2372;line-height:1.25}.subtitle{color:#8d7b9d;margin:.45rem 0 1.5rem;font-size:.9rem}.register form{display:grid;gap:.5rem}.register label{font-weight:700;font-size:.92rem;color:#562b76;margin-top:.55rem}.register input{width:100%;height:51px;padding:.8rem 1rem;border:1px solid #decce9;border-radius:.7rem;outline:none;background:#fbf8fd;color:#513663}.register input::placeholder{color:#ab9ab7}.register input:focus{border-color:#a46acc;box-shadow:0 0 0 3px #a46acc21}.password-wrap{position:relative}.password-wrap input{padding-right:3.5rem}.password-wrap button{position:absolute;right:.9rem;top:50%;transform:translateY(-50%);color:#8050a0;padding:.25rem}.rules{font-size:.76rem;line-height:1.8;color:#9381a1;margin:.25rem 0}.rules li span{display:inline-block;width:1rem}.rules .valid{color:#42a36a}.error{color:#b83656;font-size:.84rem;line-height:1.5}.submit{margin-top:.8rem;min-height:52px;border-radius:.7rem;color:white;font-weight:700;font-size:1.05rem;background:linear-gradient(110deg,#be69d5,#8950be);box-shadow:0 5px 15px #9a57bd33}.submit:disabled{opacity:.6}.footer{text-align:center;color:#91809e;font-size:.9rem;margin-top:.6rem}.footer a{color:#8845af;font-weight:700}
@media(max-width:1100px){.register-layout{gap:2rem;grid-template-columns:minmax(0,1fr) minmax(340px,.9fr)}.welcome-content{width:60%}.character{left:-14%;width:67%}.feature-list{margin-left:3%}.feature{gap:.6rem}.headline h1{font-size:clamp(1.6rem,3vw,2.3rem)}}
@media(max-width:760px){.register-page{padding:0 1rem 2.5rem;background-position:32% center}.register-header{height:72px}.register-layout{min-height:auto;display:flex;flex-direction:column;gap:1rem}.welcome{min-height:240px;width:100%;align-self:auto;justify-content:flex-end}.character{left:0;bottom:0;width:43%;height:100%;object-position:center bottom}.welcome-content{width:57%;padding:0}.headline{margin-bottom:0}.headline h1{font-size:clamp(1.4rem,5vw,2rem)}.sparkles{width:23px}.feature-list,.quote{display:none}.register{max-width:520px;justify-self:auto;padding:1.5rem}.subtitle{margin-bottom:1rem}}
@media(max-width:380px){.back-home{font-size:.8rem}.brand-link :deep(.brand-logo--compact){width:180px}.welcome{min-height:200px}.register{padding:1.2rem}.rules{font-size:.72rem}}
</style>
