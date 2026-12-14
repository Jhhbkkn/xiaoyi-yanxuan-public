<script setup lang="ts">
import { BookOpen } from '@lucide/vue'
import type { PreviewMajor } from '@/api/preview'
defineProps<{ major: PreviewMajor }>()
</script>
<template>
  <section v-if="major.subject || major.subjectName || major.subjectPending" class="subject-reference" aria-label="专业课科目参考">
    <h3><BookOpen :size="20" />专业课科目参考</h3>
    <p class="subject-name">{{ [major.subject, major.subjectName].filter(Boolean).join(' ') || '科目待核对' }}<span v-if="major.subjectYear">{{ major.subjectYear }} 年</span></p>
    <p v-if="major.subjectPending" class="basis">科目代码或适用范围待核对，请查看院校当年公告。</p>
  </section>
</template>
<style scoped>
.subject-reference{margin-top:1.2rem;padding:1.1rem;border:1px solid #ebdff5;border-radius:.85rem;background:#faf6fe;color:#5c3375}.subject-reference h3{display:flex;align-items:center;gap:.5rem;font-weight:700}.subject-reference svg{color:#a369ce}.subject-name{font-size:1.15rem;font-weight:700;line-height:1.7;margin-top:.6rem;overflow-wrap:anywhere}.subject-name span{margin-left:.75rem;font-size:.875rem;font-weight:400;color:#866b98}.basis{font-size:.875rem;line-height:1.8;margin-top:.4rem;overflow-wrap:anywhere}
</style>
