// API timestamps are UTC LocalDateTime strings without an offset (e.g. 2026-10-22T10:00:00).
// Every user-facing date is shown in JST regardless of the browser's time zone.
const parse = value => {
  if (!value) return null
  const date = new Date(String(value) + 'Z')
  return Number.isNaN(date.getTime()) ? null : date
}
const DATE = { timeZone: 'Asia/Tokyo', year: 'numeric', month: '2-digit', day: '2-digit' }

// 2026/10/22
export function jstDate(value) {
  const date = parse(value)
  return date ? date.toLocaleDateString('ja-JP', DATE) : ''
}

// 2026/10/22 19:00
export function jstDateTime(value) {
  const date = parse(value)
  return date ? date.toLocaleString('ja-JP', { ...DATE, hour: '2-digit', minute: '2-digit' }) : ''
}
