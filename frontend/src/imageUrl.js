export function isSafeImageUrl(value) {
  if (!value) return true
  if (value.length > 1000 || /[\s\\]/u.test(value) || !/^https?:\/\//i.test(value)) return false
  try { const url = new URL(value); return ['http:', 'https:'].includes(url.protocol) && !!url.hostname && !url.username && !url.password }
  catch { return false }
}
