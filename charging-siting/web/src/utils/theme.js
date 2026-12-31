import * as echarts from 'echarts'

export const C = {
  blue: '#2457d6',
  lightBlue: '#60a5fa',
  teal: '#0d9488',
  green: '#16a34a',
  amber: '#d97706',
  red: '#dc2626',
  slate: '#64748b',
  purple: '#7c3aed',
  grid: '#eef2f8',
  axis: '#c9d5e6',
  text: '#4b5b70'
}

export const clusterColor = {
  '高需缺供区': '#dc2626',
  '成熟充足区': '#2457d6',
  '供需均衡区': '#0d9488',
  '潜力培育区': '#d97706'
}

let mapPromise = null
export function ensureShanghaiMap() {
  if (!mapPromise) {
    mapPromise = fetch('/shanghai.geojson')
      .then((r) => r.json())
      .then((geo) => {
        echarts.registerMap('shanghai', geo)
        return geo
      })
  }
  return mapPromise
}

export function fmt(n, digits = 0) {
  if (n === null || n === undefined || Number.isNaN(Number(n))) return '—'
  return Number(n).toLocaleString('zh-CN', { minimumFractionDigits: digits, maximumFractionDigits: digits })
}

export const tooltipStyle = {
  backgroundColor: '#0f2544',
  borderWidth: 0,
  padding: [9, 12],
  textStyle: { color: '#eaf2ff', fontSize: 12, lineHeight: 19 },
  extraCssText: 'border-radius:8px;box-shadow:0 8px 22px rgba(10,30,60,.25);'
}

export function geoAxis() {
  return {
    map: 'shanghai',
    roam: true,
    zoom: 1.04,
    layoutCenter: ['50%', '51%'],
    layoutSize: '112%',
    itemStyle: { areaColor: '#eef4fe', borderColor: '#ffffff', borderWidth: 1.2 },
    emphasis: { itemStyle: { areaColor: '#e0ecff' }, label: { show: false } },
    select: { disabled: true },
    label: { show: false }
  }
}
