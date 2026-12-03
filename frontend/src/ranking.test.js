import test from 'node:test'
import assert from 'node:assert/strict'
import { readRankingPeriod, rankingQuery, jstDate, plainExcerpt } from './ranking.js'

test('ranking period defaults to week and rejects unknown values', () => {
  assert.equal(readRankingPeriod({}), 'week')
  assert.equal(readRankingPeriod({ period: 'month' }), 'month')
  assert.equal(readRankingPeriod({ period: ['all', 'week'] }), 'all')
  for (const period of ['WEEK', 'year', '', '7']) assert.equal(readRankingPeriod({ period }), 'week')
})
test('default period keeps a clean URL', () => {
  assert.deepEqual(rankingQuery('week'), {})
  assert.deepEqual(rankingQuery('all'), { period: 'all' })
})
test('UTC timestamps are shown as JST dates', () => {
  assert.equal(jstDate('2026-11-30T16:00:00'), '2026/12/01')
  assert.equal(jstDate('2026-11-30T14:59:59'), '2026/11/30')
  assert.equal(jstDate(null), '')
  assert.equal(jstDate('broken'), '')
})
test('excerpt strips common Markdown syntax and truncates', () => {
  assert.equal(plainExcerpt('# Title\n\n**Bold** [link](https://x.test) `code`\n```js\nhidden()\n```\n- item'), 'Title Bold link code item')
  assert.equal(plainExcerpt('a'.repeat(120), 110), 'a'.repeat(110) + '…')
})
