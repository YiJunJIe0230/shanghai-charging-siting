import { createRouter, createWebHashHistory } from 'vue-router'

const routes = [
  { path: '/', name: 'overview', component: () => import('./views/Overview.vue'), meta: { title: '总览大屏', sub: '上海充电设施供需格局与核心指标' } },
  { path: '/predict', name: 'predict', component: () => import('./views/Predict.vue'), meta: { title: '需求预测', sub: 'Spark MLlib GBT 网格需求预测与特征分析' } },
  { path: '/siting', name: 'siting', component: () => import('./views/Siting.vue'), meta: { title: '选址推荐', sub: '缺口—可达—场景—覆盖四维评分与候选点明细' } },
  { path: '/district', name: 'district', component: () => import('./views/District.vue'), meta: { title: '区域分析', sub: '16 个区供需对比、运营商与站点类型结构' } },
  { path: '/about', name: 'about', component: () => import('./views/About.vue'), meta: { title: '数据说明', sub: '数据来源、模型口径、接口清单与技术架构' } }
]

export default createRouter({
  history: createWebHashHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})
