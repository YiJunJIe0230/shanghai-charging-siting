package com.charging;

import org.apache.spark.ml.clustering.KMeans;
import org.apache.spark.ml.clustering.KMeansModel;
import org.apache.spark.ml.evaluation.RegressionEvaluator;
import org.apache.spark.ml.feature.StandardScaler;
import org.apache.spark.ml.feature.VectorAssembler;
import org.apache.spark.ml.linalg.Vector;
import org.apache.spark.ml.regression.GBTRegressionModel;
import org.apache.spark.ml.regression.GBTRegressor;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.RowFactory;
import org.apache.spark.sql.SaveMode;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.expressions.Window;
import org.apache.spark.sql.expressions.WindowSpec;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.Metadata;
import org.apache.spark.sql.types.StructField;
import org.apache.spark.sql.types.StructType;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.apache.spark.sql.functions.*;

/**
 * 上海充电桩需求预测与选址分析：Spark 离线批处理主流程。
 * 步骤：网格供给汇总 -> GBT 需求预测 -> KMeans 分区 -> 选址评分 -> 写入 MySQL ADS 表。
 */
public class ChargingPipeline {

    private static final String BASE = "D:/bigdata/charging";
    private static final String GRID_CSV = BASE + "/data/processed/grid_features.csv";
    private static final String STATION_CSV = BASE + "/data/processed/stations.csv";
    private static final String DISTRICT_CSV = BASE + "/data/processed/districts.csv";
    private static final String MYSQL_URL = "jdbc:mysql://localhost:3306/charging_dw"
            + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
            + "&useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true";
    private static final String MYSQL_USER = System.getenv("MYSQL_USER") == null ? "root" : System.getenv("MYSQL_USER");
    private static final String MYSQL_PWD = System.getenv("MYSQL_PWD");
    private static final int SEED = 225;

    private static final String[] FEATURE_COLS = {
            "log_pop", "poi_residential", "poi_commercial", "poi_office", "poi_parking",
            "poi_transit", "poi_hospital", "poi_school", "poi_hotel",
            "road_density", "dist_center", "dist_district"
    };
    private static final String[] FEATURE_LABELS = {
            "人口规模(对数)", "住宅小区", "商业设施", "写字楼", "停车场",
            "交通枢纽", "医院", "学校", "酒店",
            "路网密度", "距市中心距离", "距区中心距离"
    };

