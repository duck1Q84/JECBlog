import test from 'node:test'
import assert from 'node:assert/strict'
import { readArticleFilters, articleListParams, articleFilterQuery } from './adminArticleFilters.js'

test('削除済み maps to deleted=true without a status parameter', () => {
  const filters = readArticleFilters({ status: 'DELETED', q: '記事', categoryId: '3', sort: 'deleted', page: '2' })
  assert.deepEqual(articleListParams(filters), { q: '記事', status: undefined, deleted: true, categoryId: '3', sort: 'deleted', page: '2', size: 10 })
})
test('normal filters keep the status and never send deleted', () => {
  const params = articleListParams(readArticleFilters({ status: 'DRAFT' }))
  assert.equal(params.status, 'DRAFT'); assert.equal(params.deleted, undefined); assert.equal(params.sort, 'newest'); assert.equal(params.page, '0')
})
test('deletion-time sort is only valid for the deleted list', () => {
  assert.equal(readArticleFilters({ sort: 'deleted' }).sort, 'newest')
  assert.equal(readArticleFilters({ status: 'PUBLISHED', sort: 'deleted' }).sort, 'newest')
  assert.equal(readArticleFilters({ status: 'DELETED', sort: 'bad' }).sort, 'newest')
  assert.equal(readArticleFilters({ status: 'HIDDEN' }).status, '')
  assert.deepEqual(articleFilterQuery({ q: ' x ', status: 'DRAFT', categoryId: '', sort: 'deleted' }), { q: 'x', status: 'DRAFT', sort: 'newest' })
  assert.deepEqual(articleFilterQuery({ q: '', status: 'DELETED', categoryId: '1', sort: 'deleted' }), { status: 'DELETED', categoryId: '1', sort: 'deleted' })
})
