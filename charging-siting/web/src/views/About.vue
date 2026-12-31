<template>
  <div class="page">
    <div class="grid two">
      <div class="card">
        <div class="card-head">
          <div>
            <div class="card-title">项目定位</div>
            <div class="card-desc">基于 Spark 的新能源汽车充电桩需求预测与选址分析系统 · 可视化部分</div>
          </div>
        </div>
        <p class="txt">
          以上海市 16 个区为研究范围，将全域划分为 2 km × 2 km 网格，共 1995 个有效网格。
          先用 Spark SQL 汇总每个网格的充电站与充电桩供给，再用 Spark MLlib 的 GBT 回归模型预测各网格的充电站点需求，
          结合 KMeans 聚类划分区域类型，最后按“缺口—可达性—场景—覆盖”四个维度计算选址评分，
          为每个区筛出综合评分最高的候选网格。系统以“离线批处理 + 预计算表 + 只读接口 + 大屏可视化”的方式呈现，
          所有页面指标都来自 Spark 预计算写入 MySQL 的结果表，前端不做实时聚合。
        </p>
        <div class="arch">
          <div class="arch-node"><b>数据构建</b><span>Python · 网格/站点/区界</span></div>
          <div class="arch-arrow">→</div>
          <div class="arch-node"><b>Spark 离线计算</b><span>SQL + GBT + KMeans</span></div>
          <div class="arch-arrow">→</div>
          <div class="arch-node"><b>MySQL 结果库</b><span>10 张 ADS 预计算表</span></div>
          <div class="arch-arrow">→</div>
          <div class="arch-node"><b>Spring Boot 4</b><span>9 个只读接口 + 1 个健康检查</span></div>
          <div class="arch-arrow">→</div>
          <div class="arch-node accent"><b>Vue 3 + ECharts</b><span>大屏与交互分析页面</span></div>
        </div>
      </div>

      <div class="card">
        <div class="card-head">
          <div>
            <div class="card-title">数据说明与口径</div>
            <div class="card-desc">答辩时如被问“数据从哪来”，看这里</div>
          </div>
        </div>
        <div class="notice">
          本项目内置的是<b>演示数据集</b>：用于在无高德/百度 POI 开发者 key 的条件下跑通“数据—Spark—接口—可视化”全链路。
          站点表共 3942 条，其中 100 条为 OpenStreetMap 上海范围内真实充电站点位（source=OSM），
          其余 3842 条按上海公开统计口径与空间集聚规律生成（source=SYN）；网格人口、POI 数量、路网密度同样为按区级人口分布的演示特征。
          替换真实数据只需替换 <code>data/processed/stations.csv</code> 与 <code>grid_features.csv</code> 后重跑 Spark 作业，后端和前端无需改动。
        </div>
        <ul class="facts">
          <li><b>区域底图：</b>上海 16 区 GeoJSON，用于网格归属、区界展示，数据来自公开地图服务。</li>
          <li><b>区级人口/面积：</b>2023 年常住人口约数与行政面积，用于分布校验与“每万人站点数”。</li>
          <li><b>背景校验：</b>截至 2024 年底上海累计建成充电桩约 98 万个（公共+专用约 25 万、自用约 73 万），累计推广新能源汽车 164.5 万辆，车桩比约 1.7:1；公共桩利用率约 5.3%。用于报告背景与合理性说明，不直接进模型。</li>
          <li><b>需求口径：</b>“需求预测”指网格显性需求（应配置的充电站点数），以 <code>log(1+现状站点数)</code> 为代理目标；缺口 = 预测需求 − 现状站点，并非实际充电量。</li>
          <li><b>指标口径：</b>演示站点的数量由人口、POI、路网、区位生成，与模型特征同源，R²=0.7518 是上限；同划分下区均值 R²≈0.40、线性回归 0.744、GBT 0.752，说明模型增益有限，结果仅用于验证链路可运行。</li>
        </ul>
      </div>
    </div>

    <div class="grid two">
      <div class="card">
        <div class="card-head">
          <div>
            <div class="card-title">模型与评分口径</div>
            <div class="card-desc">Spark MLlib · 随机种子 225 · 训练/测试 8:2</div>
          </div>
        </div>
        <div class="step"><span class="n">1</span><div><b>需求预测</b>：12 个特征（人口对数、住宅/商业/写字楼/停车/交通/医院/学校/酒店 8 类 POI、路网密度、距市中心与距区中心距离），GBTRegressor（maxIter=80，maxDepth=4，stepSize=0.1），测试集 R²=0.7518、RMSE=0.3634、站点数 MAE=0.68。</div></div>
        <div class="step"><span class="n">2</span><div><b>聚类分区</b>：以预测需求、现状站点、缺口、商业 POI、交通 POI、人口对数 6 个特征标准化后做 KMeans（k=4），按簇的缺口和供给水平命名为：高需缺供区、成熟充足区、供需均衡区、潜力培育区。</div></div>
        <div class="step"><span class="n">3</span><div><b>选址评分</b>：<code>score = 100 × (0.45×缺口 + 0.20×可达性 + 0.20×场景兼容 + 0.15×覆盖公平)</code>，四项均做 0~1 归一化；可达性由路网密度与距市中心距离构成，场景兼容由商业/办公/停车/交通/酒店 POI 构成。</div></div>
        <div class="step"><span class="n">4</span><div><b>候选点规则</b>：每区综合评分前 5 名，且满足（现状≤3 站且缺口≥0.8）或（缺口≥2.0）；建议新增桩数 = ceil(缺口×8)，限制在 4~40 根之间。</div></div>
      </div>

      <div class="card">
        <div class="card-head">
          <div>
            <div class="card-title">接口清单</div>
            <div class="card-desc">统一返回 { code, msg, data } · 只读查询 MySQL 预计算表</div>
          </div>
        </div>
        <table class="api-table">
          <thead><tr><th>方法</th><th>路径</th><th>说明</th></tr></thead>
          <tbody>
            <tr><td><span class="m get">GET</span></td><td><code>/api/overview</code></td><td>顶部 KPI 与更新时间</td></tr>
            <tr><td><span class="m get">GET</span></td><td><code>/api/map/supply</code></td><td>网格供给分布，可按 district 筛选</td></tr>
            <tr><td><span class="m get">GET</span></td><td><code>/api/map/demand</code></td><td>网格需求与缺口，可按 district、cluster 筛选</td></tr>
            <tr><td><span class="m get">GET</span></td><td><code>/api/site/candidates</code></td><td>选址候选点排名，可按 district 筛选、limit 限制</td></tr>
            <tr><td><span class="m get">GET</span></td><td><code>/api/site/{gridId}</code></td><td>单个网格完整指标</td></tr>
            <tr><td><span class="m get">GET</span></td><td><code>/api/district/stats</code></td><td>16 个区供需统计</td></tr>
            <tr><td><span class="m get">GET</span></td><td><code>/api/cluster/summary</code></td><td>4 个聚类分区汇总</td></tr>
            <tr><td><span class="m get">GET</span></td><td><code>/api/model/metrics</code></td><td>模型指标 + 特征重要性</td></tr>
            <tr><td><span class="m get">GET</span></td><td><code>/api/stats/station</code></td><td>运营商与站点类型统计</td></tr>
            <tr><td><span class="m get">GET</span></td><td><code>/api/health</code></td><td>服务健康检查</td></tr>
          </tbody>
        </table>
      </div>
    </div>

    <div class="grid two">
      <div class="card">
        <div class="card-head">
          <div>
            <div class="card-title">目录结构</div>
            <div class="card-desc">前后端分离，根目录 D:\bigdata\charging</div>
          </div>
        </div>
        <pre class="code">charging/
