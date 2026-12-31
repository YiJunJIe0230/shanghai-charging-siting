# 沪充智策 · 上海新能源汽车充电桩需求预测与选址分析系统（可视化部分）

基于 Spark 的上海市充电桩需求预测与选址分析系统：以 2 km 网格为空间单元，Spark SQL 汇总供给、Spark MLlib 预测需求并聚类分区，按四维评分筛选候选选址点，结果写入 MySQL，由 Spring Boot 提供只读接口，Vue 3 + ECharts 做大屏可视化。

- **当前状态**：数据、Spark 作业、MySQL 结果库、后端接口、前端 5 个页面全部完成并联调通过，整合为单个 jar。
- **在线地址**：<http://localhost:8080/>（jar 同时提供页面与 `/api`，前端源码开发模式在 5173）
- **数据库**：MySQL `charging_dw`，共 10 张表（`dim_grid` + 9 张 `ads_*`）
- **技术栈**：Python 3.14 / Spark 3.1.2（JDK 11）/ MySQL 8.4 / Spring Boot 4.1.2（JDK 25，MyBatis-Plus 3.5.17）/ Vue 3 + Vite 5 + ECharts 5

## 一、页面与功能

| 路由 | 页面 | 主要内容 |
|---|---|---|
| `/#/` | 总览大屏 | 5 个 KPI、上海网格缺口地图、聚类环图、候选点 Top6、各区现状/预测对比、模型摘要 |
| `/#/predict` | 需求预测 | R²/RMSE/MAE、各区对比、特征重要性 Top10、网格需求热力图、供需四象限聚类散点 |
| `/#/siting` | 选址推荐 | 候选点地图（可点击）、四维评分雷达、选址依据、排名明细表、按区筛选 |
| `/#/district` | 区域分析 | 16 区统计表、人口—站点气泡图、运营商、公共/专用结构、每万人站点数 |
| `/#/about` | 数据说明 | 数据来源与口径、模型与评分规则、接口清单、目录结构、前后端分工、局限 |

## 二、核心结果（可复现）

| 指标 | 数值 |
|---|---|
| 网格 / 区 | 1995 个 2 km 网格 / 16 个区 |
| 充电站 / 充电桩 | 3942 座 / 36922 根（其中 OSM 真实点位 100 条，其余为演示数据） |
| 覆盖网格 | 778 / 1995（39.0%） |
| 需求预测模型 | GBTRegressor，12 特征，8:2 划分（seed=225），测试 R²=0.7518，RMSE=0.3634，站点数 MAE=0.68 |
| 供给缺口 | 合计 +369.9 站（正缺口累加），缺口≥1 的网格 65 个 |
| 聚类（KMeans k=4） | 供需均衡区 1054、潜力培育区 805、高需缺供区 69、成熟充足区 67 |
| 候选选址点 | 39 个（每区最多 5 个）；第 1 名闵行区 G22_027，评分 72.7，缺口 +9.25 站，建议新增 40 桩 |

> 以上指标基于演示数据集，**只能说明“数据—Spark—接口—可视化”链路可运行**，不代表真实预测精度。原因是 `source=SYN` 的站点数按人口、POI、路网、区位强度生成，与模型输入同源（标签与特征存在循环），R² 是上限。
>
> 基线对比（`scripts/baseline_compare.py`，同一 8:2 比例、seed=225，独立划分，与 Spark 划分不完全相同，仅作强弱参照）：
>
> | 模型 | 测试集 R² | RMSE |
> |---|---|---|
> | 区均值基线 | 0.3951 | 0.6214 |
> | 线性回归（OLS，同 12 特征） | 0.7443 | 0.4040 |
> | 本文 Spark GBTRegressor | 0.7518 | 0.3634 |
> | sklearn GradientBoosting（对照） | 0.7762 | 0.3780 |
>
> 只看区均值就有 R²≈0.40，说明“区”本身已经解释了大部分差异；再加 12 个特征后 OLS 到 0.74，GBT 只比 OLS 高一点点，可见演示数据里的信号基本是可加的平滑关系，模型增益有限。换成真实数据后这套基线和对比脚本可直接复用。

## 三、数据说明（重要）

本项目**未使用高德/百度 POI 开发者 key**，内置的是一份可替换的演示数据集：

- **真实数据**：上海 16 区 GeoJSON（DataV 公开地图服务）；OpenStreetMap 上海范围内 `amenity=charging_station` 站点（原始 125 条，落在上海区界内有坐标的 100 条，`source=OSM`）。
- **演示数据**：其余 3842 个站点、各网格人口/POI/路网密度按“区级常住人口 + 就业中心核密度 + 空间随机扰动”生成（`source=SYN`）。其中站点数是按 `exp(0.55·log(1+人口) + 0.62·log(1+POI组合) + 0.30·路网 + 0.70·hub强度)` 做泊松抽样得到的，与模型特征同源，**这会让 R² 偏高，只能当作流程验证的上限**；真实项目接入真实数据后不存在这个问题。
- **背景校核**：2024 年底上海累计建成充电桩约 98 万个（公共+专用约 25 万、自用约 73 万），累计推广新能源汽车 164.5 万辆，车桩比约 1.7:1，公共桩利用率约 5.3%；写入报告作背景和合理性说明，不直接入模。
- **替换真实数据**：替换 `data/processed/stations.csv`（字段保持一致）和 `data/processed/grid_features.csv`，重跑 Spark 作业即可，后端与前端零改动。`scripts/build_dataset.py` 只负责构造演示数据。
- **需求口径**：需求预测指“网格应配置的充电站点数”，以 `log(1+现状站点数)` 为代理目标，缺口 = 预测需求 − 现状站点，并非实际充电量；缺口也可以理解为模型预测相对现状的残差，不是未来某月的增量。