    public static void main(String[] args) {
        System.setProperty("hadoop.home.dir", "D:\\bigdata\\hadoop");
        SparkSession spark = SparkSession.builder()
                .appName("ChargingDemandSiting")
                .master("local[*]")
                .config("spark.ui.enabled", "false")
                .config("spark.sql.shuffle.partitions", "8")
                .config("spark.driver.memory", "2g")
                .config("spark.sql.warehouse.dir", "file:///" + BASE + "/spark-jobs/spark-warehouse")
                .getOrCreate();
        spark.sparkContext().setLogLevel("WARN");

        Dataset<Row> grid = spark.read().option("header", true).option("inferSchema", true).csv(GRID_CSV);
        Dataset<Row> stations = spark.read().option("header", true).option("inferSchema", true).csv(STATION_CSV);
        Dataset<Row> districts = spark.read().option("header", true).option("inferSchema", true).csv(DISTRICT_CSV);
        System.out.println("== 输入数据：网格 " + grid.count() + " 个，站点 " + stations.count() + " 条");

        // ---------------- 1. 网格供给汇总 ----------------
        Dataset<Row> supply = stations.groupBy("grid_id")
                .agg(count(lit(1)).alias("station_cnt"), sum("piles").alias("pile_cnt"), sum("fast_piles").alias("fast_pile_cnt"));
        Dataset<Row> supplyR = supply.withColumnRenamed("grid_id", "s_grid_id");
        Dataset<Row> base = grid.join(supplyR, grid.col("grid_id").equalTo(supplyR.col("s_grid_id")), "left")
                .drop("s_grid_id")
                .na().fill(0, new String[]{"station_cnt", "pile_cnt", "fast_pile_cnt"});
        base = base.withColumn("station_cnt", col("station_cnt").cast("int"))
                .withColumn("pile_cnt", col("pile_cnt").cast("int"))
                .withColumn("fast_pile_cnt", col("fast_pile_cnt").cast("int"))
                .withColumn("log_pop", log1p(col("population"))).cache();
        long gridCnt = base.count();
        long stationCnt = base.agg(sum("station_cnt")).head().getLong(0);
        long pileCnt = base.agg(sum("pile_cnt")).head().getLong(0);
        System.out.println("== 网格供给汇总完成：站点 " + stationCnt + " 个，充电桩 " + pileCnt + " 根");

        // ---------------- 2. GBT 需求预测 ----------------
        VectorAssembler assembler = new VectorAssembler().setInputCols(FEATURE_COLS).setOutputCol("features");
        Dataset<Row> feat = assembler.transform(base).withColumn("label", log1p(col("station_cnt"))).cache();
        Dataset<Row>[] splits = feat.randomSplit(new double[]{0.8, 0.2}, SEED);
        Dataset<Row> train = splits[0].cache();
        Dataset<Row> test = splits[1].cache();
        long trainCnt = train.count(), testCnt = test.count();

        GBTRegressor gbt = new GBTRegressor()
                .setLabelCol("label").setFeaturesCol("features")
                .setMaxIter(80).setMaxDepth(4).setStepSize(0.1).setSeed(SEED);
        GBTRegressionModel model = gbt.fit(train);
        Dataset<Row> predTest = model.transform(test);

        double r2 = new RegressionEvaluator().setLabelCol("label").setPredictionCol("prediction").setMetricName("r2").evaluate(predTest);
        double rmse = new RegressionEvaluator().setLabelCol("label").setPredictionCol("prediction").setMetricName("rmse").evaluate(predTest);
        double mae = new RegressionEvaluator().setLabelCol("label").setPredictionCol("prediction").setMetricName("mae").evaluate(predTest);
        Dataset<Row> predTestCnt = predTest.withColumn("pred_cnt", expm1(col("prediction")));
        double maeCnt = new RegressionEvaluator().setLabelCol("station_cnt").setPredictionCol("pred_cnt").setMetricName("mae").evaluate(predTestCnt);
        System.out.println(String.format("== GBT 评估（测试集 %d 条）: R2=%.4f RMSE=%.4f MAE=%.4f 站点数MAE=%.2f", testCnt, r2, rmse, mae, maeCnt));

        // 特征重要性
        Vector imp = model.featureImportances();
        double[] impArr = imp.toArray();
        List<Row> impRows = new ArrayList<>();
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < impArr.length; i++) order.add(i);
        order.sort((a, b) -> Double.compare(impArr[b], impArr[a]));
        StructType impSchema = new StructType(new StructField[]{
                new StructField("rank", DataTypes.IntegerType, true, Metadata.empty()),
                new StructField("feature", DataTypes.StringType, true, Metadata.empty()),
                new StructField("feature_label", DataTypes.StringType, true, Metadata.empty()),
                new StructField("importance", DataTypes.DoubleType, true, Metadata.empty())
        });
        for (int k = 0; k < order.size(); k++) {
            int i = order.get(k);
            impRows.add(RowFactory.create(k + 1, FEATURE_COLS[i], FEATURE_LABELS[i], rnd(impArr[i], 4)));
        }
        Dataset<Row> impDf = spark.createDataFrame(impRows, impSchema);

        // 全量预测
        Dataset<Row> main = model.transform(feat)
                .withColumn("pred_stations", round(expm1(col("prediction")), 2))
                .withColumn("gap", round(col("pred_stations").minus(col("station_cnt")), 2))
                .drop("features", "label");
        main = main.withColumn("pred_stations", greatest(lit(0.0), col("pred_stations"))).cache();
        System.out.println("== 全量需求预测完成");

        // ---------------- 3. KMeans 聚类分区 ----------------
        Dataset<Row> cin = main.select(col("grid_id"), col("pred_stations"), col("station_cnt"), col("gap"),
                col("poi_commercial"), col("poi_transit"), col("log_pop"));
        VectorAssembler cAssembler = new VectorAssembler()
                .setInputCols(new String[]{"pred_stations", "station_cnt", "gap", "poi_commercial", "poi_transit", "log_pop"})
                .setOutputCol("cfeat");
        Dataset<Row> cfeat = cAssembler.transform(cin);
        StandardScaler scaler = new StandardScaler().setInputCol("cfeat").setOutputCol("cscaled")
                .setWithMean(true).setWithStd(true);
        Dataset<Row> scaled = scaler.fit(cfeat).transform(cfeat);
        KMeans kmeans = new KMeans().setK(4).setSeed(SEED).setMaxIter(50)
                .setFeaturesCol("cscaled").setPredictionCol("prediction");
        KMeansModel kmModel = kmeans.fit(scaled);
        Dataset<Row> clusterDf = kmModel.transform(scaled)
                .select(col("grid_id").alias("c_grid_id"), col("prediction").cast("int").alias("cluster_id"));
        main = main.join(clusterDf, main.col("grid_id").equalTo(clusterDf.col("c_grid_id"))).drop("c_grid_id").cache();

