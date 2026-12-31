<template>
  <div class="page">
    <div v-if="err" class="error-box">{{ err }}</div>
    <div v-if="loading" class="loading">正在加载数据…</div>

    <template v-else>
      <div class="kpi-row four">
        <KpiCard label="测试集 R²" :value="mm?.metrics?.r2Log ?? 0" :digits="4" unit=""
                 :foot="`对数尺度 · 测试 ${mm?.metrics?.testCnt} 条`" accent="#2457d6" />
        <KpiCard label="测试集 RMSE" :value="mm?.metrics?.rmseLog ?? 0" :digits="4" unit=""
                 foot="对数尺度 · 越小越好" accent="#0d9488" />
        <KpiCard label="站点数 MAE" :value="mm?.metrics?.maeCnt ?? 0" :digits="2" unit="站"
                 foot="折算回站点数后的平均绝对误差" accent="#d97706" />
        <KpiCard label="样本划分" :value="`${mm?.metrics?.trainCnt} / ${mm?.metrics?.testCnt}`" unit=""
                 foot="训练 / 测试（8:2，随机种子 225）" accent="#7c3aed" />
      </div>

      <div class="grid two-uneven">
        <div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">各区现状站点与预测需求</div>
              <div class="card-desc">预测值由 GBT 模型逐网格输出后按区汇总；按预测需求降序</div>
            </div>
          </div>
          <BaseChart :option="districtOption" :height="310" />
        </div>
        <div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">特征重要性 Top 10</div>
              <div class="card-desc">12 个特征：人口、8 类 POI、路网密度与区位距离</div>
            </div>
          </div>
          <BaseChart :option="featureOption" :height="310" />
        </div>
      </div>

      <div class="grid two">
        <div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">网格需求预测热力图</div>
              <div class="card-desc">颜色与点大小均表示预测站点需求，红点为高需求区</div>
            </div>
            <div class="card-extra">2 km 网格 · {{ grids.length }} 个</div>
          </div>
          <BaseChart :option="demandMapOption" :height="470" />
        </div>
        <div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">供需匹配与聚类分区</div>
              <div class="card-desc">横轴现状站点、纵轴预测需求；对角线上方为供给不足</div>
            </div>
            <div class="card-extra">KMeans k=4</div>
          </div>
          <BaseChart :option="scatterOption" :height="470" />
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
const mm = ref(null)
const districts = ref([])
const grids = ref([])

const districtOption = computed(() => {
  const rows = [...districts.value].sort((a, b) => b.predStations - a.predStations)
  return {
    tooltip: { ...tooltipStyle, trigger: 'axis', axisPointer: { type: 'shadow' } },
    legend: { right: 4, top: 0, itemWidth: 10, itemHeight: 10, icon: 'roundRect', textStyle: { color: '#4b5b70', fontSize: 11 } },
    grid: { left: 44, right: 8, top: 34, bottom: 44 },
    xAxis: {
      type: 'category',
      data: rows.map((d) => d.district.replace('新区', '').replace('区', '')),
      axisLine: { lineStyle: { color: '#c9d5e6' } },
      axisTick: { show: false },
      axisLabel: { color: '#4b5b70', fontSize: 10, interval: 0, rotate: 30, margin: 10 }
    },
    yAxis: {
      type: 'value',
      name: '站点数',
      nameTextStyle: { color: '#8694a8', fontSize: 10 },
      splitLine: { lineStyle: { color: '#eef2f8' } },
      axisLabel: { color: '#8694a8', fontSize: 10 }
    },
    series: [
      { name: '现状站点', type: 'bar', barWidth: 9, itemStyle: { color: '#2457d6', borderRadius: [3, 3, 0, 0] }, data: rows.map((d) => d.stationCnt) },
      { name: '预测需求', type: 'bar', barWidth: 9, itemStyle: { color: '#f59e0b', borderRadius: [3, 3, 0, 0] }, data: rows.map((d) => Math.round(d.predStations)) }
    ]
  }
})

const featureOption = computed(() => {
  const rows = (mm.value?.features || []).slice(0, 10).slice().reverse()
  return {
    tooltip: {
      ...tooltipStyle,
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (ps) => `${ps[0].name}<br/>重要性：<b>${Number(ps[0].value).toFixed(4)}</b>`
    },
    grid: { left: 104, right: 42, top: 8, bottom: 22 },
    xAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#eef2f8' } },
      axisLabel: { color: '#8694a8', fontSize: 10 }
    },
    yAxis: {
      type: 'category',
      data: rows.map((f) => f.featureLabel),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#4b5b70', fontSize: 11 }
    },
    series: [
      {
        type: 'bar',
        barWidth: 11,
        data: rows.map((f) => f.importance),
        itemStyle: { color: '#3b82f6', borderRadius: [0, 4, 4, 0] },
        label: { show: true, position: 'right', color: '#64748b', fontSize: 10, formatter: (p) => Number(p.value).toFixed(3) }
      }
    ]
  }
})

