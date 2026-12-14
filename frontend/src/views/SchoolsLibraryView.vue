<script setup lang="ts">
import { Building2, ChevronDown, GraduationCap, Layers3, MapPin, Monitor, Search, ArrowRight, SlidersHorizontal } from '@lucide/vue'
import { computed, onMounted, ref, watch } from 'vue'
import { getSchoolPage, getProvinces, type SchoolSummary } from '@/api/preview'

const visible = ref<SchoolSummary[]>([])
const regionList = ref<string[]>([])
const total = ref(0)
const pages = ref(0)
const pageNumbers = computed(() => {
  const start = Math.max(1, Math.min(page.value - 2, pages.value - 4))
  return Array.from({ length: Math.min(5, pages.value) }, (_, index) => start + index)
})
const keyword = ref('')
const query = ref('')
const region = ref('')
const DEFAULT_SORT = 'majors'
const sort = ref(DEFAULT_SORT)
const category = ref('')
const categoryLabels: Record<string, string> = { '985': '985 高校', '211': '211（非985）', 'double-non': '双非（非985/211）', 'double-first-class': '双一流（第二轮）' }
const categoryLabel = computed(() => categoryLabels[category.value] || '全部院校')
const openMenu = ref<'region' | 'sort' | 'category' | null>(null)
const page = ref(1)
const error = ref(false)
const regionError = ref(false)
const loading = ref(true)
let requestId = 0
async function load() {
  const current = ++requestId
  loading.value = true; error.value = false
  try {
    const result = await getSchoolPage(page.value, query.value, region.value, sort.value, category.value)
    if (current !== requestId) return
    visible.value = result.records; total.value = result.total; pages.value = result.pages
  } catch { if (current === requestId) error.value = true }
  finally { if (current === requestId) loading.value = false }
}
async function loadRegions() {
  regionError.value = false
  try { regionList.value = await getProvinces() } catch { regionError.value = true }
}
function retryLoad() {
  void load()
  if (regionError.value) void loadRegions()
}
watch([page, query, region, sort, category], load)
function search() { query.value = keyword.value.trim(); page.value = 1 }
function resetFilters() { keyword.value = ''; query.value = ''; region.value = ''; sort.value = DEFAULT_SORT; category.value = ''; page.value = 1; openMenu.value = null }
function filterChanged() { page.value = 1 }
function chooseRegion(value: string) { region.value = value; openMenu.value = null; filterChanged() }
function chooseCategory(value: string) { category.value = value; openMenu.value = null; filterChanged() }
function chooseSort(value: string) { sort.value = value; openMenu.value = null; filterChanged() }
function closeOnBlur(event: FocusEvent) { if (!(event.currentTarget as HTMLElement).contains(event.relatedTarget as Node | null)) openMenu.value = null }
onMounted(() => { void load(); void loadRegions() })
</script>

