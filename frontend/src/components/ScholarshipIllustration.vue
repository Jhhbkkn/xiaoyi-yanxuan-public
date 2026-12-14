<script setup lang="ts">
import { useId } from 'vue'
defineProps<{kind:'grant'|'trophy'|'gold'|'silver'}>()
const id=useId()
</script>
<template>
  <svg class="scholarship-illustration" viewBox="0 0 128 128" aria-hidden="true">
    <defs>
      <linearGradient :id="`${id}-purple`" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#c5a2ef"/><stop offset=".5" stop-color="#9b65d7"/><stop offset="1" stop-color="#6637a9"/></linearGradient>
      <linearGradient :id="`${id}-gold`" x1="0" y1="0" x2=".9" y2="1"><stop stop-color="#fff2b5"/><stop offset=".45" stop-color="#ffcd59"/><stop offset="1" stop-color="#e99b29"/></linearGradient>
      <linearGradient :id="`${id}-silver`" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#fff"/><stop offset=".5" stop-color="#e2dbed"/><stop offset="1" stop-color="#a99cbc"/></linearGradient>
    </defs>
    <ellipse cx="65" cy="107" rx="36" ry="5" fill="#c4a6e2" opacity=".18"/>
    <g v-if="kind==='grant'">
      <rect x="48" y="81" width="49" height="15" rx="4" fill="#ad82d6"/><path d="M53 84h40v8H53z" fill="#faf4ff"/><rect x="45" y="70" width="48" height="14" rx="4" fill="#d4b3ee"/><path d="M50 73h39v7H50z" fill="#fff6e6"/>
      <g v-for="i in [0,1,2]" :key="i" :transform="`translate(0 ${-i*7})`"><path d="M23 91v7c0 4 24 4 24 0v-7" :fill="`url(#${id}-gold)`"/><ellipse cx="35" cy="91" rx="12" ry="4" fill="#ffe197" stroke="#efba4f"/></g>
      <path d="M44 52v15c0 11 38 11 38 0V52" :fill="`url(#${id}-purple)`"/><path d="M28 45l36-16 37 16-37 17z" :fill="`url(#${id}-purple)`" stroke="#d7baf1" stroke-width="1.5"/><path d="M66 45l24 7v20" fill="none" stroke="#f8c256" stroke-width="3" stroke-linecap="round"/><path d="M87 71h6l2 11H85z" fill="#ffcc66"/><circle cx="64" cy="45" r="3" fill="#d7b5f3"/>
    </g>
    <g v-else-if="kind==='trophy'">
      <path d="M42 34H28v16c0 17 12 26 24 22M86 34h14v16c0 17-12 26-24 22" fill="none" stroke="#f5b547" stroke-width="7"/><path d="M43 33H30v16c0 12 8 20 18 20M85 33h13v16c0 12-8 20-18 20" fill="none" stroke="#ffe7a2" stroke-width="2"/>
      <path d="M42 26h44v27c0 16-10 26-22 26S42 69 42 53z" :fill="`url(#${id}-gold)`" stroke="#f3bf58" stroke-width="2"/><path d="M49 30h8v29c0 6 1 10 4 14-8-2-12-9-12-20z" fill="#fff5c3" opacity=".5"/><rect x="59" y="77" width="10" height="18" rx="3" :fill="`url(#${id}-gold)`"/><rect x="46" y="94" width="36" height="8" rx="3" fill="#ad7cd5"/><rect x="41" y="100" width="46" height="7" rx="2" fill="#8150b0"/>
      <path d="M64 39l4 8 9 1-7 6 2 9-8-5-8 5 2-9-7-6 9-1z" fill="#fff1b3" stroke="#e7aa39" stroke-width="1.2"/>
    </g>
    <g v-else>
      <path d="M35 21h19l21 44-18 8z" :fill="`url(#${id}-purple)`"/><path d="M74 21h19L72 72l-19-8z" :fill="`url(#${id}-purple)`"/><path d="M43 23l20 42M82 23L64 65" fill="none" stroke="#d9bdf4" stroke-width="4" opacity=".65"/>
      <g :fill="kind==='gold'?'#e7bd68':'#c6bcd4'" opacity=".8"><ellipse cx="26" cy="82" rx="3.5" ry="8" transform="rotate(-25 26 82)"/><ellipse cx="31" cy="94" rx="3.5" ry="8" transform="rotate(-45 31 94)"/><ellipse cx="40" cy="103" rx="3.5" ry="8" transform="rotate(-65 40 103)"/><ellipse cx="102" cy="82" rx="3.5" ry="8" transform="rotate(25 102 82)"/><ellipse cx="97" cy="94" rx="3.5" ry="8" transform="rotate(45 97 94)"/><ellipse cx="88" cy="103" rx="3.5" ry="8" transform="rotate(65 88 103)"/></g>
      <circle cx="65" cy="78" r="29" :fill="`url(#${id}-${kind==='gold'?'gold':'silver'})`" :stroke="kind==='gold'?'#e9b34e':'#b6a9c8'" stroke-width="2"/><circle cx="65" cy="78" r="23" fill="none" :stroke="kind==='gold'?'#fff0b6':'#f7f3fc'" stroke-width="3"/><text x="65" y="91" text-anchor="middle" font-size="37" font-weight="800" font-family="system-ui,sans-serif" :fill="kind==='gold'?'#d59330':'#a99bbb'">{{ kind==='gold'?'1':'2' }}</text><text x="64" y="89" text-anchor="middle" font-size="37" font-weight="800" font-family="system-ui,sans-serif" :fill="kind==='gold'?'#fff0b3':'#fff'">{{ kind==='gold'?'1':'2' }}</text>
    </g>
  </svg>
</template>
<style scoped>.scholarship-illustration{display:block;width:100%;height:100%;filter:drop-shadow(0 4px 4px #7b4da414)}</style>
