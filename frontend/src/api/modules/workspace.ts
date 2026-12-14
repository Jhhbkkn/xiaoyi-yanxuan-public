import { staticDemo } from '../staticDemo'
import { http } from '../http'
import { ref } from 'vue'
export const workspaceMinDataYear=ref<number|null>(null)
let metadata:WorkspaceMeta|null=null
let fetchedAt=0
let pendingMeta:Promise<WorkspaceMeta>|null=null

export interface WorkspaceMeta {
  minDataYear: number
  browsingLimit: number
  maxComparisonEntries: number
  maxComparisonSchemes: number
  maxSelectionSchemes: number
}

export async function getWorkspaceMeta(): Promise<WorkspaceMeta> {
  const response = staticDemo
    ? { data: { data: { minDataYear: 2000, browsingLimit: 100, maxComparisonEntries: 4, maxComparisonSchemes: 12, maxSelectionSchemes: 8 } } }
    : await http.request<{ success: boolean; data: WorkspaceMeta }>({ url: '/workspace/meta', method: 'GET' })
  metadata=response.data.data
  workspaceMinDataYear.value=metadata.minDataYear
  fetchedAt=Date.now()
  return metadata
}

export interface ImportItemResult { category: string; clientKey: string | null; status: string; imported: boolean; revision: number | null; stale: boolean; message: string; differences: import('./comparison').Validation[]; current: unknown }
export interface ImportReport { results: ImportItemResult[]; summary: Record<string,number> }
export interface WorkspaceImportRequest {
  mode: 'CURRENT_ONLY' | 'PRESERVE_HISTORY'
  comparisonCurrent?: {selected: import('@/features/comparison/data').ComparisonRef[]}
  comparisonSchemes?: {clientKey:string; title:string; entries:import('@/features/comparison/data').ComparisonRef[]; createdAt:string}[]
}
async function importRequest(token:string,body:WorkspaceImportRequest,precheck:boolean):Promise<ImportReport>{
  const response=await http.request<{success:boolean;data:ImportReport}>({url:`/workspace/import${precheck?'/precheck':''}`,method:'POST',headers:{Authorization:`Bearer ${token}`},data:body})
  if(!response.data.success)throw new Error('历史导入未完成，请保留本机原稿。')
  return response.data.data
}
export const precheckWorkspaceImport=(token:string,body:WorkspaceImportRequest)=>importRequest(token,body,true)
export const confirmWorkspaceImport=(token:string,body:WorkspaceImportRequest)=>importRequest(token,body,false)

export function ensureWorkspaceMeta():Promise<WorkspaceMeta>{
 if(metadata&&Date.now()-fetchedAt<30000)return Promise.resolve(metadata)
 if(!pendingMeta)pendingMeta=getWorkspaceMeta().finally(()=>{pendingMeta=null})
 return pendingMeta
}
