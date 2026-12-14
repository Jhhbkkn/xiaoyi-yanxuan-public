<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { BookOpen, Building2, CalendarDays, Camera, Check, ChevronRight, Clock3, GraduationCap, Heart, Layers3, LockKeyhole, MapPin, Pencil, Scale, Sparkles, Target, UserRound } from '@lucide/vue'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import ProfileChoices from '@/components/ProfileChoices.vue'
import { getSchoolPage, getMajorOptions, type MajorOption } from '@/api/preview'
import { avatarInfo, loadProfile, presetAvatars, profileState, saveProfile, type Profile } from '@/stores/profile'
import { auth } from '@/stores/auth'
import { RouterLink } from 'vue-router'
import EmailRecoveryStatus from '@/components/EmailRecoveryStatus.vue'
import ProfileAccountTools from '@/components/ProfileAccountTools.vue'

const regions = ['北京', '天津', '河北', '山西', '内蒙古', '辽宁', '吉林', '黑龙江', '上海', '江苏', '浙江', '安徽', '福建', '江西', '山东', '河南', '湖北', '湖南', '广东', '广西', '海南', '重庆', '四川', '贵州', '云南', '西藏', '陕西', '甘肃', '青海', '宁夏', '新疆', '香港', '澳门', '台湾']
async function searchSchools(query: string) { return (await getSchoolPage(1, query, '', 'name')).records.map(school => school.name) }
const majorOptions = ref<MajorOption[]>([])
const majorsLoading = ref(false)
const majorsError = ref('')
const majorNames = computed(() => majorOptions.value.map(option => option.name))
const majorAliases = computed(() => Object.fromEntries(majorOptions.value.map(option => [option.name, option.aliases])))
async function loadMajorOptions() {
  if (majorsLoading.value) return
  majorsLoading.value = true; majorsError.value = ''
  try { majorOptions.value = await getMajorOptions() }
  catch { majorsError.value = '专业选项暂时加载失败，请重试，也可直接填写专业名称。' }
  finally { majorsLoading.value = false }
}
const schoolPicker = ref<InstanceType<typeof ProfileChoices>>()
const majorPicker = ref<InstanceType<typeof ProfileChoices>>()
const targetSchoolPicker = ref<InstanceType<typeof ProfileChoices>>()
const profile = computed(() => profileState.value)
const editing = ref(false)
const section = ref<'basic' | 'academic' | 'goal'>('basic')
const editingAvatar = ref(false)
const form = reactive<Profile>({
  nickname:'', motto:'', gender:'', birthYear:'', avatar:'auto', fallbackAvatar:'',
  school:'', major:'', identity:'', degree:'', educationType:'', graduation:'',
  examYear:'', applyType:'', studyMode:'', targetMajor:[], targetRegion:[], targetSchool:[],
})
const chosenAvatar = ref('auto')
const error = ref('')
const displayName = computed(() => profile.value?.nickname.trim() || '追光的考研人')
const words = ['不必羡慕别人的进度，你只需要坚定地走好自己的每一步。','每一份认真积累，都会成为未来的底气。','慢慢来，也是在前进。今天的努力值得被看见。','把目标写在心里，把行动放在今天。','愿你在自己的节奏里，遇见更好的自己。','每一个小小的进步，都在靠近理想的远方。','认真走过的每一步，都是你独一无二的答案。']
const dailyWord = computed(() => { const d = new Date(); return words[Math.floor(Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / 86400000) % words.length] })
const currentYear = new Date().getFullYear()
const approximateAge = computed(() => profile.value?.birthYear ? currentYear - Number(profile.value.birthYear) : null)
onMounted(() => { if (!profileState.loading) void loadProfile() })
watch(() => auth.user?.id, () => { editing.value = false; editingAvatar.value = false; error.value = '' })
const hasUndergraduate = (degree?: string) => ['本科', '硕士研究生', '博士研究生'].includes(degree || '')
const educationTypeOptions = ['普通本科', '专升本', '自考本科', '成人教育本科', '其他']
const academicSchool = computed({ get: () => form.school ? [form.school] : [], set: (values: string[]) => { form.school = values[0] || '' } })
const examYearOptions = computed(() => {
  const years = Array.from({ length: 6 }, (_, index) => String(currentYear + index + 1))
  if (/^\d{4}$/.test(form.examYear) && !years.includes(form.examYear)) years.push(form.examYear)
  return years.sort()
})
const graduationLabel = computed(() => form.identity === '在校生' ? '预计毕业年份' : '实际毕业年份')
const academic = computed(() => [
  { label:'当前身份', value:profile.value?.identity, icon:UserRound },
  { label:'就读/毕业院校', value:profile.value?.school, icon:Building2 },
  { label:'所学专业', value:profile.value?.major, icon:BookOpen },
  { label:'学历层次', value:profile.value?.degree, icon:Layers3 },
  ...(hasUndergraduate(profile.value?.degree) ? [{ label:'本科教育类型', value:profile.value?.educationType, icon:GraduationCap }] : []),
  { label: profile.value?.identity === '在校生' ? '预计毕业年份' : '实际毕业年份', value: formatYear(profile.value?.graduation), icon:GraduationCap },
])
const goals = computed(() => [
  { label:'考研年份', value:profile.value?.examYear === '暂未确定' ? '暂未确定' : formatYear(profile.value?.examYear), icon:CalendarDays },
  { label:'报考类型', value:profile.value?.applyType, icon:Layers3 },
  { label:'学习方式', value:profile.value?.studyMode, icon:GraduationCap },
  { label:'目标专业', value:profile.value?.targetMajor.join('、'), icon:BookOpen },
  { label:'意向地区', value:profile.value?.targetRegion.join('、'), icon:MapPin },
  { label:'目标院校', value:profile.value?.targetSchool.join('、'), icon:Target },
])
function formatYear(value?: string) { return value ? (value.endsWith('年') ? value : `${value}年`) : '' }
function openEdit(which: 'basic' | 'academic' | 'goal') {
  if (!profile.value || profileState.loading || profileState.saving) return
  Object.assign(form, profile.value, { targetMajor: [...profile.value.targetMajor], targetRegion: [...profile.value.targetRegion], targetSchool: [...profile.value.targetSchool] })
  form.graduation = form.graduation.replace(/年$/, '')
  form.examYear = form.examYear.replace(/年$/, '')
  error.value = ''
  section.value = which
  editing.value = true
  if (which === 'goal' && !majorOptions.value.length) void loadMajorOptions()
}
function onDegreeChange() {
  if (!hasUndergraduate(form.degree)) form.educationType = ''
}
async function save() {
  error.value = ''
  if (form.birthYear && (!/^\d{4}$/.test(form.birthYear) || Number(form.birthYear) < currentYear - 120 || Number(form.birthYear) > currentYear)) { error.value = `出生年份请填写 ${currentYear - 120}–${currentYear} 之间的四位年份，或留空。`; return }
  schoolPicker.value?.commit(); majorPicker.value?.commit(); targetSchoolPicker.value?.commit()
  if (form.graduation && (!/^\d{4}$/.test(form.graduation) || Number(form.graduation) < 1900 || Number(form.graduation) > currentYear + 20)) { error.value = `毕业年份请填写 1900–${currentYear + 20} 之间的四位年份。`; return }
  if (section.value === 'goal' && (!/^\d{4}$/.test(form.examYear) || !form.applyType || !form.studyMode)) { error.value = '请选择考研年份、报考类型和学习方式。'; return }
  if (!hasUndergraduate(form.degree) || !educationTypeOptions.includes(form.educationType)) form.educationType = ''
  if (!await saveProfile({ ...form, nickname: form.nickname.trim(), motto: form.motto.trim() })) { error.value = profileState.error || '资料尚未保存，请重试。'; return }
  editing.value = false
}
function openAvatar() { if (!profile.value || profileState.loading || profileState.saving) return; chosenAvatar.value = profile.value.avatar; error.value = ''; editingAvatar.value = true }
async function saveAvatar() {
  if (!profile.value) return
  error.value = ''
  if (!await saveProfile({ ...profile.value, avatar: chosenAvatar.value })) { error.value = profileState.error || '头像尚未保存，请重试。'; return }
  editingAvatar.value = false
}
function preventWhileSaving(event: Event) { if (profileState.saving) event.preventDefault() }
</script>

