-- 上海充电桩需求预测与选址分析 结果库结构（MySQL 8.4）
-- 表由 Spark JDBC 首次写入时自动创建，这里导出结构供查阅/重建参考
CREATE DATABASE IF NOT EXISTS charging_dw DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE charging_dw;

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ads_cluster_stats` (
  `cluster_id` int NOT NULL,
  `cluster_name` text NOT NULL,
  `grid_cnt` bigint NOT NULL,
  `avg_pred` double DEFAULT NULL,
  `avg_station` double DEFAULT NULL,
  `avg_gap` double DEFAULT NULL,
  `avg_score` double DEFAULT NULL,
  `avg_pop` int DEFAULT NULL,
  `total_gap` double DEFAULT NULL,
  `avg_gap_norm` double DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ads_district_stats` (
  `district` text,
  `district_code` int DEFAULT NULL,
  `population` int DEFAULT NULL,
  `area_km2` double DEFAULT NULL,
  `center_lng` double DEFAULT NULL,
  `center_lat` double DEFAULT NULL,
  `grid_cnt` bigint NOT NULL,
  `station_cnt` bigint DEFAULT NULL,
  `pile_cnt` bigint DEFAULT NULL,
  `pred_stations` double DEFAULT NULL,
  `total_gap` double DEFAULT NULL,
  `avg_gap` double DEFAULT NULL,
  `avg_score` double DEFAULT NULL,
  `high_gap_grids` bigint DEFAULT NULL,
  `covered_grids` bigint DEFAULT NULL,
  `coverage_rate` double DEFAULT NULL,
  `candidate_cnt` bigint NOT NULL,
  `stations_per_10k` double DEFAULT NULL,
  `rank_by_station` int DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ads_feature_importance` (
  `rank` int DEFAULT NULL,
  `feature` text,
  `feature_label` text,
  `importance` double DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ads_grid_summary` (
  `grid_id` text,
  `district` text,
  `district_code` int DEFAULT NULL,
  `lng` double DEFAULT NULL,
  `lat` double DEFAULT NULL,
  `population` int DEFAULT NULL,
  `poi_residential` int DEFAULT NULL,
  `poi_commercial` int DEFAULT NULL,
  `poi_office` int DEFAULT NULL,
  `poi_parking` int DEFAULT NULL,
  `poi_transit` int DEFAULT NULL,
  `poi_hospital` int DEFAULT NULL,
  `poi_school` int DEFAULT NULL,
  `poi_hotel` int DEFAULT NULL,
  `road_density` double DEFAULT NULL,
  `dist_center` double DEFAULT NULL,
  `dist_district` double DEFAULT NULL,
  `station_cnt` int NOT NULL,
  `pile_cnt` int NOT NULL,
  `pred_stations` double NOT NULL,
  `gap` double DEFAULT NULL,
  `gap_norm` double DEFAULT NULL,
  `access_norm` double DEFAULT NULL,
  `scenario_norm` double DEFAULT NULL,
  `coverage_norm` double DEFAULT NULL,
  `score` double DEFAULT NULL,
  `suggested_piles` int NOT NULL,
  `cluster_id` int NOT NULL,
  `cluster_name` text NOT NULL,
  `rank_overall` int DEFAULT NULL,
  `rank_in_district` int DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ads_model_metrics` (
  `r2_log` double DEFAULT NULL,
  `rmse_log` double DEFAULT NULL,
  `mae_log` double DEFAULT NULL,
  `mae_cnt` double DEFAULT NULL,
  `train_cnt` bigint DEFAULT NULL,
  `test_cnt` bigint DEFAULT NULL,
  `seed` int DEFAULT NULL,
  `trained_at` text
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ads_operator_stats` (
  `operator` text,
  `station_cnt` bigint NOT NULL,
  `pile_cnt` int DEFAULT NULL,
  `station_share` double DEFAULT NULL,
  `pile_share` double DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ads_overview` (
  `station_cnt` bigint DEFAULT NULL,
  `pile_cnt` bigint DEFAULT NULL,
  `grid_cnt` bigint DEFAULT NULL,
  `covered_grids` bigint DEFAULT NULL,
  `high_gap_grids` bigint DEFAULT NULL,
  `candidate_cnt` bigint DEFAULT NULL,
  `pred_stations` double DEFAULT NULL,
  `total_gap` double DEFAULT NULL,
  `model_r2` double DEFAULT NULL,
  `updated_at` text
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ads_site_candidates` (
  `candidate_rank` int DEFAULT NULL,
  `grid_id` text,
  `district` text,
  `lng` double DEFAULT NULL,
  `lat` double DEFAULT NULL,
  `pred_stations` double NOT NULL,
  `station_cnt` int NOT NULL,
  `gap` double DEFAULT NULL,
  `score` double DEFAULT NULL,
  `gap_norm` double DEFAULT NULL,
  `access_norm` double DEFAULT NULL,
  `scenario_norm` double DEFAULT NULL,
  `coverage_norm` double DEFAULT NULL,
  `suggested_piles` int NOT NULL,
  `cluster_name` text NOT NULL,
  `poi_commercial` int DEFAULT NULL,
  `poi_residential` int DEFAULT NULL,
  `poi_transit` int DEFAULT NULL,
  `poi_hospital` int DEFAULT NULL,
  `road_density` double DEFAULT NULL,
  `dist_center` double DEFAULT NULL,
  `population` int DEFAULT NULL,
  `reason` text
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ads_type_stats` (
  `station_type` text,
  `station_cnt` bigint NOT NULL,
  `pile_cnt` int DEFAULT NULL,
  `fast_pile_cnt` int DEFAULT NULL,
  `station_share` double DEFAULT NULL,
  `pile_share` double DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `dim_grid` (
  `grid_id` text,
  `district` text,
  `district_code` int DEFAULT NULL,
  `lng` double DEFAULT NULL,
  `lat` double DEFAULT NULL,
  `population` int DEFAULT NULL,
  `poi_residential` int DEFAULT NULL,
  `poi_commercial` int DEFAULT NULL,
  `poi_office` int DEFAULT NULL,
  `poi_parking` int DEFAULT NULL,
  `poi_transit` int DEFAULT NULL,
  `poi_hospital` int DEFAULT NULL,
  `poi_school` int DEFAULT NULL,
  `poi_hotel` int DEFAULT NULL,
  `road_density` double DEFAULT NULL,
  `dist_center` double DEFAULT NULL,
  `dist_district` double DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

