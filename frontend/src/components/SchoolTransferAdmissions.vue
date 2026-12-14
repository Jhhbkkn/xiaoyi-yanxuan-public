<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ArrowRightLeft } from '@lucide/vue'
import { getSchoolSupplement, type PreviewSchool, type SchoolSupplement } from '@/api/preview'
import TransferAdmissionRecords from '@/components/TransferAdmissionRecords.vue'
const props = defineProps<{ school: PreviewSchool }>()
const data = ref<SchoolSupplement | null>(null)
const loading = ref(true)
const error = ref('')
let request = 0
async function load() {
  const current = ++request
  loading.value = true; error.value = ''; data.value = null
  try {
    const result = await getSchoolSupplement(props.school.name)
    if (current === request) data.value = result
  } catch { if (current === request) error.value = '调剂录取信息加载失败，请重试。' }
  finally { if (current === request) loading.value = false }
}
watch(() => props.school.name, load, { immediate: true })
const records = computed(() => data.value?.transfers ?? [])
</script>
<template>
  <article class="school-transfers" aria-label="院校调剂录取">
    <header><ArrowRightLeft :size="23" /><div><h2>调剂录取</h2><p>{{ school.name }}</p></div></header>
    <p v-if="loading" class="caption" role="status">正在加载调剂录取信息…</p>
    <div v-else-if="error" class="caption" role="alert"><p>{{ error }}</p><button type="button" @click="load">重新加载</button></div>
    <TransferAdmissionRecords v-else :records="records" />
  </article>
</template>
<style scoped>
.school-transfers{min-width:0;padding:1.5rem;background:#fff;border:1px solid #e9dff2;border-radius:1.2rem;color:#594568}.school-transfers header{display:flex;gap:.7rem;align-items:center;margin-bottom:1.3rem}.school-transfers header>svg{color:#9b61c8;flex-shrink:0}.school-transfers h2{font-size:1.4rem;font-weight:750;color:#50296d}.school-transfers header p,.caption{color:#85728e;font-size:.875rem;line-height:1.8}.school-transfers button{margin-top:.6rem;padding:.5rem 1rem;border-radius:.5rem;background:#f2e7fa;color:#75409c}.school-transfers button:focus-visible{outline:2px solid #9969be;outline-offset:3px}@media(max-width:600px){.school-transfers{padding:1rem}}
</style>