<template>
  <div v-if="!profile" class="page-shell pt-5"><ProfileAccountTools /></div>
  <EmailRecoveryStatus />
  <div v-if="profileState.loading" class="profile-state page-shell" role="status">正在加载个人资料…</div>
  <div v-else-if="!profile" class="profile-state page-shell"><p role="alert">{{ profileState.error || '暂时无法加载个人资料。' }}</p><button type="button" @click="loadProfile">重新加载</button><RouterLink to="/login">重新登录</RouterLink></div>
  <div v-else class="profile-page"><div class="profile-shell">
    <section class="profile-hero">
      <div class="identity-area"><button class="avatar-button" type="button" aria-label="更换头像" @click="openAvatar"><span class="avatar"><img v-if="avatarInfo.src" :src="avatarInfo.src" alt="" /><span v-else>{{ avatarInfo.text }}</span></span><span class="camera"><Camera :size="15" /></span></button>
        <div class="identity-copy"><h1>{{ displayName }} <button type="button" aria-label="编辑个人资料" @click="openEdit('basic')"><Pencil :size="18" /></button></h1><p>“{{ profile.motto || '慢慢来，也是在前进。' }}”</p><div class="chips"><span v-if="profile.identity"><UserRound :size="15" />{{ profile.identity }}</span><span v-if="profile.examYear"><GraduationCap :size="15" />{{ profile.examYear === '暂未确定' ? '考研年份待定' : `${profile.examYear}考研` }}</span><span v-if="profile.degree"><Layers3 :size="15" />{{ [profile.degree, profile.educationType].filter(Boolean).join(' · ') }}</span><span v-if="profile.gender || approximateAge !== null"><UserRound :size="15" />{{ [profile.gender, approximateAge !== null ? `约${approximateAge}岁` : ''].filter(Boolean).join(' · ') }}</span><span v-if="!profile.identity && !profile.examYear && !profile.degree && !profile.gender && approximateAge === null">完善资料，开启你的择校旅程</span></div></div>
      </div>
      <div class="welcome-copy"><h2>☀ 你好，欢迎回来！</h2><p>今天也向理想的学校靠近了一步。</p><button type="button" @click="openEdit('basic')">编辑个人资料 <ChevronRight :size="16" /></button><ProfileAccountTools /></div>
      <img class="mascot" src="/brand/profile/xiaoyi.png" alt="" aria-hidden="true" />
    </section>
    <p class="privacy-note"><LockKeyhole :size="14" />个人资料随当前账号保存，登录后可在不同设备查看。</p>
    <p v-if="profileState.notice" class="profile-notice" role="status">{{ profileState.notice }}</p>
    <p v-if="profileState.migrationError" class="profile-notice" role="alert">{{ profileState.migrationError }} <button type="button" @click="loadProfile">重试同步</button></p>
    <p v-if="profileState.error && !editing && !editingAvatar" class="error" role="alert">{{ profileState.error }} <RouterLink to="/login">重新登录</RouterLink></p>
    <div class="top-grid"><section class="info-card"><div class="card-title"><h2><GraduationCap />我的学业档案</h2><button @click="openEdit('academic')">编辑</button></div><dl class="info-list"><div v-for="item in academic" :key="item.label"><dt><component :is="item.icon" :size="17" />{{ item.label }}</dt><dd>{{ item.value || '未填写' }}</dd></div></dl></section>
      <section class="info-card"><div class="card-title"><h2><Target />我的考研目标</h2><button @click="openEdit('goal')">编辑</button></div><dl class="info-list"><div v-for="item in goals" :key="item.label"><dt><component :is="item.icon" :size="17" />{{ item.label }}</dt><dd>{{ item.value || '未填写' }}</dd></div></dl></section>
      <section class="info-card quote-card"><div class="card-title"><h2><Sparkles />研途寄语 · 今日能量</h2></div><div class="quote-paper"><span class="quote-mark">“</span><p>{{ dailyWord }}</p><span class="quote-sign">—— 小怡陪你一起努力</span></div><div class="books" aria-hidden="true">📚</div></section></div>
    <section class="info-card tools-card"><div class="card-title"><h2><Layers3 />我的考研工具</h2></div><div class="quick-links">
      <RouterLink to="/favorites"><Heart /><span><strong>我的收藏</strong><small>收藏的院校和专业</small></span><ChevronRight /></RouterLink>
      <RouterLink to="/compare"><Scale /><span><strong>我的对比</strong><small>保存的院校对比方案</small></span><ChevronRight /></RouterLink>
      <RouterLink to="/selection-records"><Target /><span><strong>我的择校记录</strong><small>历次智能推荐方案</small></span><ChevronRight /></RouterLink>
      <RouterLink to="/browsing-history"><Clock3 /><span><strong>我的浏览记录</strong><small>最近查看的院校和专业 · 登录后随账号保存</small></span><ChevronRight /></RouterLink>
    </div></section>
  </div>
  <Dialog v-model:open="editing"><DialogContent class="profile-dialog" :show-close-button="!profileState.saving" @escape-key-down="preventWhileSaving" @interact-outside="preventWhileSaving"><DialogTitle>{{ section === 'basic' ? '编辑个人资料' : section === 'academic' ? '编辑学业档案' : '编辑考研目标' }}</DialogTitle><DialogDescription>{{ section === 'goal' ? '保存你的长期目标，带 * 的项目为必填，后续可随时调整。' : '资料随账号保存，可按实际情况填写。' }}</DialogDescription><form class="edit-form" @submit.prevent="save"><fieldset :disabled="profileState.saving" class="profile-fields">
    <template v-if="section === 'basic'"><label>昵称<input v-model="form.nickname" maxlength="30" placeholder="请输入昵称" /></label><label>个性签名<input v-model="form.motto" maxlength="80" placeholder="写一句鼓励自己的话" /></label><div class="form-row"><label>性别（选填）<select aria-label="性别" v-model="form.gender"><option value="">不填写</option><option>女</option><option>男</option><option>其他</option></select></label><label>出生年份（选填）<input v-model="form.birthYear" inputmode="numeric" maxlength="4" placeholder="例如：2004" /><small>年龄按出生年份估算。</small></label></div></template>
    <template v-else-if="section === 'academic'">
      <label>当前身份<select aria-label="当前身份" v-model="form.identity"><option value="">请选择当前身份</option><option>在校生</option><option>已毕业</option><option>在职</option></select></label>
      <ProfileChoices ref="schoolPicker" id="academic-school" v-model="academicSchool" label="就读/毕业院校" placeholder="搜索院校名称" :multiple="false" :search="searchSchools" hint="搜索并选择院校；未收录的院校可填写全称后添加。" />
      <div class="form-row"><label>所学专业<input v-model="form.major" maxlength="100" placeholder="请输入所学专业名称" /></label><label>学历层次<select aria-label="学历层次" v-model="form.degree" @change="onDegreeChange"><option value="">请选择学历层次</option><option>专科</option><option>本科</option><option>硕士研究生</option><option>博士研究生</option><option>其他</option></select></label></div>
      <label v-if="hasUndergraduate(form.degree)">本科教育类型（选填）<select aria-label="本科教育类型" v-model="form.educationType"><option value="">不填写</option><option v-for="item in educationTypeOptions" :key="item">{{ item }}</option></select><small>用于补充本科教育背景，辅助核查报考资格。</small></label>
      <label>{{ graduationLabel }}<input v-model="form.graduation" :aria-label="graduationLabel" inputmode="numeric" maxlength="4" placeholder="例如：2028" /><small>在校生填写真实的预计毕业年份，已毕业或在职填写实际毕业年份。</small></label>
    </template>
    <template v-else>
      <div class="form-row"><label>考研年份 *<select aria-label="考研年份" v-model="form.examYear" required><option value="" disabled>请选择考研年份</option><option v-for="year in examYearOptions" :key="year" :value="year">{{ year }}年</option></select></label><label>报考类型 *<select aria-label="报考类型" v-model="form.applyType" required><option value="" disabled>请选择报考类型</option><option>学硕</option><option>专硕</option><option>学硕/专硕</option></select></label></div>
      <label>学习方式 *<select aria-label="学习方式" v-model="form.studyMode" required><option value="" disabled>请选择学习方式</option><option>全日制</option><option>非全日制</option></select></label>
      <ProfileChoices ref="majorPicker" id="target-majors" v-model="form.targetMajor" label="目标专业（建议填写，可多选）" placeholder="搜索专业名称或代码，如计算机、大数据" :options="majorNames" :aliases="majorAliases" paginated :options-loading="majorsLoading" :options-error="majorsError" @retry="loadMajorOptions" hint="可多选，按名称或代码搜索，也可填写其他专业后添加。" />
      <ProfileChoices id="target-regions" v-model="form.targetRegion" label="意向地区（建议填写，可多选）" placeholder="搜索省份或地区" :options="regions" :allow-custom="false" paginated choice-layout="regions" />
      <ProfileChoices ref="targetSchoolPicker" id="target-schools" v-model="form.targetSchool" label="目标院校（选填，可多选）" placeholder="搜索并添加多所意向院校" :search="searchSchools" />
    </template>
    <p v-if="error" class="error" role="alert">{{ error }}</p><div class="form-actions"><button type="button" class="cancel" @click="editing=false">取消</button><button type="submit" class="primary">{{ profileState.saving ? '正在保存…' : '保存资料' }}</button></div></fieldset></form></DialogContent></Dialog>
  <Dialog v-model:open="editingAvatar"><DialogContent class="profile-dialog" :show-close-button="!profileState.saving" @escape-key-down="preventWhileSaving" @interact-outside="preventWhileSaving"><DialogTitle>选择头像</DialogTitle><DialogDescription>使用文字头像或选择系统头像，头像随账号保存。</DialogDescription><fieldset class="avatar-options" :disabled="profileState.saving"><button type="button" class="avatar-option" :class="{selected:chosenAvatar==='auto'}" :aria-pressed="chosenAvatar==='auto'" @click="chosenAvatar='auto'"><span class="option-text">{{ profile.nickname ? Array.from(profile.nickname.trim()).slice(-2).join('') : '自动' }}</span><small>默认头像</small><Check v-if="chosenAvatar==='auto'" :size="16" /></button><button v-for="item in presetAvatars" :key="item.id" type="button" class="avatar-option" :class="{selected:chosenAvatar===item.id}" :aria-pressed="chosenAvatar===item.id" @click="chosenAvatar=item.id"><img :src="`/brand/profile/avatars/${item.id}.png`" alt="" /><small>{{ item.label }}</small><Check v-if="chosenAvatar===item.id" :size="16" /></button></fieldset><p v-if="error" class="error" role="alert">{{ error }}</p><div class="form-actions"><button type="button" class="cancel" :disabled="profileState.saving" @click="editingAvatar=false">取消</button><button type="button" class="primary" :disabled="profileState.saving" @click="saveAvatar">{{ profileState.saving ? '正在保存…' : '保存头像' }}</button></div></DialogContent></Dialog>
  </div>
