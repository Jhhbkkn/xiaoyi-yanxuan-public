import { after, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
const server = await createServer({ configFile: false, root: fileURLToPath(new URL('../', import.meta.url)),
  resolve: { alias: { '@': fileURLToPath(new URL('../src', import.meta.url)) } },
  server: { middlewareMode: true, hmr: false }, optimizeDeps: { noDiscovery: true } })
after(() => server.close())
const { visualizeTransferEvidence, transferScoreRange } = await server.ssrLoadModule('/src/utils/transferEvidence.ts')
const { groupSchoolTransfers } = await server.ssrLoadModule('/src/utils/schoolTransfers.ts')
const excerpt=(raw,extra={})=>({id:'test',recordId:null,year:2026,raw,source:{title:'原文',pdfPages:[1]},...extra})

test('separate clauses keep professional identities, batches and their own scores',()=>{
 const cards=visualizeTransferEvidence([excerpt('计算机学院计算机技术第一批调剂录取3人，最低分300，最高分320，均分310；人工智能第二批调剂录取5人，最低分330，最高分350，均分340。')])
 assert.equal(cards.length,2)
 assert.deepEqual(cards.map(row=>[row.majorRaw,row.admittedRaw,row.admittedMean,row.batchRaw]),[['计算机技术','3',310,'第一批'],['人工智能','5',340,'第二批']])
 assert.equal(cards[1].collegeRaw,'计算机学院')
})
test('unpublished information and inseparable mixed populations do not acquire invented counts',()=>{
 const cards=visualizeTransferEvidence([excerpt('调剂信息未公布'),excerpt('计算机调剂录取3+1士兵，最高分330，最低分300')])
 assert.ok(cards.every(row=>!row.displayOnly&&row.admittedRaw==null))
 assert.equal(groupSchoolTransfers(cards).unbound.length,2)
 assert.ok(visualizeTransferEvidence([excerpt('2025年无调剂')])[0].transferState==='none')
 assert.equal(visualizeTransferEvidence([excerpt('无调剂数据')])[0].transferState,undefined)
})
test('planned places stay separate from admissions and invalid score intervals are not plotted',()=>{
 const [planned]=visualizeTransferEvidence([excerpt('人工智能拟招收调剂10人')])
 assert.equal(planned.quotaRaw,'10')
 assert.equal(planned.admittedRaw,null)
 assert.equal(transferScoreRange({admittedMin:350,admittedMax:340}),null)
 assert.equal(transferScoreRange({admittedMin:300,admittedMax:350,admittedMean:360}),null)
 const equal=transferScoreRange({admittedMin:365,admittedMax:365,admittedMean:365})
 assert.ok(Number.isFinite(equal.meanX))
})

test('joint totals retain both program names and explicit unlisted program titles are displayed',()=>{
 const [joint]=visualizeTransferEvidence([excerpt('计算机学院计算机学硕和人工智能专硕共调剂录取8人，最低分300，最高分350，均分320')])
 assert.equal(joint.majorRaw,'计算机学硕和人工智能专硕')
 assert.equal(joint.admittedRaw,'8')
 const [other]=visualizeTransferEvidence([excerpt('0812J1低空技术与工程调剂录取9人，最高分338，最低分299，均分312')])
 assert.equal(other.majorRaw,'0812J1低空技术与工程')
})

test('continuation inherits only an explicitly named program in the same source and year; contradictions remain visible',()=>{
 const cards=visualizeTransferEvidence([
  excerpt('合肥人工智能研究院的计算机学硕和人工智能专硕均有调剂，其中计算机学硕调剂录取21人，最低分354，最高分394'),
  excerpt('人工智能专硕调剂录取10人，最低分340，最高分383',{id:'next'}),
  excerpt('人工智能专硕调剂录取4人',{id:'other',year:2025}),
 ])
 assert.equal(cards[1].collegeRaw,'合肥人工智能研究院')
 assert.equal(cards[2].collegeRaw,'学院未单列')
 const conflict=visualizeTransferEvidence([excerpt('2025年无调剂',{year:2025}),excerpt('计算机调剂录取9人',{year:2025,id:'count'})])
 assert.equal(conflict[0].statusNote,'与同年录取人数记录不一致')
})
