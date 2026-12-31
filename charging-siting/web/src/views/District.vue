<template>
  <div class="page">
    <div v-if="err" class="error-box">{{ err }}</div>
    <div v-if="loading" class="loading">正在加载数据…</div>

    <template v-else>
      <div class="kpi-row four">
        <KpiCard label="覆盖区域" value="16" unit="个区"
                 :foot="`${overviewGridCnt} 个 2 km 网格 · 有效网格`" accent="#2457d6" />
        <KpiCard label="站点最多" :value="mostStation.district" unit=""
                 :foot="`${mostStation.stationCnt} 座站点 · 占全市 ${(mostStation.stationCnt / totalStation * 100).toFixed(1)}%`" accent="#0d9488" />
        <KpiCard label="每万人站点数最高" :value="highestDensity.district" unit=""
                 :foot="`${highestDensity.stationsPer10k} 站/万人 · 中心城区`" accent="#7c3aed" />
        <KpiCard label="供给缺口最大" :value="mostGap.district" unit=""
                 :foot="`缺口合计 ${mostGap.totalGap} 站 · ${mostGap.highGapGrids} 个高缺口网格`" accent="#d97706" />
      </div>

      <div class="grid row-table">
        <div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">16 个区充电设施与需求缺口</div>
              <div class="card-desc">按现状站点数降序 · 缺口 = 预测需求 − 现状站点（仅正缺口累加）</div>
            </div>
          </div>
          <div class="scroll table-wrap">
            <table class="data">
              <thead>
                <tr>
                  <th>#</th><th>区域</th><th class="num">常住人口(万)</th><th class="num">站点数</th>
                  <th class="num">充电桩数</th><th class="num">预测需求</th><th class="num">缺口合计</th>
                  <th class="num">覆盖率</th><th class="num">站/万人</th><th class="num">候选点</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="d in districts" :key="d.district">
                  <td><span class="rank" :class="{ top: d.rankByStation <= 3 }">{{ d.rankByStation }}</span></td>
                  <td><b>{{ d.district }}</b></td>
                  <td class="num">{{ (d.population / 10000).toFixed(0) }}</td>
                  <td class="num">{{ d.stationCnt }}</td>
                  <td class="num">{{ d.pileCnt.toLocaleString() }}</td>
                  <td class="num">{{ Math.round(d.predStations) }}</td>
                  <td class="num"><span class="gap" :class="{ big: d.totalGap >= 30 }">+{{ d.totalGap }}</span></td>
                  <td class="num">{{ (d.coverageRate * 100).toFixed(1) }}%</td>
                  <td class="num">{{ d.stationsPer10k }}</td>
                  <td class="num">{{ d.candidateCnt }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>

        <div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">人口规模与站点数量</div>
              <div class="card-desc">气泡大小 = 充电桩数，颜色由蓝到红表示缺口合计增大</div>
            </div>
          </div>
          <BaseChart :option="bubbleOption" :height="430" />
        </div>
      </div>

      <div class="grid row-three">
        <div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">运营商站点数量</div>
              <div class="card-desc">按站点数降序 · 演示数据中的运营商分布</div>
            </div>
          </div>
          <BaseChart :option="operatorOption" :height="290" />
        </div>
        <div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">公共 / 专用站点结构</div>
              <div class="card-desc">站点数与充电桩数占比</div>
            </div>
          </div>
          <BaseChart :option="typeOption" :height="290" />
        </div>
        <div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">每万人站点数</div>
              <div class="card-desc">站点数 / 常住人口（万人）· 衡量相对覆盖水平</div>
            </div>
          </div>
          <BaseChart :option="densityOption" :height="290" />
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import BaseChart from '../components/BaseChart.vue'
import KpiCard from '../components/KpiCard.vue'
import { api } from '../api'
import { tooltipStyle } from '../utils/theme'

const loading = ref(true)
const err = ref('')
const districts = ref([])
const stationStats = ref(null)

const totalStation = computed(() => districts.value.reduce((s, d) => s + d.stationCnt, 0))
const overviewGridCnt = computed(() => districts.value.reduce((s, d) => s + d.gridCnt, 0) || 1995)
const mostStation = computed(() => districts.value[0] || {})
const highestDensity = computed(() =>
  districts.value.slice().sort((a, b) => b.stationsPer10k - a.stationsPer10k)[0] || {}
)
const mostGap = computed(() => districts.value.slice().sort((a, b) => b.totalGap - a.totalGap)[0] || {})

function gapColor(v) {
  if (v >= 60) return '#dc2626'
  if (v >= 30) return '#fb923c'
  if (v >= 10) return '#fcd34d'
  return '#93c5fd'
}

const bubbleOption = computed(() => ({
  tooltip: {
    ...tooltipStyle,
    trigger: 'item',
    formatter: (p) => {
      const v = p.value
      return `<b>${v[3]}</b><br/>人口：${v[0]} 万人<br/>站点：${v[1]} 座<br/>充电桩：${v[2].toLocaleString()} 根<br/>缺口合计：+${v[4]} 站<br/>每万人站点：${v[5]}`
    }
  },
  grid: { left: 48, right: 22, top: 22, bottom: 46 },
  xAxis: {
    type: 'value', name: '常住人口（万人）', nameLocation: 'middle', nameGap: 30,
    nameTextStyle: { color: '#7b8aa0', fontSize: 11 },
    splitLine: { lineStyle: { color: '#eef2f8' } }, axisLabel: { color: '#8694a8', fontSize: 10 }
  },
  yAxis: {
    type: 'value', name: '站点数', nameTextStyle: { color: '#7b8aa0', fontSize: 11 },
    splitLine: { lineStyle: { color: '#eef2f8' } }, axisLabel: { color: '#8694a8', fontSize: 10 }
  },
  series: [
    {
      type: 'scatter',
      data: districts.value.map((d) => ({
        value: [Math.round(d.population / 10000), d.stationCnt, d.pileCnt, d.district, d.totalGap, d.stationsPer10k],
        itemStyle: { color: gapColor(d.totalGap), opacity: 0.86, borderColor: '#fff', borderWidth: 0.8 }
      })),
      symbolSize: (val) => 9 + Math.sqrt(val[2]) * 0.32,
      label: {
        show: true, position: 'top', fontSize: 10, color: '#5b6b80',
        formatter: (p) => p.value[3].replace('新区', '').replace('区', '')
      },
      labelLayout: { hideOverlap: true }
    }
  ]
}))

const operatorOption = computed(() => {
  const rows = (stationStats.value?.operators || []).slice().reverse()
  return {
    tooltip: {
      ...tooltipStyle, trigger: 'axis', axisPointer: { type: 'shadow' },
      formatter: (ps) => {
        const r = rows[ps[0].dataIndex]
        return `<b>${r.operator}</b><br/>站点：${r.stationCnt} 座（${(r.stationShare * 100).toFixed(1)}%）<br/>充电桩：${r.pileCnt.toLocaleString()} 根（${(r.pileShare * 100).toFixed(1)}%）`
      }
    },
    grid: { left: 64, right: 42, top: 6, bottom: 18 },
    xAxis: { type: 'value', splitLine: { lineStyle: { color: '#eef2f8' } }, axisLabel: { color: '#8694a8', fontSize: 10 } },
    yAxis: { type: 'category', data: rows.map((r) => r.operator), axisLine: { show: false }, axisTick: { show: false }, axisLabel: { color: '#4b5b70', fontSize: 11 } },
    series: [
      {
        type: 'bar', barWidth: 10, data: rows.map((r) => r.stationCnt),
        itemStyle: { color: '#3b82f6', borderRadius: [0, 4, 4, 0] },
        label: { show: true, position: 'right', color: '#64748b', fontSize: 10 }
      }
    ]
  }
})

const typeOption = computed(() => {
  const rows = stationStats.value?.types || []
  return {
    tooltip: {
      ...tooltipStyle, trigger: 'item',
      formatter: (p) => {
        const r = rows.find((x) => x.stationType === p.name)
        return `<b>${p.name}站点</b><br/>站点：${p.value} 座（${(r.stationShare * 100).toFixed(1)}%）<br/>充电桩：${r.pileCnt.toLocaleString()} 根（${(r.pileShare * 100).toFixed(1)}%）<br/>其中快充桩：${r.fastPileCnt.toLocaleString()} 根`
      }
    },
    legend: { bottom: 2, icon: 'circle', itemWidth: 8, itemHeight: 8, textStyle: { color: '#4b5b70', fontSize: 11 } },
    series: [
      {
        type: 'pie', radius: ['50%', '72%'], center: ['50%', '46%'],
        label: { show: true, formatter: '{b}\n{d}%', fontSize: 11, color: '#33475f', lineHeight: 16 },
        labelLine: { length: 8, length2: 6 },
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        data: rows.map((r) => ({
          name: r.stationType, value: r.stationCnt,
          itemStyle: { color: r.stationType === '公共' ? '#2457d6' : '#0d9488' }
        }))
      }
    ],
    graphic: [
      { type: 'text', left: 'center', top: '38%', style: { text: String(rows.reduce((s, r) => s + r.stationCnt, 0)), fontSize: 22, fontWeight: 700, fill: '#13243d', textAlign: 'center' } },
      { type: 'text', left: 'center', top: '46%', style: { text: '站点总数', fontSize: 10, fill: '#8694a8', textAlign: 'center' } }
    ]
  }
})

const densityOption = computed(() => {
  const rows = districts.value.slice().sort((a, b) => a.stationsPer10k - b.stationsPer10k)
  return {
    tooltip: {
      ...tooltipStyle, trigger: 'axis', axisPointer: { type: 'shadow' },
      formatter: (ps) => `${ps[0].name}：${ps[0].value} 站/万人`
    },
    grid: { left: 68, right: 38, top: 6, bottom: 18 },
    xAxis: { type: 'value', splitLine: { lineStyle: { color: '#eef2f8' } }, axisLabel: { color: '#8694a8', fontSize: 10 } },
    yAxis: {
      type: 'category', data: rows.map((d) => d.district.replace('新区', '').replace('区', '')),
      axisLine: { show: false }, axisTick: { show: false }, axisLabel: { color: '#4b5b70', fontSize: 10 }
    },
    series: [
      {
        type: 'bar', barWidth: 7, data: rows.map((d) => d.stationsPer10k),
        itemStyle: {
          color: (p) => (rows[p.dataIndex].stationsPer10k >= 2.0 ? '#0d9488' : '#94b8f5'),
          borderRadius: [0, 3, 3, 0]
        },
        label: { show: true, position: 'right', color: '#64748b', fontSize: 9 }
      }
    ]
  }
})

onMounted(async () => {
  try {
    const [ds, ss] = await Promise.all([api.districtStats(), api.stationStats()])
    districts.value = ds
    stationStats.value = ss
  } catch (e) {
    err.value = '数据加载失败：' + e.message
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.kpi-row.four { grid-template-columns: repeat(4, minmax(0, 1fr)); }
.row-table { grid-template-columns: minmax(0, 1.45fr) minmax(360px, 1fr); align-items: stretch; }
.table-wrap { max-height: 470px; }
.rank { display: inline-block; width: 20px; height: 20px; line-height: 20px; text-align: center; border-radius: 6px; background: #f1f5fb; color: #64748b; font-size: 11px; font-weight: 700; }
.rank.top { background: #eef4ff; color: #2457d6; }
.gap { color: #64748b; }
.gap.big { color: #c2410c; font-weight: 700; }
.row-three { grid-template-columns: repeat(3, minmax(0, 1fr)); }
@media (max-width: 1360px) {
  .row-table { grid-template-columns: 1fr; }
  .row-three { grid-template-columns: 1fr; }
}
</style>