<template>
  <section class="school-page">
    <div class="hero"><div class="hero-inner">
      <div class="eyebrow"><Monitor :size="17" /> 计算机考研择校 · 院校库</div>
      <h1>找到适合你的目标院校</h1>
      <p class="intro">聚焦计算机考研，汇聚院校信息与招生数据，陪你探索更适合的选择。</p>
      <form class="search-bar" @submit.prevent="search"><Search class="search-icon" :size="21" /><input v-model="keyword" aria-label="搜索院校名称" placeholder="输入院校名称，如：清华大学、北京大学、上海交通大学" /><button type="submit"><Search :size="18" />搜索院校</button></form>
    </div></div>
    <div class="content-shell">
      <div class="filter-bar">
        <div class="filter-title"><SlidersHorizontal :size="18" /> 筛选条件</div>
        <div class="filter-wrap" @focusout="closeOnBlur" @keydown.esc="openMenu = null"><button type="button" class="filter-control" aria-label="选择地区" aria-haspopup="true" :aria-expanded="openMenu === 'region'" @click="openMenu = openMenu === 'region' ? null : 'region'"><MapPin :size="19" /><span><small>地区</small><b>{{ region || '全部地区' }}</b></span><ChevronDown :size="15" /></button><div v-if="openMenu === 'region'" class="filter-menu" aria-label="地区选项"><button type="button" :class="{selected: !region}" @click="chooseRegion('')">全部地区</button><button v-for="item in regionList" :key="item" type="button" :class="{selected: region === item}" @click="chooseRegion(item)">{{ item }}</button><button v-if="regionError" type="button" class="retry" @click="loadRegions">地区加载失败，点击重试</button></div></div>
        <div class="filter-wrap" @focusout="closeOnBlur" @keydown.esc="openMenu = null"><button type="button" class="filter-control" aria-label="排序方式" aria-haspopup="true" :aria-expanded="openMenu === 'sort'" @click="openMenu = openMenu === 'sort' ? null : 'sort'"><Layers3 :size="19" /><span><small>排序方式</small><b>{{ sort === 'name' ? '院校名称' : '专业数量' }}</b></span><ChevronDown :size="15" /></button><div v-if="openMenu === 'sort'" class="filter-menu" aria-label="排序选项"><button type="button" :class="{selected: sort === 'name'}" @click="chooseSort('name')">院校名称</button><button type="button" :class="{selected: sort === 'majors'}" @click="chooseSort('majors')">专业数量</button></div></div>
        <div class="filter-wrap" @focusout="closeOnBlur" @keydown.esc="openMenu = null">
          <button type="button" class="filter-control" aria-label="选择院校层次" aria-haspopup="true" :aria-expanded="openMenu === 'category'" @click="openMenu = openMenu === 'category' ? null : 'category'"><GraduationCap :size="19" /><span><small>院校层次</small><b>{{ categoryLabel }}</b></span><ChevronDown :size="15" /></button>
          <div v-if="openMenu === 'category'" class="filter-menu" aria-label="院校层次选项">
            <button type="button" :class="{selected: !category}" @click="chooseCategory('')">全部院校</button>
            <button type="button" :class="{selected: category === '985'}" @click="chooseCategory('985')">985 高校</button>
            <button type="button" :class="{selected: category === '211'}" @click="chooseCategory('211')">211（非985）</button>
            <button type="button" :class="{selected: category === 'double-non'}" @click="chooseCategory('double-non')">双非（非985/211）</button>
            <button type="button" :class="{selected: category === 'double-first-class'}" @click="chooseCategory('double-first-class')">双一流（第二轮）</button>
          </div>
        </div>
        <button class="reset" type="button" @click="resetFilters">重置筛选</button>
        <p class="disclaimer">仅供择校参考，请以院校官方公告为准。</p>
      </div>
      <div class="results-heading"><span><Building2 :size="19" /><template v-if="loading">正在加载院校数据…</template><template v-else-if="error">院校数据暂未加载</template><template v-else>共找到 <strong>{{ total }}</strong> 所院校</template></span><span class="data-caption">院校库</span></div>
      <p v-if="loading" class="state" role="status">正在加载院校数据…</p>
      <p v-else-if="error" class="state" role="alert">院校数据加载失败。 <button class="retry" @click="retryLoad">重试</button></p>
      <div v-else-if="!visible.length" class="state">没有找到符合条件的院校，试试更换关键词或地区。<button class="retry" @click="resetFilters">重置筛选</button></div>
      <div v-else class="school-grid"><article v-for="school in visible" :key="school.name" class="school-card">
        <div class="card-top"><div><h2>{{ school.name }}</h2><div class="school-badges"><span v-if="school.is985" class="badge">985 高校</span><span v-if="school.is211" class="badge">211 高校</span><span v-if="!school.is985 && !school.is211" class="badge">双非</span><span v-if="school.isDoubleFirstClass" class="badge">双一流</span></div></div><div class="card-illustration" aria-hidden="true"><GraduationCap :size="46" :stroke-width="1.1" /></div></div>
        <div class="school-meta"><span><MapPin :size="15" />{{ [school.province, school.city].filter(Boolean).join(' · ') || '地区暂无数据' }}</span><i></i><span><GraduationCap :size="16" />{{ school.collegeCount }} 个学院</span><i></i><span><Layers3 :size="15" />{{ school.majorCount }} 个专业</span></div>
        <div class="card-bottom"><RouterLink class="compare-entry-link" :to="{ name: 'compare', query: { add: '1', school: school.name } }" :aria-label="`选择${school.name}专业加入对比`">加入对比</RouterLink><RouterLink class="detail-link" :to="{ name: 'school-detail', params: { id: school.name } }" :aria-label="`查看${school.name}详情`">查看院校详情 <ArrowRight :size="15" /></RouterLink></div>
      </article></div>
      <nav v-if="pages > 1" class="pagination" aria-label="分页"><button :disabled="page <= 1" @click="page--">上一页</button><button v-for="number in pageNumbers" :key="number" :class="{ current: page === number }" :aria-current="page === number ? 'page' : undefined" @click="page = number">{{ number }}</button><button :disabled="page >= pages" @click="page++">下一页</button><span>共 {{ pages }} 页，{{ total }} 所院校</span></nav>
    </div>
  </section>
