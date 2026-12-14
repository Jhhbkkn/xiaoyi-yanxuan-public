import { after, test } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { createServer as createHttpServer } from 'node:http'

const server = await createServer({ server: { middlewareMode: true, hmr: { server: createHttpServer() } }, appType: 'custom', optimizeDeps: { noDiscovery: true, include: [] } })
after(() => server.close())
const { defaultCollegeCount } = await server.ssrLoadModule('/src/composables/useCollegeExpansion.ts')

test('expands the nearest leading group based on measured heights, rather than a fixed count', () => {
  assert.equal(defaultCollegeCount(250, [45, 50, 120, 40], 350), 2)
  assert.equal(defaultCollegeCount(250, [170, 50, 70], 350), 1)
  assert.equal(defaultCollegeCount(250, [45, 50, 120, 40], 470), 3)
})
test('empty, short and already overflowing lists retain usable defaults', () => {
  assert.equal(defaultCollegeCount(90, [], 400), 0)
  assert.equal(defaultCollegeCount(150, [80], 400), 1)
  assert.equal(defaultCollegeCount(550, [90, 120], 400), 1)
  assert.equal(defaultCollegeCount(100, [50, 60, 70], 900), 3)
})
test('ties favour fewer expanded groups to avoid unnecessary overflow', () => {
  assert.equal(defaultCollegeCount(100, [50, 100], 200), 1)
})
