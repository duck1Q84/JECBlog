// Pure helpers for the public ranking page (unit-tested with node --test).
export const rankingPeriods = [
  { value: 'week', label: '週間', description: '直近7日間' },
  { value: 'month', label: '月間', description: '直近30日間' },
  { value: 'all', label: '全期間', description: '全期間' },
]
const first = value => Array.isArray(value) ? value[0] : value
export function readRankingPeriod(query) {
  const value = String(first(query?.period) ?? '')
  return rankingPeriods.some(p => p.value === value) ? value : 'week'
}
// The default period keeps a clean /ranking URL.
export function rankingQuery(period) {
  return period === 'week' ? {} : { period }
}
// API timestamps are UTC without an offset; show the calendar date in JST.
export function jstDate(value) {
  if (!value) return ''
  const date = new Date(value + 'Z')
  if (Number.isNaN(date.getTime())) return ''
  return date.toLocaleDateString('ja-JP', { timeZone: 'Asia/Tokyo', year: 'numeric', month: '2-digit', day: '2-digit' })
}
// Short plain-text summary of Markdown source for list display.
export function plainExcerpt(markdown, length = 110) {
  const text = String(markdown ?? '')
    .replace(/```[\s\S]*?```/g, ' ')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, ' ')
    .replace(/\[([^\]]*)\]\([^)]*\)/g, '$1')
    .replace(/^\s{0,3}(#{1,6}|>|[-*+]|\d+\.)\s+/gm, '')
    .replace(/[*_`~]/g, '')
    .replace(/\s+/g, ' ').trim()
  return text.length > length ? text.slice(0, length) + '…' : text
}