        List<Row> cstats = main.groupBy("cluster_id")
                .agg(count(lit(1)).alias("grid_cnt"), avg("pred_stations").alias("ap"),
                        avg("station_cnt").alias("as"), avg("gap").alias("ag"))
                .collectAsList();
        List<Row> sorted = new ArrayList<>(cstats);
        Map<Integer, String> clusterNames = new HashMap<>();
        sorted.sort(Comparator.comparingDouble((Row r) -> r.getDouble(r.fieldIndex("ag"))).reversed());
        int highGapId = sorted.get(0).getInt(0);
        clusterNames.put(highGapId, "高需缺供区");
        List<Row> rest = new ArrayList<>();
        for (Row r : sorted) if (r.getInt(0) != highGapId) rest.add(r);
        rest.sort(Comparator.comparingDouble((Row r) -> r.getDouble(r.fieldIndex("ap"))));
        int potentialId = rest.remove(0).getInt(0);
        clusterNames.put(potentialId, "潜力培育区");
        rest.sort((a, b) -> Double.compare(b.getDouble(b.fieldIndex("as")), a.getDouble(a.fieldIndex("as"))));
        if (rest.size() >= 2) {
            clusterNames.put(rest.get(0).getInt(0), "成熟充足区");
            clusterNames.put(rest.get(1).getInt(0), "供需均衡区");
        } else if (rest.size() == 1) {
            clusterNames.put(rest.get(0).getInt(0), "供需均衡区");
        }
        Column cname = lit("其他");
        for (Map.Entry<Integer, String> e : clusterNames.entrySet()) {
            cname = when(col("cluster_id").equalTo(e.getKey()), lit(e.getValue())).otherwise(cname);
        }
        main = main.withColumn("cluster_name", cname).cache();
        System.out.println("== 聚类分区完成：" + clusterNames);

        // ---------------- 4. 选址评分 ----------------
        double maxGap = main.agg(max("gap")).head().getDouble(0);
        main = main.withColumn("gap_norm", least(lit(1.0), greatest(lit(0.0), col("gap").divide(maxGap > 0 ? maxGap : 1.0))));
        main = main.withColumn("access_raw",
                col("road_density").minus(1.0).divide(10.8).multiply(0.55)
                        .plus(exp(col("dist_center").multiply(-1.0 / 12.0)).multiply(0.45)));
        main = minMax(main, "access_raw", "access_norm");
        main = main.withColumn("scenario_raw", log1p(
                col("poi_commercial").plus(col("poi_office")).plus(col("poi_parking"))
                        .plus(col("poi_transit")).plus(col("poi_hotel").multiply(0.5))));
        main = minMax(main, "scenario_raw", "scenario_norm");
        main = main.withColumn("coverage_raw", lit(1.0).divide(col("station_cnt").plus(1.0)));
        main = minMax(main, "coverage_raw", "coverage_norm");
        main = main.withColumn("score", round(lit(100.0).multiply(
                col("gap_norm").multiply(0.45).plus(col("access_norm").multiply(0.20))
                        .plus(col("scenario_norm").multiply(0.20)).plus(col("coverage_norm").multiply(0.15))), 1));
        main = main.withColumn("suggested_piles", when(col("gap").gt(0),
                least(lit(40), greatest(lit(4), ceil(col("gap").multiply(8.0))))).otherwise(lit(0)).cast("int"));
        main = main
                .withColumn("gap_norm", round(col("gap_norm"), 4))
                .withColumn("access_norm", round(col("access_norm"), 4))
                .withColumn("scenario_norm", round(col("scenario_norm"), 4))
                .withColumn("coverage_norm", round(col("coverage_norm"), 4));

        WindowSpec wAll = Window.orderBy(col("score").desc(), col("gap").desc());
        WindowSpec wDist = Window.partitionBy("district").orderBy(col("score").desc(), col("gap").desc());
        main = main.withColumn("rank_overall", row_number().over(wAll))
                .withColumn("rank_in_district", row_number().over(wDist)).cache();
        main = main.drop("features", "label", "prediction", "access_raw", "scenario_raw", "coverage_raw");
        System.out.println("== 选址评分完成");

