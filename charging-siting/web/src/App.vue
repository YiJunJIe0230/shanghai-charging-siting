<template>
  <div class="layout">
    <aside class="sidebar">
      <div class="brand">
        <div class="brand-logo">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none">
            <path d="M13.5 2 5 13.2h5.6L9.4 22 19 10.2h-5.8L13.5 2Z" fill="#fff" />
          </svg>
        </div>
        <div>
          <div class="brand-name">沪充智策</div>
          <div class="brand-sub">上海充电桩需求预测与选址</div>
        </div>
      </div>
      <div class="nav-title">分析视图</div>
      <router-link
        v-for="item in navs"
        :key="item.path"
        :to="item.path"
        class="nav-item"
        :class="{ active: route.path === item.path }"
      >
        <span class="nav-dot"></span>{{ item.name }}
      </router-link>
      <div class="sidebar-foot">
        Spark 3.1.2 · Spring Boot 4<br />
        Vue 3 · ECharts 5<br />
        上海 · 2 km 网格 · 演示数据集
      </div>
    </aside>

    <div class="main">
      <header class="header">
        <div>
          <div class="header-title">{{ route.meta.title }}</div>
          <div class="header-sub">{{ route.meta.sub }}</div>
        </div>
        <div class="header-right">
          <span class="tag gray">数据更新 {{ updatedAt || '—' }}</span>
          <span class="tag">演示数据 · 2 km 网格</span>
        </div>
      </header>
      <main class="content">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { api } from './api'

const route = useRoute()
const updatedAt = ref('')

const navs = [
  { path: '/', name: '总览大屏' },
  { path: '/predict', name: '需求预测' },
  { path: '/siting', name: '选址推荐' },
  { path: '/district', name: '区域分析' },
  { path: '/about', name: '数据说明' }
]

onMounted(async () => {
  try {
    const ov = await api.overview()
    updatedAt.value = ov.updatedAt || ''
  } catch (e) {
    updatedAt.value = ''
  }
})
</script>
