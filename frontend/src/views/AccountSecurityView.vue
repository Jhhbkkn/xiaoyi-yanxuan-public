<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { accountApi, type EmailCodeDispatch, type SecurityStatus } from '@/api/modules/operations'
import { useEmailCodeCooldown } from '@/composables/useEmailCodeCooldown'
import { auth, logout } from '@/stores/auth'
const state = ref<SecurityStatus>(), email = ref(''), current = ref(''), oldPassword = ref(''), password = ref(''), confirm = ref('')
const code = ref(''), sentTo = ref(''), error = ref(''), notice = ref(''), busy = ref(false), signedOut = ref(false)
const normalizedEmail = computed(() => email.value.trim().toLowerCase())
const cooldown = useEmailCodeCooldown()
watch(normalizedEmail, () => { sentTo.value = ''; code.value = ''; notice.value = '' })
watch(() => auth.user, (user) => { if (!user) { signedOut.value = true; current.value = ''; oldPassword.value = ''; password.value = ''; confirm.value = ''; code.value = ''; sentTo.value = '' } })
onMounted(async () => { try { state.value = await accountApi<SecurityStatus>('account/security'); email.value = state.value.email || '' } catch(e) { error.value = (e as Error).message } })
async function send() {
  error.value = ''; notice.value = ''; busy.value = true
  try {
    const result = await accountApi<EmailCodeDispatch>('account/verify-email', { email: normalizedEmail.value, password: current.value })
    current.value = ''; code.value = ''; sentTo.value = normalizedEmail.value; notice.value = result.notice; cooldown.start(result.resendAfter)
  } catch(e) { error.value = (e as Error).message } finally { busy.value = false }
}
async function verify() {
  error.value = ''; notice.value = ''; busy.value = true
  try { await accountApi('account/confirm-email', { email: sentTo.value, code: code.value }); logout(); signedOut.value = true; code.value = ''; notice.value = '邮箱验证成功！请重新登录，之后可以通过此邮箱找回密码。' } catch(e) { error.value = (e as Error).message } finally { busy.value = false }
}
async function change() {
  error.value = ''; notice.value = ''
  if (password.value !== confirm.value) { error.value = '两次输入的密码不一致。'; return }
  busy.value = true
  try { await accountApi('account/change-password', { oldPassword: oldPassword.value, password: password.value }); logout(); signedOut.value = true; oldPassword.value = ''; password.value = ''; confirm.value = ''; notice.value = '密码已修改，旧登录已失效。请重新登录。' } catch(e) { error.value = (e as Error).message } finally { busy.value = false }
}
</script>
<template>
  <div class="mx-auto max-w-2xl py-10"><div class="account-card">
    <p class="text-sm font-semibold text-primary">保护你的账号</p><h1>账号安全</h1><p class="muted">先验证常用邮箱，忘记密码时就能通过邮件找回。</p>
    <p v-if="error" class="error" role="alert">{{ error }}</p><p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <template v-if="!signedOut && state">
      <section><h2>邮箱绑定与验证</h2><p class="muted">{{ state.email || '尚未绑定邮箱' }} · {{ state.emailVerified ? '已验证' : '待验证' }}</p><p v-if="!state.mailReady" class="error">邮件服务暂不可用，请稍后再试。修改密码仍可使用。</p>
        <form @submit.prevent="send"><label>接收验证码的邮箱<input v-model="email" type="email" autocomplete="email" maxlength="120" :disabled="busy" required /></label><label>当前密码<input v-model="current" type="password" autocomplete="current-password" maxlength="72" :disabled="busy" required /></label><button class="secondary" :disabled="busy || !state.mailReady || cooldown.remaining.value > 0">{{ busy ? '正在处理…' : cooldown.remaining.value > 0 ? `${cooldown.remaining.value}秒后可重发` : sentTo ? '重新发送验证码' : '发送验证码' }}</button></form>
        <form v-if="sentTo" @submit.prevent="verify"><p class="muted">请填写发送至 {{ sentTo }} 的六位验证码，10分钟有效，最多可输错5次。重发时需重新输入当前密码。</p><label>邮箱验证码<input v-model.trim="code" type="text" inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]{6}" minlength="6" maxlength="6" placeholder="请输入六位数字" required /></label><button class="primary" :disabled="busy">{{ busy ? '正在验证…' : '确认验证邮箱' }}</button></form>
      </section>
      <section><h2>修改密码</h2><p class="muted">8–72位，至少包含字母、数字、符号中的两类；修改后所有旧登录都会失效。</p><form @submit.prevent="change"><label>原密码<input v-model="oldPassword" type="password" autocomplete="current-password" maxlength="72" required /></label><label>新密码<input v-model="password" type="password" autocomplete="new-password" minlength="8" maxlength="72" required /></label><label>确认新密码<input v-model="confirm" type="password" autocomplete="new-password" minlength="8" maxlength="72" required /></label><button class="primary" :disabled="busy">修改密码</button></form></section>
    </template><p v-else-if="!error && !signedOut" role="status">正在读取账号信息…</p>
    <div class="links"><RouterLink v-if="signedOut" to="/login">重新登录</RouterLink><RouterLink v-else to="/profile">返回个人中心</RouterLink><RouterLink to="/feedback">问题反馈</RouterLink></div>
  </div></div>
</template>
<style scoped src="@/styles/account.css"></style>
