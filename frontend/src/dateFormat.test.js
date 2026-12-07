import test from 'node:test'
import assert from 'node:assert/strict'
import { jstDate, jstDateTime } from './dateFormat.js'

test('UTC API timestamps are shown in JST', () => {
  assert.equal(jstDate('2026-11-30T16:00:00'), '2026/12/01')
  assert.equal(jstDate('2026-11-30T14:59:59'), '2026/11/30')
  assert.equal(jstDateTime('2026-10-22T10:00:00'), '2026/10/22 19:00')
  assert.equal(jstDateTime('2026-12-31T15:30:00.123456'), '2027/01/01 00:30')
})
test('missing or broken values give an empty string', () => {
  for (const value of [null, undefined, '', 'broken']) {
    assert.equal(jstDate(value), ''); assert.equal(jstDateTime(value), '')
  }
})
