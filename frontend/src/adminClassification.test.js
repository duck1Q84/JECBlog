import test from 'node:test'
import assert from 'node:assert/strict'
import { suggestSlug, validateClassification, classificationBody, conflictField } from './adminClassification.js'

test('slug suggestion keeps ASCII words and drops other characters', () => {
  assert.equal(suggestSlug('Spring Boot'), 'spring-boot')
  assert.equal(suggestSlug('  Vue.js 3 / Vite  '), 'vue-js-3-vite')
  assert.equal(suggestSlug('Ｊａｖａ２１'), 'java21')
  assert.equal(suggestSlug('バックエンド'), '')
  assert.equal(suggestSlug('a'.repeat(99) + ' b'), 'a'.repeat(99))
  assert.equal(suggestSlug(undefined), '')
})

test('validation mirrors the backend limits', () => {
  assert.deepEqual(validateClassification('tag', { name: 'Java', slug: 'java' }), {})
  assert.deepEqual(Object.keys(validateClassification('tag', { name: ' ', slug: '' })), ['name', 'slug'])
  for (const slug of ['Java', 'bad slug', '-bad', 'bad-', 'bad--slug', '日本語', 'a'.repeat(101)]) {
    assert.ok(validateClassification('tag', { name: 'x', slug }).slug, slug)
  }
  assert.ok(validateClassification('tag', { name: 'a'.repeat(101), slug: 'x' }).name)
  assert.ok(validateClassification('category', { name: 'x', slug: 'x', description: 'a'.repeat(1001) }).description)
  assert.equal(validateClassification('tag', { name: 'x', slug: 'x', description: 'a'.repeat(1001) }).description, undefined)
})

test('request body trims values and sends description only for categories', () => {
  assert.deepEqual(classificationBody('category', { name: ' A ', slug: ' a ', description: '  ' }), { name: 'A', slug: 'a', description: null })
  assert.deepEqual(classificationBody('tag', { name: 'A', slug: 'a', description: 'ignored' }), { name: 'A', slug: 'a' })
})

test('duplicate codes map to the conflicting field', () => {
  assert.equal(conflictField('TAG_NAME_EXISTS')[0], 'name')
  assert.equal(conflictField('CATEGORY_SLUG_EXISTS')[0], 'slug')
  assert.equal(conflictField('UPDATE_CONFLICT'), null)
})
