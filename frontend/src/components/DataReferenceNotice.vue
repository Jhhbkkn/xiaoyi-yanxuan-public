<script setup lang="ts">
defineProps<{ message?: string; issues?: { reason: string }[] }>()
</script>

<template>
  <aside class="reference-notice" aria-label="资料核对提示">
    <p>{{ message || '仅供参考，详情请核对官网' }}</p>
    <details v-if="issues?.length">
      <summary>查看待核对事项</summary>
      <ul><li v-for="(issue, index) in issues" :key="index">{{ issue.reason }}</li></ul>
    </details>
  </aside>
</template>

<style scoped>
.reference-notice{margin:.8rem 0;padding:.7rem .9rem;border:1px solid #e8d6b3;border-radius:.65rem;background:#fffaf0;color:#795b2d;font-size:.875rem;line-height:1.7}
.reference-notice p{margin:0}
.reference-notice details{margin-top:.35rem}
.reference-notice summary{cursor:pointer}
.reference-notice ul{margin:.45rem 0 0;padding-left:1.2rem;list-style:disc}
.reference-notice summary:focus-visible{outline:2px solid #99784a;outline-offset:3px}
</style>
