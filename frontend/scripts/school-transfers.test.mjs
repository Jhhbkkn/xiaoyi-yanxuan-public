import { after, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
const server = await createServer({ configFile: false, root: fileURLToPath(new URL('../', import.meta.url)),
  resolve: { alias: { '@': fileURLToPath(new URL('../src', import.meta.url)) } },
  server: { middlewareMode: true, hmr: false }, optimizeDeps: { noDiscovery: true } })
after(() => server.close())
const { schoolTransferRecords, groupSchoolTransfers } = await server.ssrLoadModule('/src/utils/schoolTransfers.ts')
const school = {name:'测试大学',colleges:[{name:'计算机学院',majors:[{id:'A',name:'计算机技术',code:'085404',fields:{'26录取人数':{raw:'4+23（调剂）',shared:null}}}]}]}
const supplement = (annual=[],transfers=[]) => ({annual,transfers,rules:[],finance:[]})
const row = (extra={}) => ({recordId:'A',year:2026,direction:'',collegeRaw:'历史学院',majorRaw:'085404 计算机技术',actualAdmittedRaw:'4+23调剂',admittedRaw:'4',source:{title:'手册',pdfPages:[1]},...extra})

test('school view includes snapshot-only transfer counts and keeps unavailable scores blank', () => {
 const records=schoolTransferRecords(school,supplement())
 assert.equal(records.length,1)
 assert.equal(records[0].admittedRaw,'23')
 assert.equal(records[0].collegeRaw,'计算机学院')
 assert.equal(records[0].admittedMean,undefined)
})
test('existing prose wins over synthetic count cards and retains historical identity', () => {
 const prose={id:'raw',recordId:'A',year:2026,admittedRaw:'23',admittedMean:299,raw:'原文'}
 const records=schoolTransferRecords(school,supplement([row()],[prose]))
 assert.equal(records.length,1)
 assert.equal(records[0].admittedMean,299)
 assert.equal(records[0].collegeRaw,'历史学院')
 assert.equal(prose.collegeRaw,undefined)
})
test('groups all years and colleges while keeping unbound excerpts at the end', () => {
 const records=[{id:'old',recordId:'B',year:2025,collegeRaw:'乙学院',majorRaw:'软件工程'},
 {id:'new',recordId:'A',year:2026,collegeRaw:'甲学院',majorRaw:'计算机技术'},
 {id:'other',recordId:null,year:2026,raw:'归属待确认'},
 {id:'batch',recordId:'A',year:2026,collegeRaw:'甲学院',majorRaw:'计算机技术'}]
 const grouped=groupSchoolTransfers(records)
 assert.deepEqual(grouped.years.map(x=>x.year),[2026,2025])
 assert.equal(grouped.years[0].colleges[0].majors[0].records.length,2)
 assert.deepEqual(grouped.unbound.map(x=>x.id),['other'])
})
test('shared counts never become individual transfer cards', () => {
 const sharedSchool={name:'共享测试',colleges:[]}
 const records=schoolTransferRecords(sharedSchool,supplement([row({sharedFieldRefs:{actualAdmittedRaw:'全院'}})]))
 assert.equal(records.length,0)
})
