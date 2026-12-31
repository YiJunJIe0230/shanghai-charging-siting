<template>
  <div class="page">
    <div v-if="err" class="error-box">{{ err }}</div>
    <div v-if="loading" class="loading">正在加载数据…</div>

    <template v-else-if="overview">
      <div class="kpi-row">
        <KpiCard label="充电站总数" :value="overview.stationCnt" unit="座"
                 :foot="`覆盖 ${overview.coveredGrids} / ${overview.gridCnt} 个网格（${(overview.coveredGrids / overview.gridCnt * 100).toFixed(1)}%）`"
                 accent="#2457d6" />
        <KpiCard label="充电桩总数" :value="overview.pileCnt" unit="根"
                 :foot="`平均 ${(overview.pileCnt / overview.stationCnt).toFixed(1)} 根/站 · 公共+专用`"
                 accent="#0d9488" />
        <KpiCard label="预测站点需求" :value="Math.round(overview.predStations)" unit="座"
                 :foot="`模型 R² ${overview.modelR2} · 全网格汇总`" accent="#7c3aed" />
        <KpiCard label="供给缺口合计" :value="overview.totalGap" :digits="1" unit="座"
                 :foot="`高缺口网格（缺口≥1）${overview.highGapGrids} 个`" accent="#d97706" />
        <KpiCard label="选址候选点" :value="overview.candidateCnt" unit="个"
                 foot="每区最多 5 个 · 按综合评分排序" accent="#dc2626" />
      </div>

      <div class="grid top-grid">
        <div class="card map-card">
          <div class="card-head">
            <div>
              <div class="card-title">上海充电设施供需缺口分布</div>
              <div class="card-desc">2 km 网格 · 颜色表示供给缺口（预测需求 − 现状站点），点大小表示现状站点数</div>
            </div>
            <div class="card-extra">滚轮缩放 · 拖动平移</div>
          </div>
          <BaseChart :option="mapOption" :height="552" />
        </div>

        <div class="side-col">
          <div class="card">
            <div class="card-head">
              <div>
                <div class="card-title">网格聚类分区</div>
                <div class="card-desc">KMeans k=4 · 按需求—供给特征聚类</div>
              </div>
            </div>
            <BaseChart :option="clusterOption" :height="212" />
          </div>

          <div class="card cand-card">
            <div class="card-head">
              <div>
                <div class="card-title">选址候选点 Top 6</div>
                <div class="card-desc">综合评分 = 缺口 45% + 可达性 20% + 场景 20% + 覆盖 15%</div>
              </div>
              <router-link to="/siting" class="card-extra link">全部 {{ overview.candidateCnt }} 个 →</router-link>
            </div>
            <div class="cand-list scroll">
              <div v-for="c in topCandidates" :key="c.gridId" class="cand-item">
                <div class="cand-rank" :class="{ top: c.candidateRank <= 3 }">{{ c.candidateRank }}</div>
                <div class="cand-main">
                  <div class="cand-name">{{ c.district }} · {{ c.gridId }}</div>
                  <div class="cand-meta">预测 {{ c.predStations }} 站 / 现状 {{ c.stationCnt }} 站 · 缺口 {{ c.gap }}</div>
                </div>
                <div class="cand-right">
                  <div class="cand-score">{{ c.score }}</div>
                  <div class="cand-piles">建议 +{{ c.suggestedPiles }} 桩</div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div class="grid bottom-grid">
        <div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">各区现状站点与预测需求对比</div>
              <div class="card-desc">单位：站点数（座）· 按现状站点数降序</div>
            </div>
          </div>
          <BaseChart :option="districtOption" :height="292" />
        </div>

        <div class="card model-card">
          <div class="card-head">
            <div>
              <div class="card-title">需求预测模型摘要</div>
              <div class="card-desc">Spark MLlib GBTRegressor · 目标变量 log(1+站点数)</div>
            </div>
            <router-link to="/predict" class="card-extra link">更多 →</router-link>
          </div>
          <div class="metric-row">
            <div class="metric">
              <div class="m-val">{{ metrics?.metrics?.r2Log ?? '—' }}</div>
              <div class="m-lab">测试集 R²（对数尺度）</div>
            </div>
            <div class="metric">
              <div class="m-val">{{ metrics?.metrics?.rmseLog ?? '—' }}</div>
              <div class="m-lab">测试集 RMSE</div>
            </div>
            <div class="metric">
              <div class="m-val">{{ metrics?.metrics?.maeCnt ?? '—' }}</div>
              <div class="m-lab">站点数 MAE</div>
            </div>
          </div>
          <div class="feat-title">特征重要性 Top 6</div>
          <div class="feat-list">
            <div v-for="f in topFeatures" :key="f.feature" class="feat-item">
              <div class="feat-name">{{ f.featureLabel }}</div>
              <div class="feat-bar"><span :style="{ width: (f.importance / maxImp * 100) + '%' }"></span></div>
              <div class="feat-val">{{ f.importance.toFixed(3) }}</div>
            </div>
          </div>
          <div class="model-note">
            训练 / 测试：{{ metrics?.metrics?.trainCnt }} / {{ metrics?.metrics?.testCnt }} 条 · 随机种子 {{ metrics?.metrics?.seed }}
          </div>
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
import { ensureShanghaiMap, geoAxis, clusterColor, tooltipStyle } from '../utils/theme'

