const BASE = '/api'

async function request(url, params) {
  const qs = params
    ? Object.entries(params)
        .filter(([, v]) => v !== undefined && v !== null && v !== '')
        .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(v)}`)
        .join('&')
    : ''
  const res = await fetch(`${BASE}${url}${qs ? '?' + qs : ''}`)
  if (!res.ok) throw new Error(`请求失败（${res.status}）`)
  const json = await res.json()
  if (json.code !== 0) throw new Error(json.msg || '接口返回异常')
  return json.data
}

export const api = {
  overview: () => request('/overview'),
  mapSupply: (district) => request('/map/supply', { district }),
  mapDemand: (district, cluster) => request('/map/demand', { district, cluster }),
  candidates: (district, limit = 100) => request('/site/candidates', { district, limit }),
  siteDetail: (gridId) => request(`/site/${gridId}`),
  districtStats: () => request('/district/stats'),
  clusterSummary: () => request('/cluster/summary'),
  modelMetrics: () => request('/model/metrics'),
  stationStats: () => request('/stats/station')
}
