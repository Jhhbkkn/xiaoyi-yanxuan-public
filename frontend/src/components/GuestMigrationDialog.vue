<script setup lang="ts">
import { ref } from 'vue'
import { RouterLink } from 'vue-router'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { useGuestMigrationStore } from '@/stores/guestMigration'
import { useComparisonStore } from '@/stores/comparison'
import { useSelectionSchemesStore } from '@/stores/selectionSchemes'
import { useBrowsingStore } from '@/stores/browsing'
const migration = useGuestMigrationStore()
// 实例化三个数据 store，确保登录后各自完成账号加载与已归属数据迁移。
useComparisonStore(); useSelectionSchemesStore(); useBrowsingStore()
const error = ref('')
async function submit() {
  error.value = ''
  if (!migration.categories.some(item => migration.decisions[item.key])) { error.value = '请至少选择一类数据，或选择“暂不导入”。'; return }
  try { await migration.importSelected() } catch { error.value = '迁移未完成，本机数据仍保留，可稍后重试。' }
}
</script>
<template>
  <Dialog :open="migration.open" @update:open="value => { migration.open = value; if (!value) migration.skip() }">
    <DialogContent class="migration-dialog">
      <DialogTitle>把本机数据迁移到账号</DialogTitle>
      <DialogDescription>检测到登录前保存在本浏览器的数据。可以按类别选择是否迁移；未迁移的数据会继续保留在本机。</DialogDescription>
      <div class="migration-list">
        <label v-for="item in migration.categories" :key="item.key">
          <input v-model="migration.decisions[item.key]" type="checkbox" />
          <span><strong>{{ item.label }}</strong><small>本机 {{ item.count }} 项</small></span>
        </label>
      </div>
      <p v-if="migration.notice" class="migration-notice" role="status">{{ migration.notice }}</p>
      <p v-if="error" class="migration-error" role="alert">{{ error }}</p>
      <RouterLink v-if="migration.notice" to="/compare" @click="migration.skip">查看对比历史导入差异</RouterLink>
      <div class="migration-actions">
        <button type="button" :disabled="migration.busy" @click="migration.skip">暂不导入</button>
        <button type="button" class="primary" :disabled="migration.busy" @click="submit">{{ migration.busy ? '正在迁移…' : '导入选中数据' }}</button>
      </div>
      <p class="migration-tip">导入后会逐项回读核对；只有核对一致才会标记为已领取并保留本机原稿及备份。之后仍可从对比页、择校方案和浏览记录页手动迁移。</p>
    </DialogContent>
  </Dialog>
</template>
<style scoped>
.migration-list{display:grid;gap:10px;margin:16px 0}.migration-list label{display:flex;align-items:center;gap:10px;padding:12px 14px;border:1px solid #e8dbf2;border-radius:12px;background:#fcf8ff;color:#5c3a70}.migration-list input{width:18px;height:18px;accent-color:#a264c5}.migration-list span{display:grid;gap:2px}.migration-list strong{font-size:14px}.migration-list small{color:#9479a6;font-size:12px}.migration-notice,.migration-error{font-size:13px;line-height:1.7;margin-top:8px}.migration-error{color:#b83656}.migration-actions{display:flex;justify-content:flex-end;gap:10px;margin-top:14px}.migration-actions button{padding:8px 16px;border-radius:20px;border:1px solid #ddc7ec;color:#8251aa;font-weight:650}.migration-actions button.primary{background:#a264c5;color:#fff;border-color:transparent}.migration-actions button:disabled{opacity:.6}.migration-tip{margin-top:12px;color:#9b86aa;font-size:12px;line-height:1.7}
</style>