const loading = ref(true)
const err = ref('')
const overview = ref(null)
const clusters = ref([])
const districts = ref([])
const grids = ref([])
const candidates = ref([])
const metrics = ref(null)

const mapPoints = computed(() =>
  grids.value
    .filter((d) => d.stationCnt > 0 || d.gap >= 0.5)
    .map((d) => [d.lng, d.lat, d.stationCnt, d.gap, d.predStations, d.district, d.gridId, d.clusterName])
)

const mapOption = computed(() => ({
  animationDuration: 500,
  tooltip: {
    ...tooltipStyle,
    trigger: 'item',
    formatter: (p) => {
      const v = p.value
      if (!Array.isArray(v)) return ''
      return `<b>${v[5]} · ${v[6]}</b><br/>现状站点：${v[2]} 座<br/>预测需求：${v[4]} 座<br/>供给缺口：<b style="color:${v[3] > 0 ? '#fca5a5' : '#86efac'}">${v[3]}</b> 座<br/>分区类型：${v[7]}`
    }
  },
  visualMap: {
    type: 'continuous',
    dimension: 3,
    min: 0,
    max: 5,
    calculable: false,
    orient: 'vertical',
    right: 8,
    top: 60,
    itemWidth: 9,
    itemHeight: 120,
    text: ['缺口大', '无缺口'],
    textGap: 8,
    textStyle: { color: '#7b8aa0', fontSize: 10 },
    inRange: { color: ['#a8c8ff', '#fde68a', '#fb923c', '#dc2626'] }
  },
  geo: geoAxis(),
  series: [
    {
      name: '网格',
      type: 'scatter',
      coordinateSystem: 'geo',
      data: mapPoints.value,
      symbolSize: (val) => 5 + Math.min(11, val[2] * 0.35 + Math.max(0, val[3]) * 1.4),
      itemStyle: { borderColor: 'rgba(255,255,255,.55)', borderWidth: 0.5, opacity: 0.88 },
      emphasis: { scale: 1.5, itemStyle: { borderColor: '#fff', borderWidth: 1 } }
    }
  ]
}))

const clusterOption = computed(() => ({
  tooltip: {
    ...tooltipStyle,
    trigger: 'item',
    formatter: (p) => `${p.marker} ${p.name}<br/>网格数：${p.value} 个（${p.percent}%）`
  },
  legend: {
    orient: 'vertical',
    right: 6,
    top: 'center',
    icon: 'circle',
    itemWidth: 8,
    itemHeight: 8,
    itemGap: 11,
    textStyle: { color: '#4b5b70', fontSize: 11 },
    formatter: (name) => {
      const c = clusters.value.find((x) => x.clusterName === name)
      return `${name}  ${c ? c.gridCnt : ''}`
    }
  },
  series: [
    {
      type: 'pie',
      radius: ['48%', '70%'],
      center: ['32%', '50%'],
      avoidLabelOverlap: true,
      label: { show: false },
      itemStyle: { borderColor: '#fff', borderWidth: 2 },
      data: clusters.value.map((c) => ({
        name: c.clusterName,
        value: c.gridCnt,
        itemStyle: { color: clusterColor[c.clusterName] || '#64748b' }
      }))
    }
  ]
}))

