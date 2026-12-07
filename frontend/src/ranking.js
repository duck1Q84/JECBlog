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
// JST calendar date, shared with the other pages.
export { jstDate } from './dateFormat.js'
export { plainExcerpt } from './markdownText.js'

// Short plain-text summary of Markdown source for list display.
