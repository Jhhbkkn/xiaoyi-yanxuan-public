<script setup lang="ts">
import { computed, ref, useTemplateRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useBrowsingStore } from '@/stores/browsing'
import { ChevronDown, Heart, GraduationCap, Building2, Layers3, BookOpen, ArrowRight, Scale, Globe, ExternalLink, ArrowRightLeft } from '@lucide/vue'
import { getPreviewSchool, type PreviewSchool, type PreviewMajor } from '@/api/preview'
import { useFavoritesStore } from '@/stores/favorites'
import FavoriteStatus from '@/components/FavoriteStatus.vue'
import SchoolSupplement from '@/components/SchoolSupplement.vue'
import SchoolTransferAdmissions from '@/components/SchoolTransferAdmissions.vue'
import { useComparisonStore } from '@/stores/comparison'
import { toEntry } from '@/features/comparison/data'
import { useCollegeExpansion } from '@/composables/useCollegeExpansion'
import { loadSchoolOfficialLinks, type SchoolOfficialLink } from '@/utils/schoolOfficialLinksAsync'
const props = defineProps<{ id: string }>()
const school = ref<PreviewSchool | null>(null)
const officialLinks = ref<SchoolOfficialLink[]>([])
const schoolIndex = ref(0)
const selected = ref<PreviewMajor | null>(null)
const showTransfers = ref(false)
const collegeList = useTemplateRef<HTMLElement>('collegeList')
const contentPanel = useTemplateRef<HTMLElement>('contentPanel')
const { expandedColleges, sidebarHeight, toggleCollege } = useCollegeExpansion(school, selected, collegeList, contentPanel)
const favorites = useFavoritesStore()
const browsing = useBrowsingStore()
const comparison = useComparisonStore()
const comparisonNotice = ref('')
function addToComparison() {
  if (!school.value || !selected.value) return
  const college = school.value.colleges.find(c => c.majors.some(m => m.id === selected.value!.id))
  if (!college) return
  comparisonNotice.value = comparison.add(toEntry(school.value, college, selected.value).ref) || '已加入对比，可继续选择其他条目。'
}
const route = useRoute()
const router = useRouter()
const artworkBase = `${import.meta.env.BASE_URL}brand/reference-assets/`
const artworkPairs = [
  { background: 'backgrounds/07-campus-garden.png', character: 'characters/10-laptop-and-books.png', position: 'center 54%', kind: 'desk' },
  { background: 'backgrounds/08-study-room.png', character: 'characters/01-writing-at-desk.png', position: 'center 55%', kind: 'writing' },
  { background: 'backgrounds/06-cherry-lake.png', character: 'characters/03-using-laptop.png', position: 'center 57%', kind: 'portrait' },
  { background: 'backgrounds/09-clouds-sunrise.png', character: 'characters/04-holding-tablet.png', position: 'center 53%', kind: 'portrait' },
  { background: 'backgrounds/07-campus-garden.png', character: 'characters/02-writing-book.png', position: 'center 54%', kind: 'portrait' },
]
// 由校名确定搭配，新增学校或翻页不会改变已有学校的配图。
const artwork = computed(() => {
  const pair = artworkPairs[schoolIndex.value % artworkPairs.length]!
  return officialLinks.value.length ? { ...pair, background: 'backgrounds/07-campus-garden.png', position: 'center 55%' } : pair
})
const allMajors = computed(() => school.value?.colleges.flatMap(college => college.majors.map(major => ({ college: [college.name, college.campus].filter(Boolean).join(' · '), major }))) || [])
const quickMajors = computed(() => allMajors.value.slice(0, 6))
const classificationLabels = computed(() => {
  const current = school.value
  if (!current) return []
  return [current.is985 && '985 高校', current.is211 && '211 高校',
    !current.is985 && !current.is211 && '双非', current.isDoubleFirstClass && '双一流'].filter(Boolean) as string[]
})
const loading = ref(true)
const error = ref('')
let requestId = 0
async function load() {
  const current = ++requestId
  loading.value = true; error.value = ''; selected.value = null; showTransfers.value = false; school.value = null; officialLinks.value = []
  try {
    const result = await getPreviewSchool(props.id)
    if (current !== requestId) return
    schoolIndex.value = Array.from(result.name).reduce((sum, char) => sum + char.codePointAt(0)!, 0)
    school.value = result
    void loadSchoolOfficialLinks(result.name).then((links) => {
      if (current === requestId) officialLinks.value = links
    })
    browsing.visit({ school: result.name })
    selectFromQuery()
  } catch { if (current === requestId) error.value = '院校信息加载失败或不存在，请返回列表重试。' }
  finally { if (current === requestId) loading.value = false }
}
function selectFromQuery() {
  showTransfers.value = route.query.section === 'transfers'
  const id = showTransfers.value ? null : route.query.major
  selected.value = allMajors.value.find(item => item.major.id === id)?.major || null
}
function selectMajor(major: PreviewMajor) {
  showTransfers.value = false
  selected.value = major
  void router.replace({ query: { ...route.query, section: undefined, major: major.id } })
}
function selectTransfers() {
  selected.value = null
  showTransfers.value = true
  void router.replace({ query: { ...route.query, major: undefined, section: 'transfers' } })
}
watch(() => [route.query.major, route.query.section], selectFromQuery)
watch(selected, major => {
  if (major && school.value) browsing.visit({ school: school.value.name, majorId: major.id, major: major.name })
})
watch(() => props.id, load, { immediate: true })
</script>
<template>
  <section class="detail page-shell"><RouterLink class="back" :to="{ name: 'schools' }">← 返回院校列表</RouterLink>
    <p v-if="loading" class="empty" role="status">正在加载院校信息…</p><p v-else-if="error" class="empty" role="alert">{{ error }}</p>
    <template v-else-if="school">
      <header class="hero" :class="{ 'hero--with-official-links': officialLinks.length > 0 }" :style="{ '--hero-background': `url('${artworkBase}${artwork.background}')`, '--hero-position': artwork.position }">
        <div class="hero-copy">
          <div class="hero-title">
            <div class="classification-badges">
              <span v-for="label in classificationLabels" :key="label" class="badge">{{ label }}</span>
            </div>
            <h1>{{ school.name }}</h1>
          </div>
          <div class="hero-actions">
            <p>仅供择校参考，请以院校官方公告为准。</p>
            <div class="hero-action-row">
              <nav v-if="officialLinks.length" class="official-links" aria-label="院校官方入口">
                <a v-for="(link, index) in officialLinks" :key="link.url" :href="link.url" :title="link.title"
                  :aria-label="link.title" target="_blank" rel="noopener noreferrer" class="official-link"
                  :class="{ 'official-link--primary': index === 0 }">
                  <Globe v-if="index === 0" :size="21" aria-hidden="true" />
                  <GraduationCap v-else :size="23" aria-hidden="true" />
                  <span>{{ link.label }}</span><ExternalLink :size="17" aria-hidden="true" />
                </a>
              </nav>
              <span v-if="officialLinks.length" class="hero-action-divider" aria-hidden="true"></span>
              <button class="favorite-button" type="button" :aria-pressed="favorites.schools.includes(school.name)"
                :disabled="favorites.busy" @click="favorites.toggle(school.name)">
                <Heart :size="18" :fill="favorites.schools.includes(school.name) ? 'currentColor' : 'none'" />
                {{ favorites.schools.includes(school.name) ? '已收藏' : '收藏院校' }}
              </button>
            </div>
          </div>
        </div>
        <img class="hero-character" :class="`hero-character--${artwork.kind}`"
          :src="`${artworkBase}${artwork.character}`" alt="" aria-hidden="true" />
      </header>
      <FavoriteStatus hide-sign-in-hint />
      <p v-if="school.firstClassSubjects?.length" class="first-class-subjects">第二轮双一流建设学科：{{ school.firstClassSubjects.join('、') }}</p>
      <div class="layout"><aside ref="collegeList" class="list" :style="{ '--college-list-height': sidebarHeight }"><h2>学院与专业</h2><p class="hint">点击学院展开专业，选择专业查看详情</p><button type="button" class="transfer-entry" :class="{ active: showTransfers }" :aria-pressed="showTransfers" @click="selectTransfers"><ArrowRightLeft :size="19" aria-hidden="true" /><span>调剂录取</span><ArrowRight :size="17" aria-hidden="true" /></button><details v-for="(college, index) in school.colleges" :key="`${college.name}-${college.campus || ''}`" class="college-group" :open="expandedColleges.has(index)"><summary class="college-heading" @click.prevent="toggleCollege(index)"><span>{{ college.name }}<small v-if="college.campus"> · {{ college.campus }}</small></span><ChevronDown class="college-arrow" :size="18" aria-hidden="true" /></summary><div class="major-list"><button v-for="major in college.majors" :key="major.id" class="major-button" :class="{active:selected?.id===major.id}" :aria-pressed="selected?.id===major.id" @click="selectMajor(major)"><span>{{ major.name }}</span><small>{{ major.code || (major.codeRaw ? `${major.codeRaw}（待核对）` : '暂无代码') }}</small></button></div></details></aside>
      <main ref="contentPanel" class="content"><SchoolTransferAdmissions v-if="showTransfers" :school="school" /><article v-else-if="!selected" class="card overview"><h2 class="overview-heading">院校总览</h2><p class="overview-intro">先了解已收录的院校信息，再选择专业查看招生计划与历年数据。</p><div class="overview-grid"><div class="overview-stat"><span class="overview-icon"><GraduationCap :size="23" /></span><div><small>院校层次</small><strong>{{ classificationLabels.join('、') }}</strong></div></div><div class="overview-stat"><span class="overview-icon"><Building2 :size="23" /></span><div><small>已收录学院</small><strong>{{ school.colleges.length }} 个</strong></div></div><div class="overview-stat"><span class="overview-icon"><Layers3 :size="23" /></span><div><small>已收录专业记录</small><strong>{{ allMajors.length }} 条</strong></div></div></div><h3 class="quick-heading">专业快捷入口</h3><p v-if="!quickMajors.length" class="hint">暂无专业数据。</p><div v-else class="quick-grid"><button v-for="item in quickMajors" :key="item.major.id" type="button" class="quick-major" @click="selectMajor(item.major)"><span class="quick-icon"><BookOpen :size="19" /></span><span class="quick-text"><strong>{{ item.major.name }}</strong><small>{{ item.college }}</small></span><ArrowRight :size="16" /></button></div><p class="overview-footnote">学院和专业数量为当前资料中的收录数量。</p></article><div v-else><div class="major-action-bar"><button class="favorite-button major-favorite" type="button" :aria-pressed="favorites.majors.some(item => item.school === school!.name && item.id === selected!.id)" :disabled="favorites.busy" @click="favorites.toggleMajor({ school: school.name, id: selected.id, name: selected.name })"><Heart :size="18" />{{ favorites.majors.some(item => item.school === school!.name && item.id === selected!.id) ? '已收藏专业' : '收藏专业' }}</button><div class="detail-comparison-actions"><button type="button" class="favorite-button" @click="addToComparison"><Scale :size="18" />加入对比（{{ comparison.selected.length }}/4）</button><RouterLink to="/compare">查看对比</RouterLink><p v-if="comparisonNotice" role="status">{{ comparisonNotice }}</p><p v-if="comparison.storageNotice" role="alert">{{ comparison.storageNotice }}</p></div></div><SchoolSupplement :school="school.name" :college="school.colleges.find(c => c.majors.some(m => m.id === selected!.id))?.name || ''" :major="selected" /></div></main></div>
    </template></section>