const demandPoints = computed(() =>
  grids.value
    .filter((d) => d.predStations >= 0.5 || d.stationCnt > 0)
    .map((d) => [d.lng, d.lat, d.predStations, d.stationCnt, d.gap, d.district, d.clusterName])
)

const demandMapOption = computed(() => ({
  tooltip: {
    ...tooltipStyle,
    trigger: 'item',
    formatter: (p) => {
      const v = p.value
      if (!Array.isArray(v)) return ''
      return `<b>${v[5]}</b><br/>预测需求：${v[2]} 站<br/>现状站点：${v[3]} 座<br/>缺口：${v[4]} 站<br/>分区：${v[6]}`
    }
  },
  visualMap: {
    type: 'continuous', dimension: 2, min: 0, max: 20, calculable: false, orient: 'vertical',
    right: 8, top: 56, itemWidth: 9, itemHeight: 110, text: ['高需求', '低需求'],
    textGap: 8, textStyle: { color: '#7b8aa0', fontSize: 10 },
    inRange: { color: ['#c7dcff', '#7db3ff', '#fcd34d', '#f97316', '#dc2626'] }
  },
  geo: geoAxis(),
  series: [
    {
      type: 'scatter', coordinateSystem: 'geo', data: demandPoints.value,
      symbolSize: (val) => 4 + Math.min(12, val[2] * 0.38),
      itemStyle: { borderColor: 'rgba(255,255,255,.5)', borderWidth: 0.5, opacity: 0.9 },
      emphasis: { scale: 1.5 }
    }
  ]
}))

const scatterOption = computed(() => {
  const names = Object.keys(clusterColor)
  const series = names.map((name) => ({
    name,
    type: 'scatter',
    symbolSize: 6,
    itemStyle: { color: clusterColor[name], opacity: 0.72 },
    emphasis: { itemStyle: { opacity: 1 } },
    data: grids.value.filter((d) => d.clusterName === name).map((d) => [d.stationCnt, d.predStations, d.district, d.gridId, d.gap])
  }))
  series.push({
    name: '供需平衡线',
    type: 'line',
    symbol: 'none',
    silent: true,
    lineStyle: { color: '#94a3b8', type: 'dashed', width: 1 },
    tooltip: { show: false },
    data: [[0, 0], [50, 50]]
  })
  return {
    tooltip: {
      ...tooltipStyle,
      trigger: 'item',
      formatter: (p) => {
        if (p.seriesName === '供需平衡线' || !Array.isArray(p.value)) return ''
        return `<b>${p.seriesName}</b><br/>${p.value[2]} · ${p.value[3]}<br/>现状：${p.value[0]} 站 / 预测：${p.value[1]} 站<br/>缺口：${p.value[4]} 站`
      }
    },
    legend: { top: 0, right: 4, itemWidth: 8, itemHeight: 8, icon: 'circle', itemGap: 10, textStyle: { color: '#4b5b70', fontSize: 10 } },
    grid: { left: 48, right: 18, top: 40, bottom: 40 },
    xAxis: {
      type: 'value', name: '现状站点数', nameLocation: 'middle', nameGap: 26,
      nameTextStyle: { color: '#7b8aa0', fontSize: 11 },
      max: 50, splitLine: { lineStyle: { color: '#eef2f8' } }, axisLabel: { color: '#8694a8', fontSize: 10 }
    },
    yAxis: {
      type: 'value', name: '预测需求', nameTextStyle: { color: '#7b8aa0', fontSize: 11 },
      max: 50, splitLine: { lineStyle: { color: '#eef2f8' } }, axisLabel: { color: '#8694a8', fontSize: 10 }
    },
    series
  }
})

onMounted(async () => {
  try {
    await ensureShanghaiMap()
    const [m, ds, gd] = await Promise.all([api.modelMetrics(), api.districtStats(), api.mapDemand()])
    mm.value = m
    districts.value = ds
    grids.value = gd
  } catch (e) {
    err.value = '数据加载失败：' + e.message
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.kpi-row.four { grid-template-columns: repeat(4, minmax(0, 1fr)); }
.two-uneven { grid-template-columns: minmax(0, 1.4fr) minmax(0, 1fr); }
.two { grid-template-columns: repeat(2, minmax(0, 1fr)); }
@media (max-width: 1360px) {
  .two-uneven { grid-template-columns: 1fr; }
  .two { grid-template-columns: 1fr; }
}
</style>
