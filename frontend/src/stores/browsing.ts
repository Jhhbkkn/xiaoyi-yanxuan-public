import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'
import { auth } from './auth'
import { clearBrowsing, deleteBrowsing, listBrowsing, upsertBrowsing, comparisonError, type BrowsingListing } from '@/api/modules/browsing'
import { getWorkspaceMeta } from '@/api/modules/workspace'
import { conflictPayload } from '@/api/modules/comparison'
import { BROWSING_GUEST_KEY, preserveMigrationSource } from './workspaceKeys'

export interface BrowseRecord { itemKey: string; school: string; majorId?: string; major?: string; viewedAt: string }
type Operation = { id: string; type: 'visit'; item: BrowseRecord } | { id: string; type: 'delete'; key: string } | { id: string; type: 'clear' }
export type BrowsingStatus = 'local' | 'pending' | 'saved' | 'error' | 'conflict'
const keyOf = (r: { school: string; majorId?: string | null }) => r.majorId ? `major:${r.majorId}` : `school:${r.school}`
function parse(raw: string | null): BrowseRecord[] {
  try { const data = JSON.parse(raw || '[]'); return Array.isArray(data) ? data.filter(r => r && typeof r.school === 'string' && Number.isFinite(Date.parse(r.viewedAt))).map(r => ({...r, itemKey: keyOf(r)})) : [] } catch { return [] }
}
export const browsingGuestCount = () => parse(localStorage.getItem(BROWSING_GUEST_KEY)).length
export const useBrowsingStore = defineStore('browsing-history', () => {
  const records = ref<BrowseRecord[]>([]), operations = ref<Operation[]>([]), revision = ref(0)
  const limit = ref(100), status = ref<BrowsingStatus>('local'), error = ref(''), lastSyncedAt = ref<string | null>(null)
  const cloud = ref<BrowsingListing | null>(null)
  let generation = 0, running: Promise<void> | null = null, initialized = false, restoredOperations = false
  const signedIn = computed(() => !!auth.user)
  const statusText = computed(() => ({ local:'仅存本机',pending:'等待同步',saved:'已保存到账号',error:'同步失败，可重试',conflict:'存在冲突，尚未同步' })[status.value])
  const draftKey = (id: number) => `xiaoyi-browsing-draft-v1-${id}`
  function persist() {
    if (!auth.user) return
    try { localStorage.setItem(draftKey(auth.user.id), JSON.stringify({records:records.value,operations:operations.value,revision:revision.value,cloud:cloud.value,lastSyncedAt:lastSyncedAt.value})) }
    catch { error.value='本机草稿保存失败，请勿关闭页面。' }
  }
  function apply(list: BrowsingListing) { records.value=list.records.map(r=>({...r,majorId:r.majorId??undefined,major:r.major??undefined})); revision.value=list.revision??0 }
  function reflect(op: Operation) {
    if (op.type==='clear') records.value=[]
    else if(op.type==='delete') records.value=records.value.filter(r=>r.itemKey!==op.key)
    else records.value=[op.item,...records.value.filter(r=>r.itemKey!==op.item.itemKey)].slice(0,limit.value)
  }
  async function flush() {
    if(running || !initialized || !signedIn.value || status.value==='conflict') return running
    const id=auth.user!.id, token=auth.token, gen=generation
    const active=()=>gen===generation && id===auth.user?.id && token===auth.token
    const task=(async()=>{
      while(active() && operations.value.length && status.value!=='conflict') {
        const op=operations.value[0]!, base=revision.value
        status.value='pending'
        try {
          let listing: BrowsingListing
          if(op.type==='visit') listing=await upsertBrowsing(token,{...op.item,majorId:op.item.majorId??null,major:op.item.major??null,baseRevision:base})
          else if(op.type==='delete') listing=await deleteBrowsing(token,op.key,base)
          else { const result=await clearBrowsing(token,base); listing={records:[],clearedAt:result.clearedAt,dropped:false,revision:result.revision} }
          if(!active()) return
          operations.value=operations.value.filter(item=>item.id!==op.id)
          apply(listing); operations.value.forEach(reflect)
          lastSyncedAt.value=new Date().toISOString();error.value='';status.value=operations.value.length?'pending':'saved';persist()
        } catch(e) {
          if(!active()) return
          const payload=conflictPayload(e)
          if(payload){cloud.value=payload.current as unknown as BrowsingListing;status.value='conflict'}
          else status.value='error'
          error.value=comparisonError(e);persist();return
        }
      }
    })()
    running=task
    try { await task } finally { if(running===task) running=null }
  }
  function enqueue(op: Operation) {
    reflect(op)
    if(!signedIn.value){try{localStorage.setItem(BROWSING_GUEST_KEY,JSON.stringify(records.value))}catch{error.value='本机记录保存失败。'};return}
    operations.value.push(op);if(status.value!=='conflict')status.value='pending';persist();void flush()
  }
  function visit(record: Omit<BrowseRecord,'viewedAt'|'itemKey'> & {itemKey?:string}) {enqueue({id:crypto.randomUUID(),type:'visit',item:{...record,itemKey:record.itemKey||keyOf(record),viewedAt:new Date().toISOString()}})}
  function remove(key: string){enqueue({id:crypto.randomUUID(),type:'delete',key})}
  function clear(){enqueue({id:crypto.randomUUID(),type:'clear'})}
  function retry(){if(status.value==='error'){error.value='';if(!initialized)void load();else void flush()}}
  function useCloud(){if(!cloud.value)return;apply(cloud.value);operations.value=[];cloud.value=null;status.value='saved';error.value='';persist()}
  async function useLocal(){if(!cloud.value)return;revision.value=cloud.value.revision??0;cloud.value=null;status.value='pending';persist();await flush()}
  function reselect(){error.value='本机待同步记录已保留在下方；你可以继续删除不需要的记录，再选择使用本机。'}
  async function load() {
    const gen=generation,id=auth.user?.id,token=auth.token
    if(id===undefined)return
    try {
      const listing=await listBrowsing(token)
      if(gen!==generation||id!==auth.user?.id||token!==auth.token)return
      initialized=true
      if(operations.value.length && !restoredOperations){apply(listing);operations.value.forEach(reflect);persist()}
      if(operations.value.length){if(revision.value!==(listing.revision??0)){cloud.value=listing;status.value='conflict';persist();return}}
      else{apply(listing);status.value='saved';persist()}
      void getWorkspaceMeta().then(meta=>{if(gen===generation)limit.value=meta.browsingLimit}).catch(()=>undefined)
      if(operations.value.length)await flush()
    }catch(e){if(gen===generation){status.value='error';error.value=comparisonError(e);persist()}}
  }
  async function importGuestBrowsing(): Promise<'empty'|'imported'|'failed'> {
    if(!auth.user)return 'failed'
    const id=auth.user.id,token=auth.token,gen=generation,legacy=parse(localStorage.getItem(BROWSING_GUEST_KEY))
    if(!legacy.length)return 'empty'
    try {
      preserveMigrationSource(BROWSING_GUEST_KEY)
      let listing=await listBrowsing(token)
      for(const item of [...legacy].reverse()){
        if(gen!==generation||id!==auth.user?.id||token!==auth.token)return 'failed'
        const existing=listing.records.find(r=>r.itemKey===item.itemKey)
        if(existing && Date.parse(existing.viewedAt)>=Date.parse(item.viewedAt))continue
        listing=await upsertBrowsing(token,{...item,majorId:item.majorId??null,major:item.major??null,baseRevision:listing.revision??0})
      }
      listing=await listBrowsing(token)
      if(gen!==generation||id!==auth.user?.id||token!==auth.token)return 'failed'
      if(!legacy.every(item=>listing.records.some(r=>r.itemKey===item.itemKey&&r.school===item.school&&(r.majorId||'')===(item.majorId||'')&&Date.parse(r.viewedAt)>=Date.parse(item.viewedAt))))return 'failed'
      if(operations.value.length)return 'failed'
      apply(listing);status.value='saved';lastSyncedAt.value=new Date().toISOString();persist();return 'imported'
    }catch{return 'failed'}
  }
  watch([()=>auth.user?.id,()=>auth.token],()=>{
    generation++;running=null;initialized=false;restoredOperations=false;operations.value=[];cloud.value=null;revision.value=0;error.value='';lastSyncedAt.value=null
    if(auth.user){
      records.value=[]
      try{const d=JSON.parse(localStorage.getItem(draftKey(auth.user.id))||'null');if(d){records.value=d.records||[];operations.value=d.operations||[];revision.value=d.revision??0;cloud.value=d.cloud||null;lastSyncedAt.value=d.lastSyncedAt??null}}catch{error.value='本机草稿无法读取，请保留原数据。'}
      restoredOperations=operations.value.length>0;status.value=cloud.value?'conflict':operations.value.length?'pending':'saved';void load()
    }else{records.value=parse(localStorage.getItem(BROWSING_GUEST_KEY));status.value='local'}
  },{immediate:true,flush:'sync'})
  return {records,limit,status,statusText,error,lastSyncedAt,signedIn,visit,remove,clear,retry,importGuestBrowsing,keyOf,cloud,useLocal,useCloud,reselect,flush}
})
