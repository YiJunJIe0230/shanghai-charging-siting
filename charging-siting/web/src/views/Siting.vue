<template>
  <div class="page">
    <div v-if="err" class="error-box">{{ err }}</div>
    <div v-if="loading" class="loading">正在加载数据…</div>

    <template v-else>
      <div class="toolbar card">
        <div class="toolbar-left">
          <div class="card-title">选址候选点</div>
          <div class="card-desc">筛选条件：每区综合评分前 5，且满足“现状≤3 站、缺口≥0.8”或“缺口≥2.0”</div>
        </div>
        <div class="toolbar-right">
          <span class="count">共 <b>{{ filtered.length }}</b> 个候选点</span>
          <select v-model="districtFilter" class="ctl">
            <option value="">全部区域</option>
            <option v-for="d in districtOptions" :key="d.district" :value="d.district">{{ d.district }}</option>
          </select>
        </div>
      </div>

      <div class="grid main-grid">
        <div class="card map-card">
          <div class="card-head">
            <div>
              <div class="card-title">候选点空间分布</div>
              <div class="card-desc">颜色表示综合评分，点大小表示建议新增充电桩数，红色光圈为当前选中点</div>
            </div>
            <div class="card-extra">点击圆点可切换右侧详情</div>
          </div>
          <BaseChart :option="mapOption" :height="530" @chart-click="onMapClick" />
        </div>

        <div class="card detail-card" v-if="selected">
          <div class="detail-head">
            <div>
              <div class="detail-district">
                <span class="rank-badge">No.{{ selected.candidateRank }}</span>{{ selected.district }} · {{ selected.gridId }}
              </div>
              <div class="detail-coord">{{ selected.lng.toFixed(4) }}, {{ selected.lat.toFixed(4) }} · {{ selected.clusterName }}</div>
            </div>
            <div class="score-box">
              <div class="score-num">{{ selected.score }}</div>
              <div class="score-lab">综合评分</div>
            </div>
          </div>

          <div class="stat-grid">
            <div class="stat"><div class="s-val">{{ selected.predStations }}</div><div class="s-lab">预测需求（站）</div></div>
            <div class="stat"><div class="s-val">{{ selected.stationCnt }}</div><div class="s-lab">现状站点（座）</div></div>
            <div class="stat hot"><div class="s-val">+{{ selected.gap }}</div><div class="s-lab">供给缺口（站）</div></div>
            <div class="stat hot"><div class="s-val">{{ selected.suggestedPiles }}</div><div class="s-lab">建议新增（桩）</div></div>
          </div>

          <div class="sub-title">四维评分构成</div>
          <BaseChart :option="radarOption" :height="206" />

          <div class="sub-title">选址依据</div>
          <div class="reason">{{ selected.reason }}</div>

          <div class="poi-grid">
            <div><span>商业 POI</span><b>{{ selected.poiCommercial }}</b></div>
            <div><span>住宅 POI</span><b>{{ selected.poiResidential }}</b></div>
            <div><span>交通 POI</span><b>{{ selected.poiTransit }}</b></div>
            <div><span>医院 POI</span><b>{{ selected.poiHospital }}</b></div>
            <div><span>路网密度</span><b>{{ selected.roadDensity }} km/km²</b></div>
            <div><span>距市中心</span><b>{{ selected.distCenter }} km</b></div>
          </div>
        </div>
        <div class="card detail-card empty" v-else>
          <div class="empty-text">当前筛选条件下暂无候选点，请切换区域。</div>
        </div>
      </div>

      <div class="card">
        <div class="card-head">
          <div>
            <div class="card-title">候选点排名明细</div>
            <div class="card-desc">点击任意一行查看选址依据与评分构成</div>
          </div>
        </div>
        <div class="scroll table-wrap">
          <table class="data">
            <thead>
              <tr>
                <th>排名</th><th>网格</th><th>区域</th><th class="num">综合评分</th><th class="num">预测需求</th>
                <th class="num">现状站点</th><th class="num">供给缺口</th><th class="num">建议新增桩</th><th>分区类型</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="c in filtered" :key="c.gridId" :class="{ selected: selected && selected.gridId === c.gridId }" @click="select(c)">
                <td><span class="rank-badge small" :class="{ top: c.candidateRank <= 3 }">{{ c.candidateRank }}</span></td>
                <td>{{ c.gridId }}</td>
                <td>{{ c.district }}</td>
                <td class="num"><b class="score-text">{{ c.score }}</b></td>
                <td class="num">{{ c.predStations }}</td>
                <td class="num">{{ c.stationCnt }}</td>
                <td class="num gap-text">+{{ c.gap }}</td>
                <td class="num">{{ c.suggestedPiles }}</td>
                <td><span class="pill"><i class="dot" :style="{ background: clusterColor[c.clusterName] }"></i>{{ c.clusterName }}</span></td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import BaseChart from '../components/BaseChart.vue'
