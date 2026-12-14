const beijingDate = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit',
})

export function currentBeijingMonth() {
  const parts = beijingDate.formatToParts()
  const year = parts.find(({ type }) => type === 'year')!.value
  const month = parts.find(({ type }) => type === 'month')!.value
  return `${year}-${month}`
}

export function yearText(year: number) {
  return String(year).padStart(4, '0')
}

export function formatMoney(value: string) {
  // 金额作为十进制字符串展示，避免汇总金额转换成浮点数时丢失分位。
  return value.replace(/\B(?=(?:\d{3})+\.)/g, ',')
}
