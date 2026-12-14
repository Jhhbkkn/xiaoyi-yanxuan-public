import { after, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'

class MemoryStorage {
  values = new Map()
  getItem(key) { return this.values.get(key) ?? null }
  setItem(key, value) { this.values.set(key, String(value)) }
  removeItem(key) { this.values.delete(key) }
  clear() { this.values.clear() }
}
globalThis.localStorage = new MemoryStorage()
globalThis.sessionStorage = new MemoryStorage()
const root = fileURLToPath(new URL('../', import.meta.url))
const server = await createServer({
  configFile: false, root, appType: 'custom',
  resolve: { alias: { '@': fileURLToPath(new URL('../src', import.meta.url)) } },
  server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true },
})
const { http } = await server.ssrLoadModule('/src/api/http.ts')
const { auth } = await server.ssrLoadModule('/src/stores/auth.ts')
const { profileState, saveProfile, loadProfile } = await server.ssrLoadModule('/src/stores/profile.ts')
let respond
http.request = async config => ({ data: { success: true, data: await respond(config) } })
const flush = () => new Promise(resolve => setImmediate(resolve))
const legacyKey = id => `xiaoyi-local-profile-${id}`
const blank = () => Object.fromEntries([
  'nickname', 'motto', 'gender', 'birthYear', 'school', 'major', 'identity', 'degree',
  'educationType', 'graduation', 'examYear', 'applyType', 'studyMode',
].map(key => [key, '']).concat([['avatar', 'auto'], ['fallbackAvatar', 'book'], ['targetMajor', []], ['targetRegion', []], ['targetSchool', []]]))
const reply = (profile = blank(), saved = true, imported = false) => ({ profile, saved, imported })
function account(id) {
  auth.token = `token-${id}`
  auth.user = { id, username: `user-${id}`, roles: ['USER'] }
}
function deferred() {
  let resolve
  const promise = new Promise(done => { resolve = done })
  return { promise, resolve }
}
beforeEach(() => {
  auth.user = null; auth.token = ''
  localStorage.clear()
  respond = () => { throw new Error('Unexpected HTTP request') }
})
after(async () => { auth.user = null; await server.close() })

test('imports only the current account and clears local data after server acknowledgement', async () => {
  localStorage.setItem(legacyKey(1), JSON.stringify({ nickname: '本机昵称', avatar: 'cat', graduation: '2027年' }))
  localStorage.setItem(legacyKey(2), JSON.stringify({ nickname: '其他账号' }))
  respond = config => {
    assert.equal(config.headers.Authorization, 'Bearer token-1')
    if (config.method === 'GET') return reply(blank(), false)
    assert.equal(config.url, '/profile/import-local')
    assert.equal(config.data.nickname, '本机昵称')
    assert.equal(config.data.avatar, 'auto')
    assert.equal(config.data.graduation, '2027')
    return reply(config.data, true, true)
  }
  account(1); await flush()
  assert.equal(profileState.value.nickname, '本机昵称')
  assert.equal(localStorage.getItem(legacyKey(1)), null)
  assert.notEqual(localStorage.getItem(legacyKey(2)), null)
})

test('saved account data takes priority and unimported local data is retained even after editing', async () => {
  const legacy = JSON.stringify({ nickname: '旧昵称' })
  localStorage.setItem(legacyKey(1), legacy)
  respond = config => {
    assert.notEqual(config.method, 'POST')
    return reply(config.data || { ...blank(), nickname: '账号昵称' })
  }
  account(1); await flush()
  assert.equal(profileState.value.nickname, '账号昵称')
  assert.equal(await saveProfile({ ...profileState.value, motto: '新的签名' }), true)
  assert.equal(localStorage.getItem(legacyKey(1)), legacy)
})

test('another device winning the import does not discard this device’s legacy data', async () => {
  localStorage.setItem(legacyKey(1), JSON.stringify({ nickname: '本机旧昵称' }))
  respond = config => config.method === 'GET' ? reply(blank(), false)
    : reply({ ...blank(), nickname: '其他设备的新昵称' }, true, false)
  account(1); await flush()
  assert.equal(profileState.value.nickname, '其他设备的新昵称')
  assert.notEqual(localStorage.getItem(legacyKey(1)), null)
})

test('failed imports retain an editable draft and local original until a successful save', async () => {
  localStorage.setItem(legacyKey(1), JSON.stringify({ nickname: '旧资料', school: '原院校' }))
  respond = config => {
    if (config.method === 'GET') return reply(blank(), false)
    if (config.method === 'POST') throw { message: '网络暂时中断' }
    return reply(config.data)
  }
  account(1); await flush()
  assert.equal(profileState.value.nickname, '旧资料')
  assert.match(profileState.migrationError, /网络暂时中断/)
  assert.notEqual(localStorage.getItem(legacyKey(1)), null)
  assert.equal(await saveProfile(profileState.value), true)
  assert.equal(localStorage.getItem(legacyKey(1)), null)
  assert.equal(profileState.migrationError, '')
})

