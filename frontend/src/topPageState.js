const first = value => Array.isArray(value) ? value[0] : value
export function readTopQuery(query) {
  const page = Number(first(query.page) ?? 0)
  return {
    q: String(first(query.q) ?? '').trim(),
    category: String(first(query.category) ?? ''),
    tags: [...new Set((Array.isArray(query.tag) ? query.tag : [query.tag]).filter(Boolean).map(String))],
    sort: String(first(query.sort) ?? 'newest'),
    page: Number.isSafeInteger(page) && page >= 0 && page <= 214748364 ? page : 0,
  }
}
export function writeTopQuery(state) {
  const query = {}
  if (state.q) query.q = state.q
  if (state.category) query.category = state.category
  if (state.tags.length) query.tag = state.tags
  if (state.sort !== 'newest') query.sort = state.sort
  if (state.page > 0) query.page = String(state.page)
  return query
}
export function changeTopQuery(query, changes) {
  return writeTopQuery({ ...readTopQuery(query), page: 0, ...changes })
}