详细口径见页面“数据说明”和 `docs/api.md`。

## 四、工程结构

```
D:\bigdata\charging
├─ data
│  ├─ raw         osm_charging_stations.json、shanghai_districts.geojson
│  └─ processed   grid_features.csv、stations.csv、districts.csv、shanghai_districts.geojson
├─ scripts        build_dataset.py（演示数据构建）、baseline_compare.py（基线对比）
├─ spark-jobs     pom.xml、ChargingPipeline.java（Spark SQL + GBT + KMeans + 评分 + JDBC）
├─ sql            charging_dw_schema.sql（10 张表结构）
├─ server         Spring Boot 4 后端（Controller / Mapper / 统一响应 / CORS / 已内置打包后的前端）
├─ web            Vue 3 + Vite + ECharts 前端源码（dist 为构建产物）
├─ out            spark_job.log、pipeline_summary.json、baseline_compare.json、shots/（页面截图）
└─ docs           api.md、分工与目录说明.md
```

## 五、运行方式

1. **数据库**：确保 MySQL 8.4 已启动。数据库账号默认 `root`，密码不写在代码里，通过环境变量 `MYSQL_PWD` 传入（Spark 作业与 Spring Boot 都读它；`MYSQL_USER` 可选，默认 `root`）：
   ```bat
   setx MYSQL_PWD 你的MySQL密码
   ```
   设置后**新开一个命令行窗口**再执行下面步骤。执行 `sql/charging_dw_schema.sql` 可查看建库与表结构说明；表由 Spark 首次写入自动创建。
2. **数据构建与基线对比**（演示数据，可跳过，已有产物）：
   ```bash
   cd D:\bigdata\charging
   python scripts\build_dataset.py
   python scripts\baseline_compare.py
   ```
3. **Spark 作业**（JDK 11 + Maven，写 MySQL 10 张表）：
   ```bash
   cd D:\bigdata\charging\spark-jobs
   set JAVA_HOME=D:\idea-jdk11
   mvn -B -DskipTests package
   "D:\idea-jdk11\bin\java.exe" -Xmx2g -Dfile.encoding=UTF-8 -cp "target/classes;target/lib/*" com.charging.ChargingPipeline
   ```
   日志写入 `out\spark_job.log`，运行约 40 秒，摘要写入 `out\pipeline_summary.json`。
4. **后端（已含前端页面，单端口 8080）**：
   ```bash
   cd D:\bigdata\charging\server
   set JAVA_HOME=C:\Users\Administrator\.jdks\openjdk-25.0.2
   mvn -B -DskipTests package
   "C:\Users\Administrator\.jdks\openjdk-25.0.2\bin\java.exe" -Dfile.encoding=UTF-8 -jar target\charging-server-1.0.0.jar
   ```
   浏览器访问 <http://localhost:8080/>。若改过前端源码，执行 `cd web && npm run build`，再把 `web\dist\*` 复制到 `server\src\main\resources\static\` 重新打包即可。
5. **前端开发模式（可选）**：
   ```bash
   cd D:\bigdata\charging\web
   npm install
   npm run dev     # http://localhost:5173，/api 代理到 8080
   ```

## 六、前后端分工速览

| 归属 | 范围 | 关键文件 |
|---|---|---|
| 后端（你负责） | 数据、Spark、MySQL、Spring Boot 接口、接口文档 | `data/`、`scripts/`、`spark-jobs/`、`sql/`、`server/`、`docs/api.md` |
| 前端（队友负责） | 页面框架、图表、地图、交互、样式 | `web/`（`src/views/`、`components/`、`styles.css` 等） |

逐文件的归属、接手说明和答辩分工见 `docs/分工与目录说明.md`。

## 七、已知局限

- 内置数据为演示数据集，结论只用于系统与算法流程展示；真实项目需接入高德/百度 POI 或市级充电平台数据。
- **标签与特征同源**：演示站点的数量是按人口、POI、路网、区位生成后再让模型去拟合的，所以 R²=0.75 只是上限，不能当作真实预测能力；接入真实数据后需重新评估（`scripts/baseline_compare.py` 可直接复用）。
- **缺口是残差**：以现状站点数为标签，`缺口 = 预测值 − 现状值` 更接近“相对同类网格的供给不足程度”，不是未来某月的真实增量；预测值为连续值，缺口会出现小数。
- 需求预测为截面代理模型，无法输出“未来某月”的时序预测；接入多月充电量/订单后可改为时序模型。
- 选址评分权重为经验值，未纳入土地、电力容量、产权与补贴等实际约束，定位为决策辅助。