const districtOption = computed(() => {
  const rows = [...districts.value].sort((a, b) => a.rankByStation - b.rankByStation)
  return {
    tooltip: { ...tooltipStyle, trigger: 'axis', axisPointer: { type: 'shadow' } },
    legend: { right: 4, top: 0, itemWidth: 10, itemHeight: 10, icon: 'roundRect', textStyle: { color: '#4b5b70', fontSize: 11 } },
    grid: { left: 44, right: 8, top: 32, bottom: 38 },
    xAxis: {
      type: 'category',
      data: rows.map((d) => d.district.replace('新区', '').replace('区', '')),
      axisLine: { lineStyle: { color: '#c9d5e6' } },
      axisTick: { show: false },
      axisLabel: { color: '#4b5b70', fontSize: 10, interval: 0, margin: 10 }
    },
    yAxis: {
      type: 'value',
      name: '站点数',
      nameTextStyle: { color: '#8694a8', fontSize: 10 },
      splitLine: { lineStyle: { color: '#eef2f8' } },
      axisLabel: { color: '#8694a8', fontSize: 10 }
    },
    series: [
      {
        name: '现状站点',
        type: 'bar',
        barWidth: 9,
        itemStyle: { color: '#2457d6', borderRadius: [3, 3, 0, 0] },
        data: rows.map((d) => d.stationCnt)
      },
      {
        name: '预测需求',
        type: 'bar',
        barWidth: 9,
        itemStyle: { color: '#f59e0b', borderRadius: [3, 3, 0, 0] },
        data: rows.map((d) => Math.round(d.predStations))
      }
    ]
  }
})

const topCandidates = computed(() => candidates.value.slice(0, 6))
const topFeatures = computed(() => (metrics.value?.features || []).slice(0, 6))
const maxImp = computed(() => Math.max(0.0001, ...topFeatures.value.map((f) => f.importance)))

onMounted(async () => {
  try {
    await ensureShanghaiMap()
    const [ov, cl, ds, gd, cd, mm] = await Promise.all([
      api.overview(),
      api.clusterSummary(),
      api.districtStats(),
      api.mapDemand(),
      api.candidates('', 6),
      api.modelMetrics()
    ])
    overview.value = ov
    clusters.value = cl
    districts.value = ds
    grids.value = gd
    candidates.value = cd
    metrics.value = mm
  } catch (e) {
    err.value = '数据加载失败：' + e.message
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.top-grid { grid-template-columns: minmax(0, 1.85fr) minmax(340px, 1fr); align-items: stretch; }
.side-col { display: flex; flex-direction: column; gap: 16px; min-width: 0; min-height: 0; }
.cand-card { flex: 1; min-height: 0; display: flex; flex-direction: column; }
.cand-card .cand-list { flex: 1; overflow: auto; margin-top: 6px; padding-right: 2px; }
.cand-item { display: flex; align-items: center; gap: 10px; padding: 8px 2px; border-bottom: 1px dashed #edf1f8; }
.cand-item:last-child { border-bottom: none; }
.cand-rank { width: 22px; height: 22px; border-radius: 7px; background: #f1f5fb; color: #64748b; font-size: 11px; font-weight: 700; display: flex; align-items: center; justify-content: center; flex: none; }
.cand-rank.top { background: #fef2f2; color: #b91c1c; }
.cand-main { flex: 1; min-width: 0; }
.cand-name { font-size: 12px; font-weight: 600; color: #16283f; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.cand-meta { font-size: 11px; color: #8694a8; margin-top: 2px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.cand-right { text-align: right; flex: none; }
.cand-score { font-size: 15px; font-weight: 700; color: #2457d6; line-height: 1.1; }
.cand-piles { font-size: 10px; color: #b45309; margin-top: 2px; }
.link { color: #2457d6; }
.bottom-grid { grid-template-columns: minmax(0, 1.55fr) minmax(320px, 1fr); align-items: stretch; }
.metric-row { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; margin-top: 10px; }
.metric { background: #f7faff; border: 1px solid #e9f0fb; border-radius: 10px; padding: 10px 8px; text-align: center; }
.m-val { font-size: 20px; font-weight: 700; color: #15315a; font-variant-numeric: tabular-nums; }
.m-lab { font-size: 10px; color: #7b8aa0; margin-top: 4px; }
.feat-title { font-size: 12px; font-weight: 600; color: #33475f; margin: 14px 0 8px; }
.feat-item { display: flex; align-items: center; gap: 8px; margin-bottom: 7px; }
.feat-name { width: 96px; font-size: 11px; color: #4b5b70; flex: none; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.feat-bar { flex: 1; height: 7px; background: #eef3fb; border-radius: 4px; overflow: hidden; }
.feat-bar span { display: block; height: 100%; border-radius: 4px; background: linear-gradient(90deg, #60a5fa, #2457d6); }
.feat-val { width: 38px; text-align: right; font-size: 11px; color: #33475f; font-variant-numeric: tabular-nums; }
.model-note { font-size: 11px; color: #8694a8; margin-top: 10px; }
</style>