        // ---------------- 5. 候选点：每区前 5 个（现状站点不超过 3 个、缺口不低于 0.8） ----------------
        Dataset<Row> candRank = main.filter(col("station_cnt").leq(3).and(col("gap").geq(0.8)).or(col("gap").geq(2.0)))
                .withColumn("rn_d", row_number().over(Window.partitionBy("district").orderBy(col("score").desc(), col("gap").desc())))
                .filter(col("rn_d").leq(5))
                .withColumn("candidate_rank", row_number().over(Window.orderBy(col("score").desc(), col("gap").desc())))
                .drop("rn_d");
        Dataset<Row> candidates = candRank.withColumn("reason", concat(
                lit("预测站点需求 "), round(col("pred_stations"), 1).cast("string"),
                lit(" 个，现状 "), col("station_cnt").cast("string"),
                lit(" 个，缺口 "), round(col("gap"), 1).cast("string"),
                lit("；周边商业/办公/停车/交通 POI "),
                col("poi_commercial").plus(col("poi_office")).plus(col("poi_parking")).plus(col("poi_transit")).cast("string"),
                lit(" 个，路网密度 "), round(col("road_density"), 1).cast("string"),
                lit(" km/km²，属"), col("cluster_name"),
                lit("。建议新增约 "), col("suggested_piles").cast("string"), lit(" 个充电桩。")
        )).cache();
        long candCnt = candidates.count();
        System.out.println("== 候选点筛选完成：" + candCnt + " 个");

        // ---------------- 6. 区级统计、聚类统计及其他汇总表 ----------------
        Dataset<Row> distAgg = main.groupBy("district").agg(
                count(lit(1)).alias("grid_cnt"),
                sum("station_cnt").alias("station_cnt"),
                sum("pile_cnt").alias("pile_cnt"),
                sum("pred_stations").alias("pred_stations"),
                sum(when(col("gap").gt(0), col("gap")).otherwise(lit(0))).alias("total_gap"),
                avg("gap").alias("avg_gap"),
                avg("score").alias("avg_score"),
                sum(when(col("gap").geq(1.0), lit(1)).otherwise(lit(0))).alias("high_gap_grids"),
                sum(when(col("station_cnt").gt(0), lit(1)).otherwise(lit(0))).alias("covered_grids"));
        Dataset<Row> candDist = candidates.groupBy("district").agg(count(lit(1)).alias("candidate_cnt"))
                .withColumnRenamed("district", "c_district");
        Dataset<Row> districtsR = districts.withColumnRenamed("district", "d_district");
        Dataset<Row> distStats = distAgg
                .join(districtsR, distAgg.col("district").equalTo(districtsR.col("d_district")))
                .join(candDist, distAgg.col("district").equalTo(candDist.col("c_district")), "left")
                .drop("d_district", "c_district")
                .na().fill(0, new String[]{"candidate_cnt"})
                .withColumn("population", col("population").cast("int"))
                .withColumn("coverage_rate", round(col("covered_grids").cast("double").divide(col("grid_cnt")), 4))
                .withColumn("stations_per_10k", round(col("station_cnt").cast("double").multiply(10000.0).divide(col("population")), 2))
                .withColumn("pred_stations", round(col("pred_stations"), 2))
                .withColumn("total_gap", round(col("total_gap"), 2))
                .withColumn("avg_gap", round(col("avg_gap"), 2))
                .withColumn("avg_score", round(col("avg_score"), 1))
                .withColumn("rank_by_station", row_number().over(Window.orderBy(col("station_cnt").desc())))
                .select("district", "district_code", "population", "area_km2", "center_lng", "center_lat",
                        "grid_cnt", "station_cnt", "pile_cnt", "pred_stations", "total_gap", "avg_gap", "avg_score",
                        "high_gap_grids", "covered_grids", "coverage_rate", "candidate_cnt", "stations_per_10k", "rank_by_station")
                .cache();

        Dataset<Row> clusterStats = main.groupBy("cluster_id", "cluster_name").agg(
                count(lit(1)).alias("grid_cnt"),
                round(avg("pred_stations"), 2).alias("avg_pred"),
                round(avg("station_cnt"), 2).alias("avg_station"),
                round(avg("gap"), 2).alias("avg_gap"),
                round(avg("score"), 1).alias("avg_score"),
                round(avg("population"), 0).cast("int").alias("avg_pop"),
                round(sum("gap"), 1).alias("total_gap"),
                round(avg("gap_norm"), 4).alias("avg_gap_norm"))
                .orderBy("cluster_id");

