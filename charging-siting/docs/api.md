# 接口文档

- Base URL：`http://localhost:8080`（前端开发模式经 Vite 代理 `/api` → 8080）
- 所有接口均为 `GET`，只读查询 MySQL `charging_dw` 的预计算表，不做实时聚合。
- 统一响应结构：

```json
{ "code": 0, "msg": "ok", "data": {} }
```

`code != 0` 表示异常（如 404 网格不存在、500 查询异常），`msg` 为原因。

| # | 方法 | 路径 | 参数 | 对应页面 |
|---|---|---|---|---|
| 1 | GET | `/api/overview` | 无 | 总览大屏 KPI、顶栏更新时间 |
| 2 | GET | `/api/map/supply` | `district`（可选） | 地图供给分布（备用，当前页面主要用 demand） |
| 3 | GET | `/api/map/demand` | `district`、`cluster`（可选） | 总览缺口地图、预测热力图、聚类散点 |
| 4 | GET | `/api/site/candidates` | `district`（可选）、`limit`（默认 100，1~200） | 选址推荐地图/雷达/明细表、总览 Top6 |
| 5 | GET | `/api/site/{gridId}` | 路径参数 | 网格详情（预留） |
| 6 | GET | `/api/district/stats` | 无 | 区域分析表/气泡图、各区对比柱状图、区筛选下拉 |
| 7 | GET | `/api/cluster/summary` | 无 | 总览聚类环图 |
| 8 | GET | `/api/model/metrics` | 无 | 需求预测页指标卡/特征重要性、总览模型摘要 |
| 9 | GET | `/api/stats/station` | 无 | 区域分析：运营商、公共/专用结构 |
| 10 | GET | `/api/health` | 无 | 健康检查 |

## 1. /api/overview

```json
{
  "code": 0, "msg": "ok",
  "data": {
    "stationCnt": 3942, "pileCnt": 36922, "gridCnt": 1995,
    "coveredGrids": 778, "highGapGrids": 65, "candidateCnt": 39,
    "predStations": 3770.7, "totalGap": 369.9,
    "modelR2": 0.7518, "updatedAt": "2026-12-31 15:55:22"
  }
}
```

## 2. /api/map/supply

返回数组，每项：

| 字段 | 说明 |
|---|---|
| gridId, district, lng, lat | 网格标识与中心坐标（WGS84，6 位以内小数） |
| population | 网格估算人口 |
| stationCnt, pileCnt | 现状站点数、充电桩数 |
| predStations, gap | 预测需求、缺口 |
| score | 综合评分（0~100） |
| clusterId, clusterName | 聚类编号与名称 |

## 3. /api/map/demand

可选参数：`district=浦东新区`、`cluster=1`（0 供需均衡 1 高需缺供 2 潜力培育 3 成熟充足）。
返回字段：`gridId, district, lng, lat, predStations, stationCnt, gap, gapNorm, score, clusterId, clusterName`。

## 4. /api/site/candidates

按 `candidate_rank` 升序返回，示例（`limit=1`）：

```json
{
  "code": 0, "msg": "ok",
  "data": [{
    "candidateRank": 1, "gridId": "G22_027", "district": "闵行区",
    "lng": 121.32259, "lat": 31.17407,
    "predStations": 25.25, "stationCnt": 16, "gap": 9.25, "score": 72.7,
    "gapNorm": 1.0, "accessNorm": 0.5723, "scenarioNorm": 0.7847, "coverageNorm": 0.0392,
    "suggestedPiles": 40, "clusterName": "高需缺供区",
    "poiCommercial": 13, "poiResidential": 19, "poiTransit": 7, "poiHospital": 0,
    "roadDensity": 7.2, "distCenter": 15.68, "population": 89386,
    "reason": "预测站点需求 25.3 个，现状 16 个，缺口 9.3；周边商业/办公/停车/交通 POI 50 个，路网密度 7.2 km/km²，属高需缺供区。建议新增约 40 个充电桩。"
  }]
}
```

评分口径：`score = 100 × (0.45×gapNorm + 0.20×accessNorm + 0.20×scenarioNorm + 0.15×coverageNorm)`；
候选点规则：每区评分前 5，且满足（现状≤3 站且缺口≥0.8）或（缺口≥2.0）；`suggestedPiles = ceil(gap×8)` 限制在 4~40。

## 5. /api/site/{gridId}

返回 `ads_grid_summary` 中该网格完整字段：
`gridId, district, districtCode, lng, lat, population, poiResidential, poiCommercial, poiOffice, poiParking, poiTransit, poiHospital, poiSchool, poiHotel, roadDensity, distCenter, distDistrict, stationCnt, pileCnt, predStations, gap, gapNorm, accessNorm, scenarioNorm, coverageNorm, score, suggestedPiles, clusterId, clusterName, rankOverall, rankInDistrict`。
不存在时返回 `{"code":404,"msg":"网格不存在: xxx","data":null}`。

## 6. /api/district/stats

16 条，按站点数降序：

```json
{
  "district": "浦东新区", "districtCode": 310115,
  "population": 5680000, "areaKm2": 1210.4, "centerLng": 121.567706, "centerLat": 31.245944,
  "gridCnt": 429, "stationCnt": 818, "pileCnt": 7800,
  "predStations": 762.28, "totalGap": 91.8, "avgGap": -0.13, "avgScore": 22.2,
  "highGapGrids": 19, "coveredGrids": 224, "coverageRate": 0.5221,
  "candidateCnt": 5, "stationsPer10k": 1.44, "rankByStation": 1
}
```

## 7. /api/cluster/summary

```json
{
  "clusterId": 1, "clusterName": "高需缺供区", "gridCnt": 69,
  "avgPred": 27.26, "avgStation": 26.33, "avgGap": 0.92, "avgScore": 40.2,
  "avgPop": 103416, "totalGap": 63.6, "avgGapNorm": 0.1648
}
```

## 8. /api/model/metrics

```json
{
  "code": 0, "msg": "ok",
  "data": {
    "metrics": {
      "r2Log": 0.7518, "rmseLog": 0.3634, "maeLog": 0.258, "maeCnt": 0.68,
      "trainCnt": 1611, "testCnt": 384, "seed": 225, "trainedAt": "2026-12-31 15:55:22"
    },
    "features": [
      { "rank": 1, "feature": "log_pop", "featureLabel": "人口规模(对数)", "importance": 0.4603 }
    ]
  }
}
```

## 9. /api/stats/station

```json
{
  "code": 0, "msg": "ok",
  "data": {
    "operators": [
      { "operator": "特来电", "stationCnt": 813, "pileCnt": 7616, "stationShare": 0.2062, "pileShare": 0.2063 }
    ],
    "types": [
      { "stationType": "公共", "stationCnt": 2737, "pileCnt": 25726, "fastPileCnt": 11540, "stationShare": 0.6943, "pileShare": 0.6968 }
    ]
  }
}
```

## 10. /api/health

```json
{ "status": "UP", "time": "2026-12-31 15:58:01" }
```