</template>
<style scoped>
.profile-fields { border: 0; padding: 0; margin: 0; min-width: 0; display: contents; }
@media (max-width: 700px) {
  .profile-hero .welcome-copy { width: 60%; }
}
.profile-state { padding-block: 4rem; color: #77588c; }
.profile-state button, .profile-state a, .profile-notice button { margin-right: 1rem; text-decoration: underline; }
.profile-notice { margin: 0 0 1rem; color: #77588c; font-size: .85rem; line-height: 1.7; overflow-wrap: anywhere; }
button:disabled { opacity: .6; cursor: wait; }
fieldset.avatar-options { border: 0; margin: 0; padding: 0; min-width: 0; }
.profile-page{min-height:80vh;background:#f8f2fd url('/brand/schools-campus-background.png') center top / 100% auto no-repeat;color:#553576;padding:2rem 1.5rem 4rem}.profile-shell{max-width:1440px;margin:auto}.profile-hero{position:relative;min-height:225px;border-radius:1.35rem;background:linear-gradient(110deg,#fbf5ff 4%,#f0dffb 100%);display:flex;align-items:center;overflow:hidden;padding:2rem;box-shadow:0 10px 25px #7050960d}.identity-area{display:flex;align-items:center;gap:1.5rem;min-width:0;width:48%;z-index:1}.avatar-button{position:relative;flex:none}.avatar{width:112px;height:112px;display:grid;place-items:center;border-radius:50%;border:5px solid white;background:#e9d5fa;color:#8045ad;font-size:1.8rem;font-weight:800;overflow:hidden;box-shadow:0 4px 12px #855bb52b}.avatar img{width:100%;height:100%;object-fit:cover}.camera{position:absolute;bottom:1px;right:0;display:grid;place-items:center;width:31px;height:31px;border-radius:50%;color:white;background:#a666d0;border:2px solid white}.identity-copy{min-width:0}.identity-copy h1{font-size:clamp(1.35rem,2.2vw,2rem);font-weight:800;overflow-wrap:anywhere;color:#4e2770}.identity-copy h1 button{color:#b17cdb;vertical-align:middle}.identity-copy p,.welcome-copy p{color:#786588;font-size:.9rem;margin:.55rem 0}.chips{display:flex;flex-wrap:wrap;gap:.4rem;margin-top:1rem}.chips span{display:inline-flex;align-items:center;gap:.25rem;background:#f1e4fa;color:#72419a;border-radius:2rem;padding:.35rem .65rem;font-size:.75rem}.welcome-copy{border-left:1px solid #e8d7f2;padding-left:2rem;position:relative;z-index:1;width:32%}.welcome-copy h2{font-size:1.25rem;font-weight:800;color:#542675}.welcome-copy button{display:inline-flex;align-items:center;margin-top:.75rem;border:1px solid #c08be7;border-radius:2rem;padding:.45rem .85rem;color:#8250b0;background:#ffffff88;font-size:.8rem;font-weight:700}.mascot{position:absolute;right:3%;bottom:-75px;height:116%;max-width:26%;object-fit:contain;object-position:bottom}.privacy-note{display:flex;align-items:center;gap:.35rem;margin:.6rem .3rem 1rem;color:#8d7b9b;font-size:.74rem}.top-grid{display:grid;grid-template-columns:1fr 1fr 1.1fr;gap:1rem}.tools-card{margin-top:1rem}.tools-card .quick-links{grid-template-columns:repeat(4,minmax(0,1fr))}.info-card{position:relative;min-width:0;border-radius:1.3rem;background:rgba(255,255,255,.91);border:1px solid #eee3f8;padding:1.35rem;box-shadow:0 8px 20px #7450950c}.card-title{display:flex;justify-content:space-between;align-items:center;gap:.5rem}.card-title h2{display:flex;align-items:center;gap:.5rem;color:#522678;font-size:1.05rem;font-weight:800}.card-title h2 svg{width:21px;height:21px;color:#b768d1}.card-title button{color:#8251aa;font-size:.8rem;font-weight:700}.info-list{margin-top:.9rem}.info-list>div{display:flex;justify-content:space-between;gap:.7rem;align-items:center;border-bottom:1px solid #eee6f4;padding:.7rem .25rem;font-size:.85rem}.info-list>div:last-child{border:0}.info-list dt{display:flex;align-items:center;gap:.5rem;white-space:nowrap}.info-list dt svg{color:#b26bd3}.info-list dd{color:#675476;text-align:right;overflow-wrap:anywhere}.quote-card{overflow:hidden;background:linear-gradient(120deg,#fff,#f5eafa)}.quote-paper{position:relative;background:#fffafed9;margin:1.3rem .3rem .2rem;padding:1.4rem 1.1rem;border-radius:1rem;transform:rotate(-2deg);box-shadow:0 6px 18px #9774af1f;min-height:150px;display:flex;flex-direction:column;justify-content:center}.quote-mark{font-size:2rem;line-height:1;color:#c69ae6;font-weight:800}.quote-paper p{font-size:1.08rem;line-height:1.6;font-weight:750;color:#6b3891;text-align:center}.quote-sign{font-size:.75rem;text-align:right;margin-top:1rem}.books{position:absolute;left:.5rem;bottom:.2rem;font-size:2rem}.quick-links{display:grid;grid-template-columns:1fr 1fr;gap:.6rem;margin-top:1rem}.quick-links>a{display:flex;align-items:center;gap:.6rem;background:#faf4fd;padding:.8rem;border-radius:.8rem;min-width:0}.quick-links svg{color:#b466d0;flex-shrink:0;width:21px}.quick-links>a>svg:last-child{margin-left:auto;width:16px}.quick-links span{min-width:0}.quick-links strong,.quick-links small{display:block}.quick-links strong{font-size:.85rem;color:#643489}.quick-links small{font-size:.7rem;color:#9884a7;margin-top:.2rem}:global(.profile-dialog){width:min(680px,calc(100vw - 2rem));max-width:680px;max-height:min(90dvh,780px);overflow-y:auto;color:#583879}.edit-form{display:grid;gap:.85rem}.edit-form label{display:grid;gap:.35rem;font-size:.82rem;font-weight:700}.edit-form label small{color:#9b87a8;font-size:.7rem;font-weight:500;line-height:1.45}.edit-form input,.edit-form select{width:100%;padding:.7rem .8rem;background:#fdfaff;border:1px solid #e3d4ed;border-radius:.6rem;color:#583879}.edit-form select{appearance:none;padding-right:2.5rem;background-image:url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='18' height='18' viewBox='0 0 24 24' fill='none' stroke='%23795391' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='m6 9 6 6 6-6'/%3E%3C/svg%3E");background-repeat:no-repeat;background-position:right .9rem center;background-size:1rem}.edit-form input:focus,.edit-form select:focus{outline:2px solid #bd8ae1}.edit-form select:disabled{cursor:not-allowed;background-color:#f4eff7;color:#aa9ab4}.form-row{display:grid;grid-template-columns:1fr 1fr;gap:.7rem}.form-actions{display:flex;justify-content:flex-end;gap:.6rem;margin-top:.4rem}.form-actions button{border-radius:.7rem;padding:.65rem 1rem;font-size:.85rem;font-weight:700}.cancel{border:1px solid #e2d2ee;color:#795391}.primary{background:#9d62c9;color:white}.error{color:#b83656;font-size:.8rem}.avatar-options{display:grid;grid-template-columns:repeat(4,1fr);gap:.7rem}.avatar-option{position:relative;display:flex;flex-direction:column;align-items:center;gap:.35rem;padding:.5rem;border:2px solid transparent;border-radius:.8rem}.avatar-option.selected{border-color:#aa6bd2;background:#f8effe}.avatar-option img,.option-text{width:64px;height:64px;border-radius:50%;object-fit:cover}.option-text{display:grid;place-items:center;background:#ead7fa;color:#8450a9;font-weight:800}.avatar-option small{font-size:.7rem;color:#77588c}.avatar-option>svg{position:absolute;right:.25rem;top:.25rem;color:#9051bf;background:white;border-radius:50%}
@media(max-width:1050px){.tools-card .quick-links{grid-template-columns:repeat(2,minmax(0,1fr))}.top-grid{grid-template-columns:1fr 1fr}.quote-card{grid-column:1/-1}.mascot{right:0;max-width:25%}.welcome-copy{width:30%;padding-left:1rem}.profile-hero{padding:1.5rem}.identity-area{width:49%}}
@media(max-width:700px){.tools-card .quick-links{grid-template-columns:1fr}.profile-page{padding:1.2rem 1rem 3rem;background-size:auto 500px}.profile-hero{display:block;min-height:250px;padding:1.25rem}.identity-area{width:100%;gap:.8rem;padding-right:15%}.avatar{width:76px;height:76px;font-size:1.3rem}.camera{width:26px;height:26px}.identity-copy h1{font-size:1.3rem}.identity-copy p{font-size:.8rem}.chips{margin-top:.5rem}.chips span{font-size:.68rem}.welcome-copy{border:0;width:65%;padding:1.1rem 0 0}.welcome-copy h2{font-size:1rem}.welcome-copy p{font-size:.78rem}.mascot{height:55%;max-width:37%;right:0;bottom:-35px}.top-grid,.form-row{grid-template-columns:1fr}.quote-card{grid-column:auto}.privacy-note{align-items:flex-start;line-height:1.5}.privacy-note svg{flex-shrink:0;margin-top:2px}.avatar-options{grid-template-columns:repeat(3,1fr)}}
</style>