├─ data/        raw/（原始站点、区界）  processed/（网格、站点、区级表）
├─ scripts/     build_dataset.py（数据构建、可替换真实数据重跑）
├─ spark-jobs/  ChargingPipeline.java（Spark SQL + MLlib + 写 MySQL）
├─ sql/         charging_dw.sql（库与表说明）
├─ server/      Spring Boot 4 只读接口（后端）
├─ web/         Vue 3 + Vite + ECharts 大屏（前端）
├─ out/         运行日志、pipeline_summary.json
└─ docs/        api.md、分工与目录说明.md</pre>
      </div>

      <div class="card">
        <div class="card-head">
          <div>
            <div class="card-title">前后端分工</div>
            <div class="card-desc">两人组队可按此拆分</div>
          </div>
        </div>
        <div class="split">
          <div class="split-col backend">
            <div class="split-title">后端（负责数据与接口）</div>
            <ul>
              <li>数据构建与清洗：<code>scripts/build_dataset.py</code>、数据字典</li>
              <li>Spark 作业：网格汇总、GBT 预测、KMeans、评分、写 MySQL</li>
              <li>MySQL：<code>charging_dw</code> 10 张 ADS 表</li>
              <li>Spring Boot：<code>server/</code> 9 个接口、统一响应、跨域、异常处理</li>
              <li>文档：接口文档、运行说明、数据口径</li>
            </ul>
          </div>
          <div class="split-col frontend">
            <div class="split-title">前端（负责页面与可视化）</div>
            <ul>
              <li>工程与布局：<code>web/</code> Vue3 + Vite + 路由 + 全局样式</li>
              <li>总览大屏：KPI 卡、上海地图缺口分布、聚类环图、区对比</li>
              <li>需求预测页：特征重要性、需求热力、供需四象限散点</li>
              <li>选址推荐页：候选点地图、四维雷达、排名表、筛选联动</li>
              <li>区域分析页：区统计表、气泡图、运营商与类型结构</li>
            </ul>
          </div>
        </div>
      </div>
    </div>

    <div class="card">
      <div class="card-head">
        <div>
          <div class="card-title">局限与可扩展方向</div>
          <div class="card-desc">答辩时主动说明局限，比被问出来好</div>
        </div>
      </div>
      <div class="limits">
        <div><b>数据层面</b>内置为演示数据，站点数由人口、POI、路网、区位生成，与特征同源，R² 偏高（标签循环）；真实项目应接入高德/百度 POI 或市级充电平台数据，并把接入脚本作为可替换的数据源层。</div>
        <div><b>模型层面</b>当前是截面代理模型，不能给出“未来某月”的时序预测，缺口更接近“相对同类网格的供给残差”；补充多月充电量/订单数据后可换成时序模型（如 GBRT 滑窗、Prophet、LSTM）。</div>
        <div><b>业务层面</b>评分权重是经验值，实际选址还要叠加土地、电力容量、产权与补贴政策等约束，本系统定位为决策辅助而非最终结论。</div>
        <div><b>工程层面</b>本系统为离线批处理 + 静态展示，如需准实时可把 Spark 批处理换成 Structured Streaming 接入订单流。</div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.two { grid-template-columns: repeat(2, minmax(0, 1fr)); align-items: start; }