        // 运营商 / 站点类型统计
        long totalPile = stations.agg(sum("piles")).head().getLong(0);
        Dataset<Row> opStats = stations.groupBy("operator")
                .agg(count(lit(1)).alias("station_cnt"), sum("piles").alias("pile_cnt"))
                .withColumn("pile_cnt", col("pile_cnt").cast("int"))
                .withColumn("station_share", round(col("station_cnt").cast("double").divide(stationCnt), 4))
                .withColumn("pile_share", round(col("pile_cnt").cast("double").divide(totalPile), 4))
                .orderBy(col("station_cnt").desc());
        Dataset<Row> typeStats = stations.groupBy("station_type")
                .agg(count(lit(1)).alias("station_cnt"), sum("piles").alias("pile_cnt"),
                        sum("fast_piles").alias("fast_pile_cnt"))
                .withColumn("pile_cnt", col("pile_cnt").cast("int"))
                .withColumn("fast_pile_cnt", col("fast_pile_cnt").cast("int"))
                .withColumn("station_share", round(col("station_cnt").cast("double").divide(stationCnt), 4))
                .withColumn("pile_share", round(col("pile_cnt").cast("double").divide(totalPile), 4))
                .orderBy(col("station_cnt").desc());

        // ---------------- 7. 概览与模型指标 ----------------
        Row ov = main.agg(
                sum("station_cnt").alias("s"), sum("pile_cnt").alias("p"),
                count(lit(1)).alias("g"),
                sum(when(col("station_cnt").gt(0), lit(1)).otherwise(lit(0))).alias("cov"),
                sum(when(col("gap").geq(1.0), lit(1)).otherwise(lit(0))).alias("hg"),
                sum("pred_stations").alias("ps"),
                sum(when(col("gap").gt(0), col("gap")).otherwise(lit(0))).alias("tg")
        ).first();
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        StructType ovSchema = new StructType(new StructField[]{
                new StructField("station_cnt", DataTypes.LongType, true, Metadata.empty()),
                new StructField("pile_cnt", DataTypes.LongType, true, Metadata.empty()),
                new StructField("grid_cnt", DataTypes.LongType, true, Metadata.empty()),
                new StructField("covered_grids", DataTypes.LongType, true, Metadata.empty()),
                new StructField("high_gap_grids", DataTypes.LongType, true, Metadata.empty()),
                new StructField("candidate_cnt", DataTypes.LongType, true, Metadata.empty()),
                new StructField("pred_stations", DataTypes.DoubleType, true, Metadata.empty()),
                new StructField("total_gap", DataTypes.DoubleType, true, Metadata.empty()),
                new StructField("model_r2", DataTypes.DoubleType, true, Metadata.empty()),
                new StructField("updated_at", DataTypes.StringType, true, Metadata.empty())
        });
        List<Row> ovRows = new ArrayList<>();
        ovRows.add(RowFactory.create(
                ov.getLong(0), ov.getLong(1), ov.getLong(2), ov.getLong(3), ov.getLong(4), candCnt,
                rnd(ov.getDouble(5), 1), rnd(ov.getDouble(6), 1), rnd(r2, 4), ts));
        Dataset<Row> overview = spark.createDataFrame(ovRows, ovSchema);

        StructType mSchema = new StructType(new StructField[]{
                new StructField("r2_log", DataTypes.DoubleType, true, Metadata.empty()),
                new StructField("rmse_log", DataTypes.DoubleType, true, Metadata.empty()),
                new StructField("mae_log", DataTypes.DoubleType, true, Metadata.empty()),
                new StructField("mae_cnt", DataTypes.DoubleType, true, Metadata.empty()),
                new StructField("train_cnt", DataTypes.LongType, true, Metadata.empty()),
                new StructField("test_cnt", DataTypes.LongType, true, Metadata.empty()),
                new StructField("seed", DataTypes.IntegerType, true, Metadata.empty()),
                new StructField("trained_at", DataTypes.StringType, true, Metadata.empty())
        });
        List<Row> mRows = new ArrayList<>();
        mRows.add(RowFactory.create(rnd(r2, 4), rnd(rmse, 4), rnd(mae, 4), rnd(maeCnt, 2),
                trainCnt, testCnt, SEED, ts));
        Dataset<Row> metrics = spark.createDataFrame(mRows, mSchema);

