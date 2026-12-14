<script setup lang="ts">
import { onMounted } from 'vue'
import { RouterLink } from 'vue-router'
import { Mail } from '@lucide/vue'
import { useEmailReminderStore } from '@/stores/emailReminder'

const reminder = useEmailReminderStore()
onMounted(() => { void reminder.refresh() })
</script>

<template>
  <div v-if="reminder.needsVerification || reminder.error" class="page-shell recovery-status-wrap">
    <section class="recovery-status" aria-labelledby="email-recovery-heading">
      <Mail class="status-icon" :size="24" aria-hidden="true" />
      <div class="status-copy">
        <h2 id="email-recovery-heading">{{ reminder.error ? '邮箱状态暂未读取' : reminder.status?.email ? '邮箱待验证' : '尚未绑定找回密码邮箱' }}</h2>
        <p v-if="reminder.error" role="status">{{ reminder.error }}</p>
        <p v-else>{{ reminder.status?.email ? '完成邮箱验证后，忘记密码时即可通过邮件找回。' : '手机号登录可以继续使用。建议绑定并验证常用邮箱，方便忘记密码时找回账号。' }}</p>
      </div>
      <button v-if="reminder.error" type="button" :disabled="reminder.loading" @click="reminder.refresh">{{ reminder.loading ? '正在读取…' : '重试' }}</button>
      <RouterLink v-else to="/account/security">{{ reminder.status?.email ? '去验证邮箱' : '去绑定邮箱' }}</RouterLink>
    </section>
  </div>
</template>

<style scoped>
.recovery-status-wrap{padding-top:20px}.recovery-status{display:flex;align-items:center;gap:16px;padding:20px 24px;border:1px solid #dcc5ed;border-radius:18px;background:#fcf9ff;color:#603c7c}.status-icon{flex-shrink:0;color:#9560bf}.status-copy{flex:1;min-width:0}.status-copy h2{font-size:1rem;font-weight:700}.status-copy p{font-size:1rem;line-height:1.8;color:#7c668c;margin-top:4px}.recovery-status a,.recovery-status button{flex-shrink:0;border:1px solid #ccb0e1;border-radius:12px;background:white;color:#8050a5;font-size:1rem;font-weight:600;padding:10px 16px}.recovery-status button:disabled{opacity:.6}.recovery-status :is(a,button):focus-visible{outline:3px solid #bb91df;outline-offset:3px}@media(max-width:600px){.recovery-status{align-items:flex-start;flex-wrap:wrap;padding:18px;gap:12px}.status-copy{flex-basis:calc(100% - 40px)}.recovery-status a,.recovery-status button{margin-left:36px}}
</style>
