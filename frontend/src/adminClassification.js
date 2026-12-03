// Shared rules for the admin category/tag pages. The backend DTOs are the source of truth;
// these checks only give earlier feedback with the same limits.
export const classificationKinds = {
  category: { title: 'カテゴリ管理', noun: 'カテゴリ', path: '/admin/categories' },
  tag: { title: 'タグ管理', noun: 'タグ', path: '/admin/tags' },
}

const SLUG = /^[a-z0-9]+(?:-[a-z0-9]+)*$/

// ASCII-only suggestion; names without Latin letters or digits (e.g. Japanese) give '' and need manual input.
export function suggestSlug(name) {
  return String(name ?? '').normalize('NFKC').toLowerCase()
    .replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '')
    .slice(0, 100).replace(/-+$/, '')
}

export function validateClassification(kind, form) {
  const errors = {}
  const name = String(form.name ?? '').trim()
  const slug = String(form.slug ?? '').trim()
  if (!name) errors.name = '名前を入力してください。'
  else if (name.length > 100) errors.name = '名前は100文字以内で入力してください。'
  if (!slug) errors.slug = 'slug を入力してください。'
  else if (slug.length > 100) errors.slug = 'slug は100文字以内で入力してください。'
  else if (!SLUG.test(slug)) errors.slug = 'slug は英小文字・数字・ハイフンで入力してください（先頭・末尾・連続のハイフンは不可）。'
  if (kind === 'category' && String(form.description ?? '').trim().length > 1000) {
    errors.description = '説明は1000文字以内で入力してください。'
  }
  return errors
}

// Request body in the shape of AdminCategoryRequest / AdminTagRequest.
export function classificationBody(kind, form) {
  const body = { name: String(form.name ?? '').trim(), slug: String(form.slug ?? '').trim() }
  if (kind === 'category') body.description = String(form.description ?? '').trim() || null
  return body
}

// Maps a 409 duplicate code to the field it belongs to.
export function conflictField(code) {
  if (code === 'CATEGORY_NAME_EXISTS' || code === 'TAG_NAME_EXISTS') return ['name', 'この名前は既に使われています。']
  if (code === 'CATEGORY_SLUG_EXISTS' || code === 'TAG_SLUG_EXISTS') return ['slug', 'この slug は既に使われています。']
  return null
}
