<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { accountApi, type EmailCodeDispatch } from '@/api/modules/operations'
import { useEmailCodeCooldown } from '@/composables/useEmailCodeCooldown'
import { logout } from '@/stores/auth'
const route = useRoute()
const retiredEmailLink = computed(() => route.name === 'verify-email')
const email = ref(''), code = ref(''), password = ref(''), confirm = ref(''), sentTo = ref(''), error = ref(''), notice = ref('')
const busy = ref(false), done = ref(false), ready = ref(false), checking = ref(true)
const normalizedEmail = computed(() => email.value.trim().toLowerCase())
const cooldown = useEmailCodeCooldown()
watch(normalizedEmail, () => { sentTo.value = ''; code.value = ''; notice.value = '' })
onMounted(async () => {
  // Retired links never redeem an old token or retain it in the address bar.
  if (location.hash) history.replaceState(history.state, '', location.pathname + location.search)
  if (retiredEmailLink.value) { checking.value = false; return }
  try { ready.value = (await accountApi<{ready:boolean}>('account/mail-status')).ready; if (!ready.value) error.value = '邮件服务尚未就绪，请稍后再试或联系管理员。' } catch (e) { error.value = (e as Error).message } finally { checking.value = false }
})
async function send() {
  busy.value = true; error.value = ''; notice.value = ''
  try {
    const result = await accountApi<EmailCodeDispatch>('account/forgot-password', { email: normalizedEmail.value })
    sentTo.value = normalizedEmail.value; code.value = ''; notice.value = result.notice; cooldown.start(result.resendAfter)
  } catch (e) { error.value = (e as Error).message } finally { busy.value = false }
}
async function submit() {
  error.value = ''; notice.value = ''
  if (password.value !== confirm.value) { error.value = '两次输入的密码不一致。'; return }
  busy.value = true
  try {
    await accountApi('account/reset-password', { email: sentTo.value, code: code.value, password: password.value })
    logout(); done.value = true; code.value = ''; password.value = ''; confirm.value = ''
    notice.value = '密码已重置，旧登录已失效。请使用新密码登录。'
  } catch (e) { error.value = (e as Error).message } finally { busy.value = false }
}
</script>
<template>
  <section class="account-card w-full max-w-lg">
    <p class="text-sm font-semibold text-primary">账号安全</p><h1>{{ retiredEmailLink ? '邮箱验证方式已更新' : '找回密码' }}</h1>
    <template v-if="retiredEmailLink"><p class="muted">邮箱验证已改为六位数字验证码，请前往账号安全重新发送验证码，并回到网页填写。</p><div class="links"><RouterLink to="/account/security">前往账号安全</RouterLink><RouterLink to="/login">返回登录</RouterLink></div></template>
    <template v-else>
      <p class="muted">输入账号绑定的邮箱，在邮件中查看六位验证码，再回到本页设置新密码，无需点击邮件链接。</p>
      <p v-if="checking" role="status">正在检查邮件服务…</p>
      <p v-if="error" class="error" role="alert">{{ error }}</p><p v-if="notice" class="notice" role="status">{{ notice }}</p>
      <template v-if="!done && ready">
        <form @submit.prevent="send"><label>账号邮箱<input v-model="email" type="email" autocomplete="email" maxlength="120" :disabled="busy" required /></label><button class="secondary" :disabled="busy || cooldown.remaining.value > 0">{{ busy ? '正在处理…' : cooldown.remaining.value > 0 ? `${cooldown.remaining.value}秒后可重发` : sentTo ? '重新发送验证码' : '发送验证码' }}</button></form>
        <form v-if="sentTo" @submit.prevent="submit"><p class="muted">验证码10分钟有效，最多可输错5次。重发后请使用最新验证码。</p><label>邮箱验证码<input v-model.trim="code" type="text" inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]{6}" minlength="6" maxlength="6" placeholder="请输入六位数字" required /></label><label>新密码<input v-model="password" type="password" autocomplete="new-password" minlength="8" maxlength="72" required /></label><label>确认新密码<input v-model="confirm" type="password" autocomplete="new-password" minlength="8" maxlength="72" required /></label><p class="muted">密码为8–72位，至少包含字母、数字、符号中的两类。</p><button class="primary" :disabled="busy">{{ busy ? '正在处理…' : '验证并重置密码' }}</button></form>
      </template>
      <div class="links"><RouterLink to="/login">返回登录</RouterLink></div>
    </template>
  </section>
</template>
<style scoped src="@/styles/account.css"></style>
