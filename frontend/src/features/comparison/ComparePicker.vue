<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Building2, Check, ChevronLeft, GraduationCap, Heart, Search } from '@lucide/vue'
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { getPreviewSchools, type PreviewSchool, type PreviewCollege, type PreviewMajor } from '@/api/preview'
import FavoriteStatus from '@/components/FavoriteStatus.vue'
import { useFavoritesStore } from '@/stores/favorites'
import { refKey, schoolLevels, schoolRegion, toEntry, type ComparisonRef } from './data'
const open = defineModel<boolean>({ required: true })
const props = defineProps<{ selected: ComparisonRef[]; initialSchool?: string; initialMajor?: string }>()
const emit = defineEmits<{ add: [entry: ReturnType<typeof toEntry>] }>()
const favorites = useFavoritesStore()
const catalog = ref<PreviewSchool[]>([])
const loading = ref(false)
const error = ref('')
const query = ref('')
const onlyFavorites = ref(false)
const page = ref(1)
const school = ref<PreviewSchool>()
const college = ref<PreviewCollege>()
const major = ref<PreviewMajor>()
const size = 8
const schoolNameCollator = new Intl.Collator('zh-Hans-CN-u-co-pinyin')
const filtered = computed(() => {
  const term = query.value.trim().toLocaleLowerCase()
  return catalog.value.filter(s => (!onlyFavorites.value || favorites.schools.includes(s.name) || favorites.majors.some(m => m.school === s.name)) && (!term || s.name.toLocaleLowerCase().includes(term) || s.colleges.some(c => c.name.toLocaleLowerCase().includes(term) || c.majors.some(m => `${m.name} ${m.code || ''}`.toLocaleLowerCase().includes(term)))))
})
const pages = computed(() => Math.max(1, Math.ceil(filtered.value.length / size)))
const visible = computed(() => filtered.value.slice((page.value - 1) * size, page.value * size))
const entry = computed(() => school.value && college.value && major.value ? toEntry(school.value, college.value, major.value) : null)
const duplicate = computed(() => !!entry.value && props.selected.some(item => refKey(item) === refKey(entry.value!.ref)))
watch([query, onlyFavorites], () => { page.value = 1 })
async function load() {
  loading.value = true; error.value = ''
  try {
    catalog.value = [...await getPreviewSchools()].sort((a, b) => schoolNameCollator.compare(a.name, b.name))
    if (props.initialSchool && open.value) {
      school.value = catalog.value.find(s => s.name === props.initialSchool)
      if (props.initialMajor && school.value) {
        college.value = school.value.colleges.find(c => c.majors.some(m => m.id === props.initialMajor))
        major.value = college.value?.majors.find(m => m.id === props.initialMajor)
      }
    }
  } catch { error.value = '院校资料加载失败，请检查服务后重试。' }
  finally { loading.value = false }
}
watch(open, value => {
  if (!value) return
  query.value = ''; onlyFavorites.value = false; page.value = 1; school.value = undefined; college.value = undefined; major.value = undefined
  void load()
}, { immediate: true })
function back() { if (major.value) major.value = undefined; else if (college.value) college.value = undefined; else school.value = undefined }
function chooseSchool(value: PreviewSchool) { school.value = value; college.value = undefined; major.value = undefined }
function chooseCollege(value: PreviewCollege) { college.value = value; major.value = undefined }
function add() { if (entry.value && !duplicate.value && props.selected.length < 4) emit('add', entry.value) }
</script>
<template>
  <Sheet v-model:open="open"><SheetContent class="comparison-drawer" side="right"><SheetHeader><SheetTitle>添加对比院校</SheetTitle><SheetDescription>从院校库选择具体学院、校区与专业条目，最多同时比较 4 条。</SheetDescription></SheetHeader>
    <div class="picker-body"><p v-if="loading" class="picker-state" role="status">正在读取院校资料…</p><div v-else-if="error" class="picker-state"><p role="alert">{{ error }}</p><button type="button" class="compare-secondary" @click="load">重试</button></div>
      <template v-else>
        <div v-if="school" class="picker-breadcrumb"><button type="button" @click="back"><ChevronLeft :size="16" />返回</button><span>{{ [school.name, college?.name].filter(Boolean).join(' / ') }}</span></div>
        <template v-if="!school"><div class="picker-search"><Search :size="18" /><input v-model="query" aria-label="搜索对比院校或专业" placeholder="搜索院校、学院、专业名称或代码" /></div><div class="picker-filter"><button type="button" :aria-pressed="!onlyFavorites" @click="onlyFavorites = false">全部院校</button><button type="button" :aria-pressed="onlyFavorites" @click="onlyFavorites = true"><Heart :size="14" />我的收藏</button></div>
          <FavoriteStatus v-if="onlyFavorites" /><p class="picker-caption">{{ filtered.length }} 所符合条件的院校 · 选择后继续选择学院与专业</p><div class="picker-options"><button v-for="item in visible" :key="item.name" type="button" class="picker-option" @click="chooseSchool(item)"><span class="picker-icon"><GraduationCap :size="23" /></span><span><strong>{{ item.name }}</strong><small>{{ schoolRegion(item) }} · {{ schoolLevels(item) }}</small></span><span class="choose-label">选择</span></button></div><p v-if="!visible.length" class="picker-state">暂无符合条件的院校，请更换关键词或收藏筛选。</p><div class="picker-pagination"><span>{{ page }} / {{ pages }} 页</span><button type="button" :disabled="page <= 1" @click="page--">上一页</button><button type="button" :disabled="page >= pages" @click="page++">下一页</button></div>
        </template>
        <template v-else-if="!college"><h3>选择学院／校区</h3><p v-if="!school.colleges.length" class="picker-state">该院校暂无已收录的学院和专业条目，请返回选择其他院校。</p><div class="picker-options"><button v-for="item in school.colleges" :key="`${item.name}-${item.campus || ''}`" class="picker-option" type="button" @click="chooseCollege(item)"><Building2 :size="22" /><span><strong>{{ item.name }}</strong><small>{{ item.campus || '校区未单列' }} · {{ item.majors.length }} 个专业条目</small></span><span class="choose-label">选择</span></button></div></template>
        <template v-else-if="!major"><h3>选择具体专业／方向</h3><p v-if="!college.majors.length" class="picker-state">该学院暂无已收录的专业条目，请返回选择其他学院。</p><FavoriteStatus v-if="onlyFavorites" /><p class="picker-caption">专业名称中的方向、培养项目等说明按原文保留。</p><div class="picker-options"><button v-for="item in college.majors" :key="item.id" class="picker-option" type="button" @click="major = item"><GraduationCap :size="22" /><span><strong>{{ item.name }}</strong><small>{{ item.code || item.codeRaw || '代码未提供' }} · {{ item.id }}</small></span><span class="choose-label">选择</span></button></div></template>
        <template v-else-if="entry"><h3>确认对比条目</h3><dl class="picker-confirm"><div><dt>院校</dt><dd>{{ school.name }}</dd></div><div><dt>学院／校区</dt><dd>{{ college.name }} · {{ college.campus || '校区未单列' }}</dd></div><div><dt>专业／方向原文</dt><dd>{{ major.name }}</dd></div><div><dt>专业代码</dt><dd>{{ major.code || major.codeRaw || '暂无资料' }}</dd></div><div><dt>录取数据年份</dt><dd>{{ entry.ref.dataYear ? `${entry.ref.dataYear} 年` : '暂无近期资料' }}</dd></div><div><dt>拟招生计划年份</dt><dd>{{ entry.ref.planYear ? `${entry.ref.planYear} 年` : '暂无资料' }}</dd></div><div><dt>资料记录</dt><dd>{{ major.id }}</dd></div></dl><p class="picker-scope-note">仅按原资料条目比较，未单列的方向、学位类型和学习方式不作推定。拟招生计划与录取数据分属不同年份。</p><p v-if="duplicate" role="status" class="picker-caption">该条目已在当前对比中。</p><p v-if="selected.length >= 4" role="status" class="picker-caption">当前已选满 4 条，请先移除一个。</p><button class="compare-primary picker-add" type="button" :disabled="duplicate || selected.length >= 4" @click="add"><Check :size="17" />加入对比</button></template>
      </template>
    </div>
  </SheetContent></Sheet>
</template>