        // ---------------- 8. 写入 MySQL ----------------
        Dataset<Row> dimGrid = base.select("grid_id", "district", "district_code", "lng", "lat", "population",
                "poi_residential", "poi_commercial", "poi_office", "poi_parking", "poi_transit",
                "poi_hospital", "poi_school", "poi_hotel", "road_density", "dist_center", "dist_district");
        Dataset<Row> gridSummary = main.select("grid_id", "district", "district_code", "lng", "lat", "population",
                "poi_residential", "poi_commercial", "poi_office", "poi_parking", "poi_transit",
                "poi_hospital", "poi_school", "poi_hotel", "road_density", "dist_center", "dist_district",
                "station_cnt", "pile_cnt", "pred_stations", "gap", "gap_norm", "access_norm", "scenario_norm",
                "coverage_norm", "score", "suggested_piles", "cluster_id", "cluster_name", "rank_overall", "rank_in_district");
        Dataset<Row> candOut = candidates.select("candidate_rank", "grid_id", "district", "lng", "lat",
                "pred_stations", "station_cnt", "gap", "score", "gap_norm", "access_norm", "scenario_norm",
                "coverage_norm", "suggested_piles", "cluster_name", "poi_commercial", "poi_residential",
                "poi_transit", "poi_hospital", "road_density", "dist_center", "population", "reason");

        writeMysql(dimGrid, "dim_grid");
        writeMysql(gridSummary, "ads_grid_summary");
        writeMysql(candOut, "ads_site_candidates");
        writeMysql(distStats, "ads_district_stats");
        writeMysql(clusterStats, "ads_cluster_stats");
        writeMysql(impDf, "ads_feature_importance");
        writeMysql(overview, "ads_overview");
        writeMysql(metrics, "ads_model_metrics");
        writeMysql(opStats, "ads_operator_stats");
        writeMysql(typeStats, "ads_type_stats");

        // 输出摘要到本地，便于核对
        String summary = String.format("{\"station_cnt\":%d,\"pile_cnt\":%d,\"grid_cnt\":%d,\"candidate_cnt\":%d,"
                        + "\"r2\":%.4f,\"rmse\":%.4f,\"mae\":%.4f,\"mae_cnt\":%.2f,\"train_cnt\":%d,\"test_cnt\":%d,\"updated_at\":\"%s\"}",
                ov.getLong(0), ov.getLong(1), gridCnt, candCnt, r2, rmse, mae, maeCnt, trainCnt, testCnt, ts);
        try {
            java.nio.file.Files.write(java.nio.file.Paths.get(BASE, "out", "pipeline_summary.json"),
                    summary.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            e.printStackTrace();
        }
        System.out.println("== 已写入 MySQL 10 张表；摘要：" + summary);

        spark.stop();
    }

    private static double rnd(double v, int scale) {
        double f = Math.pow(10, scale);
        return Math.round(v * f) / f;
    }

    private static Dataset<Row> minMax(Dataset<Row> df, String rawCol, String outCol) {
        Row r = df.agg(min(rawCol).alias("mn"), max(rawCol).alias("mx")).first();
        double mn = r.isNullAt(0) ? 0 : r.getDouble(0);
        double mx = r.isNullAt(1) ? 0 : r.getDouble(1);
        double range = mx - mn;
        if (range < 1e-12) return df.withColumn(outCol, lit(0.5));
        return df.withColumn(outCol, least(lit(1.0), greatest(lit(0.0), col(rawCol).minus(mn).divide(range))));
    }

    private static void writeMysql(Dataset<Row> df, String table) {
        if (MYSQL_PWD == null || MYSQL_PWD.isEmpty()) {
            throw new IllegalStateException("缺少环境变量 MYSQL_PWD，请先设置 MySQL 密码后再运行");
        }
        df.write().format("jdbc")
                .option("url", MYSQL_URL)
                .option("dbtable", table)
                .option("user", MYSQL_USER)
                .option("password", MYSQL_PWD)
                .option("driver", "com.mysql.cj.jdbc.Driver")
                .option("createTableOptions", "ENGINE=InnoDB DEFAULT CHARSET=utf8mb4")
                .mode(SaveMode.Overwrite)
                .save();
        System.out.println("== 写入表 " + table + " 完成");
    }
}