import { api } from '../api'
import { ensureShanghaiMap, geoAxis, clusterColor, tooltipStyle } from '../utils/theme'

const loading = ref(true)
const err = ref('')
const candidates = ref([])
const districtOptions = ref([])
const districtFilter = ref('')
const selected = ref(null)

const filtered = computed(() =>
  candidates.value
    .filter((c) => !districtFilter.value || c.district === districtFilter.value)
    .slice()
    .sort((a, b) => a.candidateRank - b.candidateRank)
)

watch(districtFilter, () => {
  selected.value = filtered.value[0] || null
})

watch(filtered, (list) => {
  if (!selected.value || !list.some((c) => c.gridId === selected.value.gridId)) {
    selected.value = list[0] || null
  }
})

function select(c) {
  selected.value = c
}

function onMapClick(params) {
  if (params && params.seriesName === '候选点' && params.data && params.data[4]) {
    const hit = filtered.value.find((c) => c.gridId === params.data[4])
    if (hit) selected.value = hit
  }
}

const mapOption = computed(() => {
  const data = filtered.value.map((c) => [c.lng, c.lat, c.score, c.suggestedPiles, c.gridId, c.district])
  const series = [
    {
      name: '候选点',
      type: 'scatter',
      coordinateSystem: 'geo',
      data,
      symbolSize: (val) => 9 + Math.min(16, val[3] * 0.42),
      itemStyle: { borderColor: '#ffffff', borderWidth: 1, opacity: 0.92 },
      emphasis: { scale: 1.25 }
    }
  ]
  if (selected.value) {
    series.push({
      name: '选中',
      type: 'effectScatter',
      coordinateSystem: 'geo',
      data: [[selected.value.lng, selected.value.lat, selected.value.gridId, selected.value.district]],
      symbolSize: 18,
      showEffectOn: 'render',
      rippleEffect: { brushType: 'stroke', scale: 3.2, period: 4 },
      itemStyle: { color: 'rgba(220,38,38,.12)', borderColor: '#dc2626', borderWidth: 2 },
      silent: true,
      zlevel: 2
    })
  }
  return {
    tooltip: {
      ...tooltipStyle,
      trigger: 'item',
      formatter: (p) => {
        if (p.seriesName !== '候选点') return ''
        const v = p.value
        return `<b>${v[5]} · ${v[4]}</b><br/>综合评分：${v[2]}<br/>建议新增：${v[3]} 个充电桩<br/><span style="opacity:.75">点击查看详情</span>`
      }
    },
    visualMap: {
      type: 'continuous', dimension: 2, min: 35, max: 75, calculable: false, orient: 'vertical',
      right: 8, top: 60, itemWidth: 9, itemHeight: 110, text: ['评分高', '评分低'], textGap: 8,
      textStyle: { color: '#7b8aa0', fontSize: 10 },
      inRange: { color: ['#93c5fd', '#fcd34d', '#fb923c', '#dc2626'] }
    },
    geo: geoAxis(),
    series
  }
})