</template>
<style scoped>
.detail{min-height:75vh;padding-top:2.5rem;padding-bottom:5rem;color:#594568}.back{color:#824ab7;font-weight:700}.hero,.card,.empty,.list{background:white;border:1px solid #eee4f5;border-radius:1.2rem;padding:1.5rem}.hero{margin:1.5rem 0;background:linear-gradient(120deg,#fff,#f6eaff)}.hero h1{font-size:clamp(2rem,4vw,3rem);font-weight:800;color:#553079;margin:.8rem 0}.hero p,.hint{color:#756782}.badge{display:inline-block;background:#f1e4fc;color:#824ab7;border-radius:2rem;padding:.3rem .75rem;font-size:.85rem}.layout{display:grid;grid-template-columns:minmax(230px,300px) minmax(0,1fr);gap:1rem;align-items:start}.list h2,.card h2{font-size:1.2rem;font-weight:700;color:#553079}.list h3{font-size:.9rem;font-weight:700;margin:1.3rem 0 .5rem;color:#756782}.major-button{display:flex;width:100%;justify-content:space-between;gap:.5rem;text-align:left;padding:.7rem;border-radius:.6rem;color:#594568}.major-button.active,.major-button:hover{background:#f1e4fc;color:#713a9f}.major-button small{white-space:nowrap}.content{display:grid;gap:1rem}.card p{margin-top:.7rem}.subjects,.stats{display:grid;grid-template-columns:repeat(auto-fit,minmax(140px,1fr));gap:.7rem;margin-top:1rem}.subjects div,.stats div{background:#faf7fd;border-radius:.7rem;padding:.85rem}.subjects span,.stats dt{display:block;color:#756782;font-size:.85rem}.subjects strong,.stats dd{display:block;color:#553079;font-weight:700;margin-top:.4rem;overflow-wrap:anywhere}.stats small{display:block;color:#756782;margin-top:.4rem;line-height:1.4}.hint{font-size:.85rem;margin-top:.6rem}@media(max-width:700px){.layout{grid-template-columns:1fr}.list{max-height:320px;overflow:auto}.detail{padding-top:1.5rem}}
</style>
<style scoped>
.major-favorite { margin-bottom: 1rem; }
.college-group { border-bottom: 1px solid #f0e9f5; }
.hero { position: relative; isolation: isolate; display: flex; align-items: center; min-height: 164px; margin-bottom: 1rem; padding: 1rem 2rem; background-image: linear-gradient(90deg, rgba(253,248,255,.97) 0%, rgba(250,242,255,.78) 27%, rgba(248,236,255,.1) 65%), var(--hero-background); background-size: cover; background-position: var(--hero-position); }
.hero::before { content: ''; position: absolute; z-index: 0; pointer-events: none; inset: 0 20% 0 30%; background: url('/brand/reference-assets/backgrounds/07-campus-garden.png') center 60% / cover no-repeat; opacity: .38; mask-image: linear-gradient(90deg, transparent, #000 30%, #000 70%, transparent); }
.hero-copy { position: relative; z-index: 2; display: flex; flex-wrap: wrap; align-items: flex-end; gap: .65rem 1.65rem; max-width: 78%; }
.hero-title, .hero-actions { min-width: 0; }
.hero h1 { margin: .3rem 0 0; font-size: clamp(2rem, 3.5vw, 3rem); line-height: 1.2; overflow-wrap: anywhere; }
.hero-actions { display: grid; justify-items: start; gap: .4rem; }
.hero-actions p { margin: 0; }
.hero-actions .favorite-button { margin: 0; padding: .38rem .8rem; }
.hero-character { position: absolute; z-index: 1; right: 5%; bottom: 2px; height: 108%; max-width: 43%; object-fit: contain; object-position: center bottom; pointer-events: none; filter: drop-shadow(0 9px 16px rgba(84,46,110,.12)); }
.hero-character--desk { height: 100%; max-width: 46%; }
.hero--with-official-links { min-height: 240px; padding: 1.5rem 2rem; background-image: linear-gradient(90deg, rgba(253,248,255,.97) 0%, rgba(250,242,255,.86) 40%, rgba(248,236,255,.25) 100%), var(--hero-background); }
.hero--with-official-links .hero-copy { display: grid; gap: .65rem; width: 100%; max-width: calc(100% - 260px); }
.hero--with-official-links .hero-character { right: 2%; width: 26%; max-width: 260px; height: 108%; }
.hero--with-official-links .hero-actions { gap: 1.1rem; }
.hero-action-row { display: flex; flex-wrap: wrap; align-items: center; gap: 1.6rem; max-width: 100%; }
.official-links { display: flex; align-items: center; gap: 1rem; }
.official-link { display: inline-flex; align-items: center; justify-content: center; gap: .6rem; min-width: 10rem; min-height: 48px; padding: .65rem 1.4rem; border: 1.5px solid #dfc4f5; border-radius: 2rem; color: #592585; background: rgba(255, 255, 255, .85); font-size: 1rem; font-weight: 700; white-space: nowrap; box-shadow: 0 3px 10px rgba(97, 57, 130, .09); transition: background .18s, border-color .18s; }
.official-link--primary { min-width: 11rem; color: white; border-color: #ba87e1; background: linear-gradient(110deg, #ad70db, #934ec5); box-shadow: 0 4px 12px rgba(145, 75, 195, .25); }
.official-link:hover { background: #f5eafb; border-color: #b787d8; }
.official-link--primary:hover { background: linear-gradient(110deg, #a25ed2, #8340b6); }
.official-link:focus-visible { outline: 2px solid #a571d0; outline-offset: 3px; }
.hero-action-divider { width: 1px; height: 34px; background: #d7b5ed; }
.hero--with-official-links .hero-actions .favorite-button { min-height: 48px; margin: 0; padding: .65rem 1.25rem; border: 1.5px solid #dfc4f5; color: #592585; background: rgba(255, 255, 255, .88); font-size: 1rem; }
.hero--with-official-links .favorite-button :deep(svg) { width: 21px; height: 21px; }
@media (min-width: 701px) and (max-width: 1000px) {
  .hero--with-official-links .hero-copy { max-width: calc(100% - 180px); }
  .hero--with-official-links .hero-character { max-width: 180px; }
  .hero--with-official-links .hero-action-row { gap: .75rem; }
  .hero--with-official-links .hero-action-divider { display: none; }
}
@media (max-width: 700px) { .hero { overflow: hidden; min-height: 180px; padding: 1rem; background-position: center; } .hero::before { inset: 0 8% 0 30%; opacity: .25; } .hero-copy { max-width: 70%; } .hero-character { right: -6%; bottom: 4px; height: 77%; max-width: 43%; opacity: .9; } .hero-character--desk { height: 68%; max-width: 48%; } .hero h1 { font-size: clamp(1.7rem, 7vw, 2.3rem); overflow-wrap: anywhere; } }
@media (max-width: 700px) {
  .hero--with-official-links { display: grid; grid-template-columns: minmax(0, 1fr) 100px; gap: .65rem; padding: 1.25rem 1rem; }
  .hero--with-official-links .hero-copy, .hero--with-official-links .hero-actions { display: contents; }
  .hero--with-official-links .hero-title { grid-column: 1 / -1; }
  .hero--with-official-links .hero-actions p { grid-column: 1; grid-row: 2; align-self: center; }
  .hero--with-official-links .hero-character { position: static; grid-column: 2; grid-row: 2; width: 100%; max-width: 100%; height: 130px; opacity: 1; }
  .hero--with-official-links .hero-action-row { grid-column: 1 / -1; grid-row: 3; }
  .hero-action-row { gap: .75rem; width: 100%; }
  .official-links { flex: 1 1 100%; flex-wrap: wrap; gap: .65rem; width: 100%; }
  .official-link { flex: 1; min-width: 0; padding: .65rem .75rem; gap: .4rem; font-size: .875rem; }
  .hero-action-divider { display: none; }
  .hero--with-official-links .hero-actions { justify-items: stretch; gap: .9rem; }
  .hero--with-official-links .hero-actions .favorite-button { font-size: .875rem; }
}
.overview { padding: 1.7rem; }
.overview .overview-heading { border-left: 4px solid #9560c4; padding-left: .8rem; font-size: 1.35rem; }
.overview .overview-intro { color: #80708e; font-size: .9rem; margin: .6rem 0 1.3rem; }
.overview-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: .75rem; }
.overview-stat { display: flex; gap: .8rem; align-items: center; padding: .85rem; background: #f8f3fc; border-radius: .85rem; min-width: 0; }
.overview-icon,.quick-icon { display: grid; place-items: center; flex-shrink: 0; width: 2.8rem; height: 2.8rem; color: #9a5bce; background: #f0e4fb; border-radius: .8rem; }
.overview-stat small,.overview-stat strong { display: block; }
.overview-stat small { color: #897798; font-size: .8rem; }
.overview-stat strong { color: #593477; font-size: 1.1rem; margin-top: .2rem; }
.quick-heading { border-left: 4px solid #b482d5; padding-left: .7rem; margin: 2rem 0 1rem; color: #593477; font-weight: 700; }
.quick-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: .7rem; }
.quick-major { display: flex; align-items: center; gap: .65rem; text-align: left; padding: .65rem; border: 1px solid #eee4f5; border-radius: .8rem; color: #8253ad; background: #fff; }
.quick-major:hover { background: #faf5ff; border-color: #d7b4ee; }
.quick-text { flex: 1; min-width: 0; }
.quick-text strong,.quick-text small { display: block; overflow-wrap: anywhere; }
.quick-text strong { color: #5c3978; font-size: .9rem; }
.quick-text small { color: #9888a5; font-size: .75rem; margin-top: .2rem; }
.overview .overview-footnote { color: #9585a2; font-size: .8rem; margin-top: 1.5rem; }
@media (max-width: 700px) { .overview-grid { grid-template-columns: 1fr; } .overview { padding: 1.2rem; } }
.favorite-button { display: inline-flex; align-items: center; gap: .45rem; margin-top: 1rem; padding: .6rem 1rem; border: 1px solid #d9b8ee; border-radius: 2rem; color: #824ab7; background: #fff; font-weight: 700; }
.favorite-button[aria-pressed="true"] :deep(svg) { fill: currentColor; }
.college-group:last-child { border-bottom: 0; }
.college-heading { display: flex; align-items: center; justify-content: space-between; gap: .75rem; padding: .9rem .35rem; color: #685476; font-size: .95rem; font-weight: 700; line-height: 1.45; cursor: pointer; list-style: none; }
.college-heading::-webkit-details-marker { display: none; }
.college-heading:focus-visible, .major-button:focus-visible { outline: 2px solid #a571d0; outline-offset: 2px; }
.college-arrow { flex-shrink: 0; color: #9465b5; transition: transform .2s; }
.college-group[open] .college-arrow { transform: rotate(180deg); }
.major-list { padding: 0 0 .55rem; }
.major-button { align-items: flex-start; font-size: .9rem; line-height: 1.5; }
.major-button span { min-width: 0; overflow-wrap: anywhere; }
.major-button small { font-size: .9rem; line-height: 1.5; font-weight: 400; }
</style>

<style scoped>
.classification-badges { display: flex; flex-wrap: wrap; gap: .4rem; }
.first-class-subjects { margin: 0 0 .8rem; color: #795896; font-size: .85rem; overflow-wrap: anywhere; }
.college-heading small { font-weight: 400; }
</style>

<style scoped>
.detail-comparison-actions{display:flex;align-items:center;flex-wrap:wrap;gap:12px;margin-bottom:15px}.detail-comparison-actions>a{font-size:14px;color:#9360ae}.detail-comparison-actions p{width:100%;font-size:13px;color:#a286b1}
</style>

<style scoped>
.content,.content>div,.list{min-width:0}
@media(max-width:700px){.layout{grid-template-columns:minmax(0,1fr)}}
</style>

<style scoped>
.major-action-bar{display:flex;align-items:center;flex-wrap:wrap;gap:.4rem .5rem;width:fit-content;max-width:100%;margin-bottom:1rem}
.major-action-bar>.favorite-button,.detail-comparison-actions>.favorite-button{margin:0;padding:.4rem .65rem;min-height:36px;font-size:.875rem;line-height:1.35;gap:.35rem;white-space:nowrap;flex:none}
.major-action-bar .favorite-button :deep(svg){width:16px;height:16px}
.detail-comparison-actions{display:contents}
.detail-comparison-actions>a{font-size:.875rem;white-space:nowrap;margin-left:.15rem}
.detail-comparison-actions p{flex-basis:100%;margin:.1rem 0 0}
</style>

<style scoped>
@media (min-width: 701px) {
  .list { height: var(--college-list-height, auto); overflow-y: auto; scrollbar-gutter: stable; }
}
</style>

<style scoped>
.transfer-entry{display:flex;align-items:center;gap:.65rem;width:100%;padding:.9rem .6rem;margin-top:.75rem;border-bottom:1px solid #eee5f4;border-radius:.6rem;color:#685476;font-size:.95rem;font-weight:700;text-align:left}.transfer-entry>svg{color:#9465b5;flex-shrink:0}.transfer-entry>svg:last-child{margin-left:auto}.transfer-entry:hover,.transfer-entry.active{background:#f1e4fc;color:#713a9f}.transfer-entry:focus-visible{outline:2px solid #a571d0;outline-offset:2px}
</style>