</template>

<style scoped>
.school-page{min-height:calc(100vh - 80px);background:#f7f1fd;color:#503568;padding-bottom:3rem}.hero{background-image:linear-gradient(90deg,rgba(247,237,255,.23),rgba(247,237,255,.05)),url('/brand/schools-campus-background.png');background-position:center top;background-size:cover;padding:2.2rem 1.5rem 2.5rem}.hero-inner{max-width:1200px;margin:auto}.eyebrow{display:inline-flex;align-items:center;gap:.5rem;color:#8a54ba;background:rgba(248,235,255,.9);padding:.45rem 1rem;border-radius:2rem;font-weight:700;font-size:.9rem;box-shadow:0 4px 15px #74529716}h1{font-size:clamp(2rem,3.7vw,3.4rem);line-height:1.2;color:#62368b;font-weight:800;margin:.8rem 0 .5rem;letter-spacing:.01em}.intro{color:#67527d;font-size:1rem}.search-bar{margin-top:1.2rem;display:flex;align-items:center;gap:.9rem;padding:.35rem .4rem .35rem 1.2rem;background:rgba(255,255,255,.94);border:1px solid #eadcf4;border-radius:3rem;box-shadow:0 8px 24px #78509818}.search-icon{color:#9060bd;flex-shrink:0}.search-bar input{flex:1;min-width:0;border:0;outline:0;background:transparent;color:#513762}.search-bar input::placeholder{color:#a496b3}.search-bar button{display:flex;align-items:center;justify-content:center;gap:.45rem;background:linear-gradient(135deg,#b47ae0,#8751bd);color:white;border-radius:2rem;padding:.75rem 1.7rem;font-weight:700;white-space:nowrap;box-shadow:0 4px 12px #9860ca3d}.content-shell{max-width:1480px;padding:0 2rem;margin:auto}.filter-bar{display:flex;align-items:center;gap:.8rem;flex-wrap:wrap;background:rgba(255,255,255,.88);border:1px solid #eee2f7;box-shadow:0 8px 25px #71508c12;border-radius:1.1rem;padding:.6rem .8rem;margin-top:-.8rem;position:relative}.filter-title{display:flex;align-items:center;gap:.45rem;color:#6c4a87;font-weight:700;margin:0 .5rem}.filter-control{display:flex;align-items:center;gap:.55rem;min-width:160px;background:#faf7fd;border:1px solid #eee4f5;border-radius:.75rem;padding:.55rem .7rem;color:#795896}.filter-control span{flex:1;display:grid;gap:.05rem}.filter-control small{font-size:.7rem;color:#937e9f}.filter-control select{appearance:none;border:0;background:transparent;color:#513762;outline:0;cursor:pointer;font-size:.9rem}.reset,.retry{color:#8954ba;font-weight:700;font-size:.85rem;padding:.5rem}.disclaimer{margin-left:auto;color:#9684a5;font-size:.78rem}.results-heading{display:flex;align-items:center;justify-content:space-between;margin:1.55rem .2rem 1rem;color:#62447d}.results-heading>span:first-child{display:flex;align-items:center;gap:.5rem}.results-heading strong{color:#8751b8}.data-caption{font-size:.8rem;color:#9d8aad}.school-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:1rem}.school-card{position:relative;overflow:hidden;background:rgba(255,255,255,.89);border:1px solid #ebdff4;border-radius:1.1rem;padding:1.2rem 1.25rem 1rem;box-shadow:0 8px 20px #7452970c;transition:transform .18s,box-shadow .18s}.school-card:hover{transform:translateY(-3px);box-shadow:0 12px 25px #7452971c}.card-top{display:flex;justify-content:space-between;min-height:4.9rem}.card-top h2{font-size:1.18rem;font-weight:800;color:#50316d;line-height:1.3;margin-bottom:.55rem}.badge{display:inline-flex;color:#8b51bf;background:#f0e2fc;border-radius:2rem;padding:.25rem .7rem;font-size:.72rem;font-weight:700}.card-illustration{color:#cbb2e3;background:linear-gradient(135deg,#f8edff,#eee7fb);width:4.2rem;height:4.2rem;display:grid;place-items:center;border-radius:1.2rem;flex-shrink:0}.school-meta{display:flex;align-items:center;gap:.5rem;color:#746284;font-size:.78rem;flex-wrap:wrap;margin:.75rem 0}.school-meta span{display:flex;align-items:center;gap:.25rem;white-space:nowrap}.school-meta svg{color:#9370b2}.school-meta i{width:1px;height:13px;background:#e0d4ea}.card-bottom{display:flex;align-items:center;justify-content:space-between;gap:.5rem;border-top:1px solid #f0e9f5;padding-top:.8rem;color:#ab9ab7;font-size:.73rem}.detail-link{display:inline-flex;align-items:center;gap:.3rem;color:#8c54bd;font-weight:700;border:1px solid #e7d4f6;border-radius:2rem;padding:.4rem .75rem;white-space:nowrap;background:#fbf7ff}.detail-link:hover{background:#f0e2fb}.pagination{display:flex;gap:.6rem;align-items:center;justify-content:center;flex-wrap:wrap;margin-top:1.8rem;color:#806b92;font-size:.85rem}.pagination button{min-width:2.5rem;padding:.55rem .8rem;background:#fff;border:1px solid #eadcf4;border-radius:.7rem;color:#63447f}.pagination button.current{background:#9d67ce;color:#fff;border-color:#9d67ce}.pagination button:disabled{opacity:.45;cursor:not-allowed}.pagination span{margin-left:.5rem}.state{background:white;border:1px solid #eee3f5;border-radius:1rem;padding:2rem;color:#756782}@media(max-width:1150px){.school-grid{grid-template-columns:repeat(3,minmax(0,1fr))}.disclaimer{width:100%;margin-left:.5rem}}@media(max-width:800px){.school-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.hero{padding-top:2rem}.content-shell{padding:0 1.2rem}}@media(max-width:520px){.hero{padding:1.6rem 1rem 2rem;background-position:65% top}.search-bar{gap:.5rem;padding-left:.9rem}.search-bar button{padding:.7rem 1rem;font-size:.85rem}.search-bar input{font-size:.85rem}.content-shell{padding:0 1rem}.school-grid{grid-template-columns:1fr}.filter-title{width:100%}.filter-control{flex:1;min-width:130px}.disclaimer{line-height:1.4}.card-top{min-height:4rem}.pagination{gap:.4rem}.pagination span{width:100%;text-align:center;margin:.5rem 0 0}}
</style>
<style scoped>
.filter-wrap { position: relative; }
.school-badges { display: flex; gap: .3rem; flex-wrap: wrap; }
.search-bar input { text-align: left; }
.filter-control { width: 100%; text-align: left; cursor: pointer; }
.filter-control b { color: #513762; font-size: .9rem; font-weight: 500; }
.filter-control:focus-visible, .filter-menu button:focus-visible { outline: 2px solid #ad7ad6; outline-offset: 2px; }
.filter-menu { position: absolute; z-index: 20; top: calc(100% + 8px); left: 0; width: 100%; max-height: 260px; overflow-y: auto; padding: 6px; border: 1px solid #e9dbf4; border-radius: 12px; background: #fff; box-shadow: 0 10px 25px #59407125; }
.filter-menu button { display: block; width: 100%; text-align: center; padding: .55rem .6rem; border-radius: 7px; color: #59416f; }
.filter-menu button:hover, .filter-menu button.selected { background: #f0e2fa; color: #783ca7; }
@media(max-width:520px) { .filter-wrap { flex: 1; min-width: 130px; } }
</style>
<style scoped>
.school-page { background: transparent; }
.hero { background: transparent; }
</style>

<style scoped>
.compare-entry-link{color:#9b71b7;font-size:13px;white-space:nowrap}.compare-entry-link:hover{color:#7b3f9d;text-decoration:underline}
</style>
