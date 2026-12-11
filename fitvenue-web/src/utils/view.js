/**
 * 视图层共享展示辅助函数。
 */

export function timeRangeText(row) {
  const date = row?.slotDate || '-'
  const start = String(row?.startTime || '').slice(0, 5)
  const end = String(row?.endTime || '').slice(0, 5)
  return start ? `${date} ${start}-${end}` : date
}

export function sportTheme(tags, name) {
  const t = (tags || '') + (name || '')
  if (t.includes('羽毛球')) return 'badminton'
  if (t.includes('篮球')) return 'basketball'
  if (t.includes('网球')) return 'tennis'
  return 'default'
}

export const SPORT_LABELS = {
  badminton: '羽毛球',
  basketball: '篮球',
  tennis: '网球',
  default: '综合运动'
}
