<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Mail } from '@lucide/vue'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { useEmailReminderStore } from '@/stores/emailReminder'

const reminder = useEmailReminderStore()
const route = useRoute()
const router = useRouter()
const hasEmail = computed(() => !!reminder.status?.email)
const open = computed({
  get: () => reminder.shouldPrompt && route.meta.section === 'public' && route.name !== 'account-security',
  set: (value: boolean) => { if (!value) reminder.dismiss() },
})
function bindEmail() {
  reminder.dismiss()
  void router.push('/account/security')
}
</script>

<template>
  <Dialog v-model:open="open">
    <DialogContent class="email-reminder" :show-close-button="false">
      <span class="mail-icon"><Mail :size="28" aria-hidden="true" /></span>
      <DialogTitle class="reminder-title">{{ hasEmail ? '验证邮箱，方便找回密码' : '绑定邮箱，方便找回密码' }}</DialogTitle>
      <DialogDescription class="reminder-description">
        {{ hasEmail ? '你填写的邮箱还未完成验证。验证后，忘记密码时就能通过邮件找回账号。' : '为账号绑定一个常用邮箱，忘记密码时就能通过邮件找回账号。' }}
        你也可以稍后在个人中心的「账号安全」中完成，继续正常使用小怡研选。
      </DialogDescription>
      <p v-if="reminder.status && !reminder.status.mailReady" class="service-note">邮件服务暂不可用，可以稍后再完成验证。</p>
      <div class="reminder-actions">
        <button class="later" type="button" @click="reminder.dismiss">稍后绑定</button>
        <button class="bind" type="button" @click="bindEmail">{{ hasEmail ? '去验证邮箱' : '去绑定邮箱' }}</button>
      </div>
    </DialogContent>
  </Dialog>
</template>

<style scoped>
:global(.email-reminder){width:min(460px,calc(100vw - 2rem));border:1px solid #e5d7f0;border-radius:24px;background:#fff;padding:28px;color:#503265;gap:16px;max-height:90dvh;overflow-y:auto}
.mail-icon{display:grid;place-items:center;width:56px;height:56px;border-radius:18px;background:#f3eafa;color:#8851b6}
.reminder-title{font-size:1.375rem;font-weight:750;line-height:1.5}.reminder-description{font-size:1rem;color:#766283;line-height:1.85}.service-note{font-size:.875rem;line-height:1.7;color:#766283}.reminder-actions{display:flex;justify-content:flex-end;flex-wrap:wrap;gap:12px;margin-top:8px}.reminder-actions button{padding:11px 18px;border-radius:12px;font-size:1rem;font-weight:600}.later{border:1px solid #ddd0e9;color:#75548f;background:#fff}.bind{background:#8651b5;color:#fff}.reminder-actions button:focus-visible{outline:3px solid #bb91df;outline-offset:3px}@media(max-width:420px){.reminder-actions button{flex:1}.reminder-actions{gap:10px}:global(.email-reminder){padding:24px}}
</style>