.txt { margin: 8px 0 0; font-size: 13px; line-height: 1.9; color: #3f5168; text-align: justify; }
.arch { display: flex; align-items: stretch; gap: 6px; margin-top: 16px; flex-wrap: wrap; }
.arch-node { flex: 1; min-width: 104px; background: #f7faff; border: 1px solid #e4eefc; border-radius: 10px; padding: 10px 10px; display: flex; flex-direction: column; gap: 4px; }
.arch-node b { font-size: 12px; color: #16325b; }
.arch-node span { font-size: 10px; color: #7b8aa0; line-height: 1.5; }
.arch-node.accent { background: #eff6ff; border-color: #bfdbfe; }
.arch-arrow { display: flex; align-items: center; color: #9db4d6; font-size: 14px; }
.notice { background: #fffbeb; border: 1px solid #fde7c2; color: #7c4a03; border-radius: 10px; padding: 11px 13px; font-size: 12px; line-height: 1.8; margin-top: 8px; }
.notice code, .step code, .split code, .facts code { font-family: Consolas, monospace; background: rgba(15, 38, 70, .06); padding: 1px 5px; border-radius: 4px; font-size: 11px; }
.facts { margin: 10px 0 0; padding-left: 18px; }
.facts li { font-size: 12px; line-height: 1.85; color: #3f5168; margin-bottom: 4px; }
.step { display: flex; gap: 10px; font-size: 12px; color: #3f5168; line-height: 1.75; margin-top: 10px; }
.step .n { flex: none; width: 20px; height: 20px; border-radius: 50%; background: #eef4ff; color: #2457d6; font-size: 11px; font-weight: 700; display: flex; align-items: center; justify-content: center; margin-top: 2px; }
.api-table { width: 100%; border-collapse: collapse; margin-top: 6px; font-size: 12px; }
.api-table th { text-align: left; color: #7b8aa0; font-size: 11px; font-weight: 600; padding: 6px 8px; border-bottom: 1px solid var(--line); }
.api-table td { padding: 6px 8px; border-bottom: 1px solid #f1f4fa; color: #33475f; }
.api-table tr:last-child td { border-bottom: none; }
.api-table code { font-family: Consolas, monospace; font-size: 11px; color: #1e3a8a; }
.m { font-size: 10px; font-weight: 700; padding: 1px 6px; border-radius: 4px; }
.m.get { background: #ecfdf5; color: #047857; }
.code { margin: 8px 0 0; background: #0e223f; color: #d7e5fb; border-radius: 10px; padding: 13px 15px; font-family: Consolas, "Courier New", monospace; font-size: 11.5px; line-height: 1.75; overflow: auto; }
.split { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; margin-top: 8px; }
.split-col { border-radius: 10px; padding: 11px 13px; border: 1px solid #e7eefb; background: #f8fbff; }
.split-col.frontend { background: #f4fbfa; border-color: #d9f0ec; }
.split-title { font-size: 12px; font-weight: 700; color: #16325b; margin-bottom: 6px; }
.split-col ul { margin: 0; padding-left: 16px; }
.split-col li { font-size: 11.5px; line-height: 1.8; color: #3f5168; }
.limits { display: grid; grid-template-columns: repeat(2, 1fr); gap: 10px 18px; margin-top: 8px; }
.limits div { font-size: 12px; line-height: 1.75; color: #3f5168; background: #f8fafd; border-radius: 9px; padding: 9px 11px; }
.limits b { color: #16325b; margin-right: 6px; }
@media (max-width: 1360px) {
  .two { grid-template-columns: 1fr; }
}
</style>