const radarOption = computed(() => {
  const s = selected.value
  if (!s) return {}
  return {
    tooltip: { ...tooltipStyle, trigger: 'item' },
    radar: {
      center: ['50%', '52%'],
      radius: '64%',
      splitNumber: 4,
      indicator: [
        { name: '缺口强度 45%', max: 1 },
        { name: '可达性 20%', max: 1 },
        { name: '场景兼容 20%', max: 1 },
        { name: '覆盖公平 15%', max: 1 }
      ],
      axisName: { color: '#5b6b80', fontSize: 10 },
      splitLine: { lineStyle: { color: '#e3ebf6' } },
      splitArea: { areaStyle: { color: ['#fbfdff', '#f4f8ff'] } },
      axisLine: { lineStyle: { color: '#e3ebf6' } }
    },
    series: [
      {
        type: 'radar',
        symbolSize: 4,
        data: [
          {
            value: [s.gapNorm, s.accessNorm, s.scenarioNorm, s.coverageNorm],
            name: '评分构成',
            lineStyle: { color: '#2457d6', width: 2 },
            itemStyle: { color: '#2457d6' },
            areaStyle: { color: 'rgba(36,87,214,.18)' }
          }
        ]
      }
    ]
  }
})

onMounted(async () => {
  try {
    await ensureShanghaiMap()
    const [cd, ds] = await Promise.all([api.candidates('', 100), api.districtStats()])
    candidates.value = cd
    districtOptions.value = ds
    selected.value = cd[0] || null
  } catch (e) {
    err.value = '数据加载失败：' + e.message
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.toolbar { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 13px 18px; }
.toolbar-left .card-desc { margin-top: 3px; }
.toolbar-right { display: flex; align-items: center; gap: 12px; flex: none; }
.count { font-size: 12px; color: #64748b; }
.count b { color: #2457d6; font-size: 15px; }
.main-grid { grid-template-columns: minmax(0, 1.55fr) minmax(340px, 1fr); align-items: stretch; }
.detail-card { display: flex; flex-direction: column; min-width: 0; }
.detail-card.empty { align-items: center; justify-content: center; }
.empty-text { color: #94a3b8; font-size: 13px; }
.detail-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 10px; }
.detail-district { font-size: 16px; font-weight: 700; color: #13243d; display: flex; align-items: center; gap: 8px; }
.detail-coord { font-size: 11px; color: #8694a8; margin-top: 5px; }
.rank-badge { display: inline-block; font-size: 11px; font-weight: 700; color: #b91c1c; background: #fef2f2; padding: 2px 7px; border-radius: 6px; }
.rank-badge.small { font-size: 10px; padding: 1px 5px; background: #f1f5fb; color: #64748b; }
.rank-badge.small.top { background: #fef2f2; color: #b91c1c; }
.score-box { text-align: right; flex: none; }
.score-num { font-size: 30px; font-weight: 700; color: #2457d6; line-height: 1; letter-spacing: -1px; }
.score-lab { font-size: 10px; color: #8694a8; margin-top: 4px; }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; margin-top: 14px; }
.stat { background: #f7faff; border: 1px solid #e9f0fb; border-radius: 10px; padding: 9px 6px; text-align: center; }
.stat.hot { background: #fff8f1; border-color: #fde8d3; }
.s-val { font-size: 17px; font-weight: 700; color: #16325b; font-variant-numeric: tabular-nums; }
.stat.hot .s-val { color: #c2410c; }
.s-lab { font-size: 10px; color: #7b8aa0; margin-top: 3px; }
.sub-title { font-size: 12px; font-weight: 700; color: #33475f; margin: 14px 0 4px; }
.reason { font-size: 12px; line-height: 1.75; color: #3f5168; background: #f7faff; border-left: 3px solid #93b4f5; padding: 9px 11px; border-radius: 0 8px 8px 0; }
.poi-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 6px 12px; margin-top: 12px; }
.poi-grid div { display: flex; flex-direction: column; gap: 2px; }
.poi-grid span { font-size: 10px; color: #8694a8; }
.poi-grid b { font-size: 12px; color: #243b59; font-weight: 600; }
.table-wrap { max-height: 330px; margin-top: 6px; }
table.data tbody tr { cursor: pointer; }
table.data tbody tr.selected { background: #eff6ff; }
table.data tbody tr.selected td:first-child { box-shadow: inset 3px 0 0 #2457d6; }
.score-text { color: #2457d6; }
.gap-text { color: #c2410c; font-weight: 600; }
@media (max-width: 1360px) { .main-grid { grid-template-columns: 1fr; } }
</style>
