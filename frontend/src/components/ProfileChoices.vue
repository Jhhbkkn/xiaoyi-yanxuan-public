<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { onClickOutside, useEventListener } from '@vueuse/core'
import { X, Plus, Search, Check, ChevronDown, ChevronLeft, ChevronRight } from '@lucide/vue'

const props = withDefaults(defineProps<{
  id: string; label: string; placeholder?: string; hint?: string; multiple?: boolean; inline?: boolean
  appearance?: 'select' | 'tags'
  options?: string[]; aliases?: Record<string, string[]>; search?: (query: string) => Promise<string[]>
  allowCustom?: boolean; paginated?: boolean; choiceLayout?: 'majors' | 'regions'
  optionsLoading?: boolean; optionsError?: string
}>(), { multiple: true, allowCustom: true, options: () => [], aliases: () => ({}), paginated: false, choiceLayout: 'majors', inline: false })
const emit = defineEmits<{ retry: [] }>()
const model = defineModel<string[]>({ required: true })
const query = ref('')
const results = ref<string[]>([])
const loading = ref(false)
const failed = ref(false)
const focused = ref(false)
const editing = ref(false)
const activeIndex = ref(-1)
const field = ref<HTMLElement>()
const control = ref<HTMLElement>()
const input = ref<HTMLInputElement>()
const opensAbove = ref(false)
const panelHeight = ref(300)
const page = ref(1)
const pageSize = 12
let generation = 0
const matches = computed(() => {
  const term = query.value.trim().toLocaleLowerCase()
  return props.search ? results.value : props.options.filter(item =>
    item.toLocaleLowerCase().includes(term) || props.aliases[item]?.some(alias => alias.toLocaleLowerCase().includes(term)))
})
const pages = computed(() => Math.max(1, Math.ceil(matches.value.length / pageSize)))
const suggestions = computed(() => props.paginated ? matches.value.slice((page.value - 1) * pageSize, page.value * pageSize) : matches.value.slice(0, pageSize))
const tagMode = computed(() => props.multiple && props.appearance !== 'select')
const inputValue = computed(() => tagMode.value || (focused.value && editing.value) ? query.value : props.multiple ? model.value.join('、') : model.value[0] || '')
const canAdd = computed(() => props.allowCustom && query.value.trim() && !model.value.includes(query.value.trim()) && !matches.value.includes(query.value.trim()))
function positionPanel() {
  const rect = control.value?.getBoundingClientRect()
  if (!rect) return
  const below = window.innerHeight - rect.bottom - 16
  opensAbove.value = below < 240 && rect.top > Math.max(below, 240)
  panelHeight.value = Math.max(120, Math.min(320, opensAbove.value ? rect.top - 16 : below))
}
function close() { focused.value = false; activeIndex.value = -1 }
onClickOutside(field, close)
useEventListener('resize', () => { if (focused.value) positionPanel() })
watch(query, () => { page.value = 1; activeIndex.value = -1 })
watch(pages, total => { page.value = Math.min(page.value, total) })
watch(page, () => { activeIndex.value = -1 })
watch([query, focused], ([value, open], _, cleanup) => {
  const request = ++generation
  if (!props.search || !open) return
  loading.value = true; failed.value = false
  const timer = setTimeout(async () => {
    try { const found = await props.search!(value.trim()); if (request === generation) results.value = found }
    catch { if (request === generation) { results.value = []; failed.value = true } }
    finally { if (request === generation) loading.value = false }
  }, 200)
  cleanup(() => { clearTimeout(timer); generation++ })
})
function open() {
  if (!focused.value) {
    query.value = ''; editing.value = false; activeIndex.value = -1; page.value = 1
    focused.value = true; positionPanel()
  }
}
function focusControl() { open(); void nextTick(() => input.value?.focus()) }
function onFocus() { open(); if (!tagMode.value) input.value?.select() }
function onInput(event: Event) {
  query.value = (event.target as HTMLInputElement).value
  editing.value = true
  if (!focused.value) { focused.value = true; positionPanel() }
}
function remove(value: string) { model.value = model.value.filter(item => item !== value) }
function choose(value: string) {
  if (props.multiple && model.value.includes(value)) remove(value)
  else {
    const items = value.split(/[、,，;；]/).map(item => item.trim()).filter(Boolean)
    model.value = props.multiple ? [...new Set([...model.value, ...items])].slice(0, 50) : items.slice(0, 1)
  }
  query.value = ''; editing.value = false; activeIndex.value = -1
  if (!props.multiple) close()
  else { input.value?.focus(); void nextTick(positionPanel) }
}
function commit() {
  const value = query.value.trim()
  if (!value) return
  if (matches.value.includes(value)) choose(value)
  else if (props.allowCustom && !loading.value && !props.optionsLoading && !matches.value.length) choose(value)
}
function keydown(event: KeyboardEvent) {
  if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
    event.preventDefault(); open()
    const count = suggestions.value.length
    if (count) activeIndex.value = event.key === 'ArrowDown' ? (activeIndex.value + 1) % count : (activeIndex.value < 0 ? count - 1 : (activeIndex.value - 1 + count) % count)
    void nextTick(() => document.getElementById(`${props.id}-option-${activeIndex.value}`)?.scrollIntoView({ block: 'nearest' }))
  } else if (event.key === 'Enter') {
    event.preventDefault()
    const value = suggestions.value[activeIndex.value]
    if (focused.value && value) choose(value)
    else if (!focused.value) focusControl()
    else commit()
  } else if (event.key === 'Escape') {
    event.preventDefault(); event.stopPropagation(); close(); query.value = ''; editing.value = false
    if (tagMode.value) void nextTick(() => document.getElementById(`${props.id}-add`)?.focus())
  }
}
function leave(event: FocusEvent) {
  if (event.relatedTarget && !(event.currentTarget as HTMLElement).contains(event.relatedTarget as Node)) close()
}
defineExpose({ commit })
</script>