test('old ages are not guessed into birth years and stay available across reloads', async () => {
  localStorage.setItem(legacyKey(1), JSON.stringify({ nickname: '同学', age: '20' }))
  let remote = reply(blank(), false)
  respond = config => {
    if (config.method !== 'GET') remote = reply(config.data, true, config.method === 'POST')
    return remote
  }
  account(1); await flush()
  assert.equal(profileState.value.birthYear, '')
  assert.match(profileState.notice, /20/)
  assert.notEqual(localStorage.getItem(legacyKey(1)), null)
  await loadProfile()
  assert.match(profileState.notice, /20/)
  assert.equal(await saveProfile({ ...profileState.value, birthYear: '2004' }), true)
  assert.equal(localStorage.getItem(legacyKey(1)), null)
})

test('late loads and writes cannot leak the previous account’s data', async () => {
  const oldLoad = deferred()
  respond = config => config.headers.Authorization === 'Bearer token-1'
    ? oldLoad.promise : reply({ ...blank(), nickname: '乙同学' })
  account(1)
  account(2); await flush()
  oldLoad.resolve(reply({ ...blank(), nickname: '甲同学' }))
  await flush()
  assert.equal(profileState.value.nickname, '乙同学')
  const oldSave = deferred()
  respond = config => config.method === 'PUT' ? oldSave.promise : reply({ ...blank(), nickname: '丙同学' })
  const pending = saveProfile({ ...profileState.value, nickname: '乙的新昵称' })
  account(3); await flush()
  oldSave.resolve(reply({ ...blank(), nickname: '乙的新昵称' }))
  assert.equal(await pending, false)
  assert.equal(profileState.value.nickname, '丙同学')
  assert.equal(profileState.saving, false)
})

test('failed saves keep the displayed data and can be retried without false success', async () => {
  respond = () => reply({ ...blank(), nickname: '原昵称' })
  account(1); await flush()
  respond = () => { throw { message: '保存失败', status: 503 } }
  assert.equal(await saveProfile({ ...profileState.value, nickname: '新昵称' }), false)
  assert.equal(profileState.value.nickname, '原昵称')
  assert.equal(profileState.saving, false)
  assert.match(profileState.error, /保存失败/)
  respond = config => reply(config.data)
  assert.equal(await saveProfile({ ...profileState.value, nickname: '新昵称' }), true)
  assert.equal(profileState.value.nickname, '新昵称')
})

test('malformed legacy data does not prevent account reads and is never deleted', async () => {
  localStorage.setItem(legacyKey(1), '{invalid')
  respond = config => reply(config.data || blank())
  account(1); await flush()
  assert.equal(profileState.loading, false)
  assert.notEqual(profileState.value, null)
  assert.match(profileState.migrationError, /原始资料已保留/)
  assert.equal(await saveProfile({ ...profileState.value, nickname: '账号资料' }), true)
  assert.equal(localStorage.getItem(legacyKey(1)), '{invalid')
})


test('legacy education and multi-value goals migrate without retaining grades or guessing graduation', async () => {
  localStorage.setItem(legacyKey(1), JSON.stringify({ identity: '应届毕业生', degree: '本科', educationType: '成人本科', grade: '大五', graduation: '2029年', applyType: '专业型硕士', targetSchool: '甲大学、乙大学，丙大学', targetMajor: '计算机技术', targetRegion: '上海、江苏' }))
  respond = config => config.method === 'GET' ? reply(blank(), false) : reply(config.data, true, true)
  account(1); await flush()
  assert.equal(profileState.value.identity, '在校生')
  assert.equal(profileState.value.educationType, '成人教育本科')
  assert.equal(profileState.value.graduation, '2029')
  assert.equal(profileState.value.applyType, '专硕')
  assert.equal('grade' in profileState.value, false)
  assert.deepEqual(profileState.value.targetSchool, ['甲大学', '乙大学', '丙大学'])
  assert.deepEqual(profileState.value.targetMajor, ['计算机技术'])
  assert.deepEqual(profileState.value.targetRegion, ['上海', '江苏'])
})

test('multiple target schools survive save and reload', async () => {
  let remote = { ...blank(), targetSchool: ['甲大学', '乙大学', '丙大学'] }
  respond = config => { if (config.data) remote = config.data; return reply(remote) }
  account(1); await flush()
  assert.equal(await saveProfile({ ...profileState.value, targetRegion: ['江苏', '上海'] }), true)
  await loadProfile()
  assert.deepEqual(profileState.value.targetSchool, ['甲大学', '乙大学', '丙大学'])
  assert.deepEqual(profileState.value.targetRegion, ['江苏', '上海'])
})
