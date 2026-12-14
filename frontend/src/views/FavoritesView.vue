<script setup lang="ts">
import { ref, onMounted } from 'vue'
import FavoriteStatus from '@/components/FavoriteStatus.vue'
import { Heart } from '@lucide/vue'
import { useFavoritesStore } from '@/stores/favorites'
const favorites = useFavoritesStore()
const tab = ref<'schools' | 'majors'>('schools')
onMounted(() => { void favorites.load() })
</script>
<template>
  <section class="favorites page-shell"><p class="eyebrow">MY FAVORITES</p><h1>我的收藏</h1><p class="intro">院校和专业收藏随当前账号保存，登录后可在不同设备查看。</p>
    <FavoriteStatus />
    <div v-if="favorites.signedIn && favorites.legacyCount" class="legacy-import"><p>此浏览器有 {{ favorites.legacyCount }} 条旧收藏，原记录未区分账号。请确认归属后再导入。</p><details><summary>查看本机旧收藏</summary><ul><li v-for="(label, index) in favorites.legacyLabels" :key="index">{{ label }}</li></ul></details><button type="button" :disabled="favorites.busy || !favorites.loaded" @click="favorites.importLegacy">确认这些是我的收藏，导入当前账号</button></div>
    <button v-if="favorites.signedIn" type="button" :disabled="favorites.busy" @click="favorites.load">刷新账号收藏</button>
    <template v-if="favorites.signedIn && favorites.loaded">
    <div class="tabs"><button type="button" :aria-pressed="tab === 'schools'" @click="tab = 'schools'">收藏的院校（{{ favorites.schools.length }}）</button><button type="button" :aria-pressed="tab === 'majors'" @click="tab = 'majors'">收藏的专业（{{ favorites.majors.length }}）</button></div>
    <template v-if="tab === 'schools'"><div v-if="!favorites.schools.length" class="empty"><Heart :size="30" /><p>还没有收藏院校，先去院校库看看吧。</p><RouterLink to="/schools">浏览院校库 →</RouterLink></div>
    <div v-else class="cards"><article v-for="name in favorites.schools" :key="name" class="card"><span class="badge">收藏院校</span><h2>{{ name }}</h2><div class="actions"><RouterLink :to="{name:'school-detail',params:{id:name}}">查看院校详情 →</RouterLink><RouterLink :to="{ name: 'compare', query: { add: '1', school: name } }">选择专业对比</RouterLink><button type="button" :aria-label="`取消收藏${name}`" :disabled="favorites.busy" @click="favorites.toggle(name)">取消收藏</button></div></article></div>
    </template><template v-else><div v-if="!favorites.majors.length" class="empty"><Heart :size="30" /><p>还没有收藏专业，去院校详情选择感兴趣的专业吧。</p><RouterLink to="/schools">浏览院校库 →</RouterLink></div><div v-else class="cards"><article v-for="major in favorites.majors" :key="`${major.school}-${major.id}`" class="card"><span class="badge">{{ major.school }}</span><h2>{{ major.name }}</h2><p>{{ major.college }} · {{ major.id }}</p><p v-if="major.available === false">原专业资料已更新或移除，可取消收藏后重新选择。</p><div class="actions"><RouterLink v-if="major.available !== false" :to="{ name: 'school-detail', params: { id: major.school }, query: { major: major.id } }">查看专业详情 →</RouterLink><RouterLink v-if="major.available !== false" :to="{ name: 'compare', query: { add: '1', school: major.school, major: major.id } }">加入对比</RouterLink><button type="button" :aria-label="`取消收藏${major.name}`" :disabled="favorites.busy" @click="favorites.toggleMajor(major)">取消收藏</button></div></article></div></template>
    </template>
  </section>
</template>
<style scoped>
.legacy-import{background:#f7f0fc;padding:1rem;border-radius:1rem;margin:1rem 0}.legacy-import button{color:#824ab7;text-decoration:underline}button:disabled{opacity:.5;cursor:wait}.tabs{display:flex;flex-wrap:wrap;gap:.7rem;margin-top:1.5rem}.tabs button{padding:.6rem 1rem;border:1px solid #e3d4ed;border-radius:2rem;font-size:.85rem;color:#795391}.tabs button[aria-pressed=true]{background:#f1e4fc;color:#713a9f;border-color:#bd8ae1}.favorites{min-height:75vh;padding-top:3rem;padding-bottom:5rem;color:#594568}.eyebrow{color:#9564bf;font-size:.8rem;letter-spacing:.12em;font-weight:700}h1{color:#553079;font-size:2.2rem;font-weight:800;margin:.5rem 0}.intro{color:#756782}.cards{display:grid;grid-template-columns:repeat(auto-fit,minmax(230px,1fr));gap:1rem;margin-top:2rem}.card,.empty{background:#fff;border:1px solid #eee4f5;border-radius:1.2rem;padding:1.5rem}.badge{background:#f1e4fc;color:#824ab7;border-radius:2rem;padding:.3rem .7rem;font-size:.8rem}h2{color:#50316d;font-size:1.25rem;font-weight:700;margin:1rem 0}.actions{display:flex;justify-content:space-between;gap:1rem;border-top:1px solid #f0e9f5;padding-top:1rem}.actions a,.empty a{color:#824ab7;font-weight:700}.actions button{color:#887394}.empty{margin-top:2rem;text-align:center;color:#887394}.empty svg{margin:auto;color:#ab80ce}.empty p{margin:1rem 0}
</style>

<style scoped>
.actions{flex-wrap:wrap;font-size:13px;line-height:1.7}
</style>