<template>
  <div ref="field" class="choice-field" :class="{ 'choice-inline': inline, 'choice-open': focused }" @focusout="leave">
    <label :for="tagMode ? `${id}-add` : id">{{ label }}</label>
    <div class="choice-control-wrap">
      <div ref="control" class="choice-control" :class="{ 'has-values': model.length, 'is-multiple': multiple, 'tag-control': tagMode }" @click="focusControl">
        <Search v-if="!tagMode && !model.length" class="search-icon" :size="16" aria-hidden="true" />
        <span v-for="item in tagMode ? model : []" :key="item" class="selected-tag"><span>{{ item }}</span><button type="button" :aria-label="`移除${item}`" @click.stop="remove(item)"><X :size="13" /></button></span>
        <input v-if="!tagMode" :id="id" ref="input" :value="inputValue" :placeholder="model.length ? (focused && multiple ? '继续搜索' : '') : placeholder || '搜索并选择'" maxlength="100" autocomplete="off" role="combobox" aria-autocomplete="list" aria-haspopup="listbox" :aria-describedby="hint ? `${id}-hint` : undefined" :aria-expanded="focused" :aria-controls="focused ? `${id}-options` : undefined" :aria-activedescendant="focused && activeIndex >= 0 ? `${id}-option-${activeIndex}` : undefined" @focus="onFocus" @input="onInput" @keydown="keydown" />
        <button v-if="!tagMode && !multiple && model.length" class="clear-choice" type="button" :aria-label="`清除${label.replace(/\s*\*$/, '')}`" @click.stop="model = []; query = ''; editing = false; close()"><X :size="14" /></button>
        <button v-if="!tagMode" class="expand-choice" type="button" :aria-label="`${focused ? '收起' : '展开'}${label.replace(/\s*\*$/, '')}选项`" :aria-expanded="focused" @click.stop="focused ? close() : focusControl()"><ChevronDown :size="17" :class="{ rotated: focused }" /></button>
        <button v-if="tagMode" :id="`${id}-add`" class="add-choice-trigger" type="button" :aria-label="`添加${label.replace(/\s*\*$/, '')}`" aria-haspopup="listbox" :aria-expanded="focused" :aria-controls="focused ? `${id}-options` : undefined" @click.stop="focused ? close() : focusControl()"><Plus :size="16" />添加</button>
      </div>
      <div v-if="focused" class="suggestions" :class="{ above: opensAbove }" :style="{ maxHeight: `${panelHeight}px` }">
        <div v-if="tagMode" class="dropdown-search"><Search :size="16" aria-hidden="true" /><input :id="id" ref="input" :value="query" :placeholder="placeholder || '搜索并选择'" maxlength="100" autocomplete="off" role="combobox" :aria-label="label" aria-autocomplete="list" aria-haspopup="listbox" :aria-expanded="focused" :aria-controls="`${id}-options`" :aria-activedescendant="activeIndex >= 0 ? `${id}-option-${activeIndex}` : undefined" @input="onInput" @keydown="keydown" /></div>
        <p v-if="loading || optionsLoading" role="status">{{ search ? '正在搜索院校…' : '正在加载专业选项…' }}</p>
        <p v-else-if="optionsError" role="status">{{ optionsError }} <button type="button" class="retry" @click="emit('retry')">重新加载</button></p>
        <p v-else-if="failed" role="status">{{ allowCustom ? '搜索暂不可用，可输入完整名称后添加。' : '搜索暂不可用，请稍后重试。' }}</p>
        <div :id="`${id}-options`" class="choice-options" :class="{ 'choice-grid': paginated, 'region-grid': paginated && choiceLayout === 'regions' }" role="listbox" :aria-label="`${label}选项`" :aria-multiselectable="multiple" :aria-busy="loading || optionsLoading">
          <template v-if="!loading && !optionsLoading && !optionsError && !failed"><button v-for="(item, index) in suggestions" :id="`${id}-option-${index}`" :key="item" type="button" role="option" tabindex="-1" class="choice-option" :class="{ chosen: model.includes(item), highlighted: activeIndex === index }" :aria-selected="model.includes(item)" @mousedown.prevent @click="choose(item)"><span>{{ item }}</span><Check v-if="model.includes(item)" :size="14" aria-hidden="true" /></button></template>
        </div>
        <p v-if="!loading && !optionsLoading && !optionsError && !failed && !suggestions.length">{{ allowCustom ? '暂无匹配项，可输入完整名称后添加。' : '暂无匹配项，请更换关键词。' }}</p>
        <button v-if="canAdd" type="button" class="add-choice" @mousedown.prevent @click="choose(query.trim())"><Plus :size="15" /><span>使用“{{ query.trim() }}”</span></button>
        <div v-if="paginated && matches.length && !loading && !optionsLoading && !optionsError" class="choice-pagination" :aria-label="`${label}分页`"><small aria-live="polite">{{ matches.length }} 项 · {{ page }}/{{ pages }} 页</small><div><button type="button" :disabled="page <= 1" @click="page--"><ChevronLeft :size="14" />上一页</button><button type="button" :disabled="page >= pages" @click="page++">下一页<ChevronRight :size="14" /></button></div></div>
      </div>
    </div>
    <small v-if="hint" :id="`${id}-hint`" class="choice-hint">{{ hint }}</small>
  </div>
