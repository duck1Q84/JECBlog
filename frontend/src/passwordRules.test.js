import { test } from 'node:test'
import assert from 'node:assert/strict'
import { passwordError } from './passwordRules.js'
test('password rules match registration and the backend', () => {
  assert.equal(passwordError('NewPass456!', 'NewPass456!'), '')
  assert.equal(passwordError('x'.repeat(72), 'x'.repeat(72)), '')
  assert.equal(passwordError('あ'.repeat(24), 'あ'.repeat(24)), '')
  for (const value of ['short', ' '.repeat(8), 'x'.repeat(73), 'あ'.repeat(25)]) assert.match(passwordError(value, value), /8〜72文字/)
  assert.match(passwordError('NewPass456!', 'NewPass456?'), /一致しません/)
})
