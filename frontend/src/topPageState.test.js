import test from 'node:test'
import assert from 'node:assert/strict'
import { createMemoryHistory, createRouter } from 'vue-router'
import { readTopQuery, writeTopQuery, changeTopQuery } from './topPageState.js'

test('query preserves combined filters and repeated tags across serialization and reload', () => {
  const query = { q: ' JWT ', category: 'backend', tag: ['springboot', 'java', 'java'], sort: 'popular', page: '2' }
  assert.deepEqual(readTopQuery(writeTopQuery(readTopQuery(query))), {
    q: 'JWT', category: 'backend', tags: ['springboot', 'java'], sort: 'popular', page: 2,
  })
})
test('changing filters resets pagination and clearing returns the default URL', () => {
  const query = { q: 'JWT', category: 'backend', tag: ['java'], sort: 'popular', page: '4' }
  assert.equal(readTopQuery(changeTopQuery(query, { tags: ['java', 'springboot'] })).page, 0)
  assert.deepEqual(changeTopQuery(query, { q: '', category: '', tags: [], sort: 'newest' }), {})
  assert.equal(readTopQuery(changeTopQuery(query, { page: 5 })).page, 5)
})
test('removing one condition preserves the others', () => {
  const updated = changeTopQuery({ q: 'JWT', category: 'backend', tag: ['java', 'springboot'], sort: 'popular' }, { tags: ['java'] })
  assert.deepEqual(readTopQuery(updated), { q: 'JWT', category: 'backend', tags: ['java'], sort: 'popular', page: 0 })
})
test('invalid page values normalize safely', () => {
  for (const page of ['-1', 'NaN', '1.5', 'Infinity', '214748365']) assert.equal(readTopQuery({ page }).page, 0)
})
test('router back and forward restores the filter state', async () => {
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: {} }] })
  await router.push('/')
  await router.push({ path: '/', query: { category: 'backend', tag: ['java', 'springboot'] } })
  await router.push({ path: '/', query: { q: 'JWT', sort: 'popular', page: '1' } })
  const moved = () => new Promise(resolve => { const remove = router.afterEach(() => { remove(); resolve() }) })
  const back = moved(); router.back(); await back
  assert.deepEqual(readTopQuery(router.currentRoute.value.query).tags, ['java', 'springboot'])
  const forward = moved(); router.forward(); await forward
  assert.equal(readTopQuery(router.currentRoute.value.query).q, 'JWT')
  assert.equal(readTopQuery(router.currentRoute.value.query).page, 1)
})