</template>

<style scoped>
.choice-field{display:grid;gap:.35rem;min-width:0;position:relative}.choice-field>label{font-size:14px;font-weight:650;color:#583879;line-height:1.6}.choice-control-wrap{position:relative;min-width:0}.choice-open{z-index:12}.choice-control{display:flex;flex-wrap:wrap;align-items:center;gap:5px;min-height:40px;padding:4px 9px;border:1px solid #dec9ed;border-radius:10px;background:#fff;cursor:text}.choice-control:not(.tag-control):focus-within{border-color:#ad6bce;box-shadow:0 0 0 2px #bb83dc1a}.search-icon{color:#a98db9;flex:none}.choice-control input{flex:1;min-width:60px;width:0;border:0;outline:0;background:transparent;padding:4px 0;font-size:14px;color:#583879;line-height:1.6;height:28px}.choice-control input::placeholder{color:#a58bb4}.is-multiple.has-values:not(:focus-within) input{min-width:12px;flex-basis:12px}.selected-tag{display:inline-flex;align-items:center;gap:5px;max-width:calc(100% - 24px);padding:3px 7px;border-radius:6px;background:#f0e1f9;color:#754493;font-size:14px;line-height:1.5;overflow-wrap:anywhere}.selected-tag>span{min-width:0}.selected-tag button{display:flex;flex:none;color:#9c69b6}.expand-choice,.clear-choice{display:flex;align-items:center;justify-content:center;flex:none;padding:4px;color:#a17ab7;cursor:pointer}.expand-choice{margin-left:auto}.expand-choice svg{transition:transform .15s}.expand-choice svg.rotated{transform:rotate(180deg)}.suggestions{position:absolute;inset-inline:0;top:calc(100% + 5px);z-index:30;overflow-y:auto;overscroll-behavior:contain;background:#fffcff;border:1px solid #e4cfef;border-radius:11px;padding:8px;box-shadow:0 10px 28px #67348924}.suggestions.above{top:auto;bottom:calc(100% + 5px)}.choice-options{display:grid;gap:4px}.choice-option{display:flex;align-items:center;justify-content:space-between;gap:6px;width:100%;padding:8px 9px;border:1px solid transparent;border-radius:7px;color:#714690;font-size:14px;text-align:left;min-width:0;cursor:pointer}.choice-option span{overflow-wrap:anywhere}.choice-option svg{flex:none}.choice-option:hover,.choice-option.highlighted{background:#f0e1fa}.choice-option.chosen{border-color:#dac0ec;background:#f6ecfc;color:#703893}.choice-grid{grid-template-columns:repeat(3,minmax(0,1fr))}.region-grid{grid-template-columns:repeat(6,minmax(0,1fr))}.region-grid .choice-option{justify-content:center;padding:7px 3px}.choice-pagination{display:flex;align-items:center;justify-content:space-between;gap:6px;border-top:1px solid #eee1f6;margin-top:7px;padding-top:7px}.choice-pagination>div{display:flex;gap:5px}.choice-pagination button{display:inline-flex;align-items:center;font-size:12px;padding:4px 5px;border:1px solid #e6d6ef;border-radius:5px;color:#795391;background:#fffaff}.choice-pagination button:disabled{opacity:.4;cursor:default}.suggestions p,.choice-hint,.choice-pagination small{font-size:12px;color:#937ba2;line-height:1.6;font-weight:400}.suggestions p{padding:5px}.retry{text-decoration:underline;color:#795391}.add-choice{display:flex;align-items:center;gap:5px;padding:8px;color:#8a48ac;font-size:13px;text-align:left;overflow-wrap:anywhere}.add-choice span{min-width:0}.choice-inline{grid-template-columns:128px minmax(0,1fr);column-gap:12px;align-items:start}.choice-inline>label{padding-top:9px}.choice-inline .choice-hint{grid-column:2}button:focus-visible{outline:2px solid #b07bd0;outline-offset:2px}@media(max-width:600px){.choice-inline{grid-template-columns:1fr}.choice-inline>label{padding-top:0}.choice-inline .choice-hint{grid-column:1}.choice-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.region-grid{grid-template-columns:repeat(4,minmax(0,1fr))}.choice-pagination{flex-wrap:wrap}}

.choice-control.tag-control{min-height:40px;padding:0;gap:8px;background:transparent;border:0;border-radius:0;cursor:default}
.tag-control .selected-tag{min-height:38px;gap:8px;padding:7px 12px;border-radius:12px;font-size:14px;background:#f0e1f9;color:#714091}
.tag-control .selected-tag button{color:#8852a6}
.add-choice-trigger{display:inline-flex;align-items:center;justify-content:center;gap:5px;min-height:38px;padding:7px 12px;border:1px solid #e7d9f1;border-radius:12px;color:#8b63a3;background:#fff;font-size:14px;cursor:pointer}
.add-choice-trigger:hover{border-color:#c49bda;background:#fdf9ff}
.dropdown-search{display:flex;align-items:center;gap:7px;padding:0 10px;margin-bottom:7px;border:1px solid #e7d5f1;border-radius:8px;background:#fff;color:#a387b5}
.dropdown-search input{width:100%;min-width:0;outline:0;border:0;background:transparent;font:inherit;font-size:14px;padding:9px 0;color:#583879}
.dropdown-search:focus-within{border-color:#b780d1}
</style>
