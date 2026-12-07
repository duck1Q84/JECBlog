// URL query <-> admin article list API parameters.
// 「削除済み」 is a choice in the status select, but the API takes deleted=true:
// the article's status field keeps the publish state it had when it was deleted.
export const DELETED = 'DELETED'
const one = value => String((Array.isArray(value) ? value[0] : value) ?? '')
const SORTS = ['newest', 'oldest', 'updated']

export function readArticleFilters(query) {
  const status = one(query.status)
  const deleted = status === DELETED
  const sort = one(query.sort) || 'newest'
  return {
    q: one(query.q),
    status: ['PUBLISHED', 'DRAFT', DELETED].includes(status) ? status : '',
    categoryId: one(query.categoryId),
    // Deletion-time order only exists for the deleted list.
    sort: [...SORTS, ...(deleted ? ['deleted'] : [])].includes(sort) ? sort : 'newest',
    page: one(query.page) || '0',
  }
}

export function articleListParams(filters) {
  const deleted = filters.status === DELETED
  return {
    q: filters.q || undefined,
    status: filters.status && !deleted ? filters.status : undefined,
    deleted: deleted || undefined,
    categoryId: filters.categoryId || undefined,
    sort: filters.sort, page: filters.page, size: 10,
  }
}

// Route query for a new search; resets paging.
export function articleFilterQuery(filters) {
  const q = filters.q.trim()
  const sort = filters.sort === 'deleted' && filters.status !== DELETED ? 'newest' : filters.sort
  return { ...(q ? { q } : {}), ...(filters.status ? { status: filters.status } : {}), ...(filters.categoryId ? { categoryId: filters.categoryId } : {}), sort }
}
