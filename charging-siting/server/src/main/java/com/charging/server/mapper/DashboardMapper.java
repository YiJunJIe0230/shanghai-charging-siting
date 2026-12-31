package com.charging.server.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 只读查询：全部读取 Spark 预计算好的 ADS 表，不做实时聚合。
 */
public interface DashboardMapper {

    @Select("SELECT station_cnt AS stationCnt, pile_cnt AS pileCnt, grid_cnt AS gridCnt, "
            + "covered_grids AS coveredGrids, high_gap_grids AS highGapGrids, candidate_cnt AS candidateCnt, "
            + "pred_stations AS predStations, total_gap AS totalGap, model_r2 AS modelR2, updated_at AS updatedAt "
            + "FROM ads_overview LIMIT 1")
    Map<String, Object> overview();

    @Select({"<script>",
            "SELECT grid_id AS gridId, district, lng, lat, population, station_cnt AS stationCnt, "
                    + "pile_cnt AS pileCnt, pred_stations AS predStations, gap, score, "
                    + "cluster_id AS clusterId, cluster_name AS clusterName ",
            "FROM ads_grid_summary ",
            "<where><if test=\"district != null and district != ''\">district = #{district}</if></where> ",
            "ORDER BY station_cnt DESC",
            "</script>"})
    List<Map<String, Object>> mapSupply(@Param("district") String district);

    @Select({"<script>",
            "SELECT grid_id AS gridId, district, lng, lat, pred_stations AS predStations, "
                    + "station_cnt AS stationCnt, gap, gap_norm AS gapNorm, score, "
                    + "cluster_id AS clusterId, cluster_name AS clusterName ",
            "FROM ads_grid_summary ",
            "<where>",
            "<if test=\"district != null and district != ''\">AND district = #{district} </if>",
            "<if test=\"cluster != null\">AND cluster_id = #{cluster} </if>",
            "</where> ",
            "ORDER BY gap DESC",
            "</script>"})
    List<Map<String, Object>> mapDemand(@Param("district") String district, @Param("cluster") Integer cluster);

    @Select({"<script>",
            "SELECT candidate_rank AS candidateRank, grid_id AS gridId, district, lng, lat, "
                    + "pred_stations AS predStations, station_cnt AS stationCnt, gap, score, "
                    + "gap_norm AS gapNorm, access_norm AS accessNorm, scenario_norm AS scenarioNorm, "
                    + "coverage_norm AS coverageNorm, suggested_piles AS suggestedPiles, cluster_name AS clusterName, "
                    + "poi_commercial AS poiCommercial, poi_residential AS poiResidential, poi_transit AS poiTransit, "
                    + "poi_hospital AS poiHospital, road_density AS roadDensity, dist_center AS distCenter, "
                    + "population, reason ",
            "FROM ads_site_candidates ",
            "<where><if test=\"district != null and district != ''\">district = #{district}</if></where> ",
            "ORDER BY candidate_rank LIMIT #{limit}",
            "</script>"})
    List<Map<String, Object>> candidates(@Param("district") String district, @Param("limit") Integer limit);

    @Select("SELECT grid_id AS gridId, district, district_code AS districtCode, lng, lat, population, "
            + "poi_residential AS poiResidential, poi_commercial AS poiCommercial, poi_office AS poiOffice, "
            + "poi_parking AS poiParking, poi_transit AS poiTransit, poi_hospital AS poiHospital, "
            + "poi_school AS poiSchool, poi_hotel AS poiHotel, road_density AS roadDensity, "
            + "dist_center AS distCenter, dist_district AS distDistrict, station_cnt AS stationCnt, "
            + "pile_cnt AS pileCnt, pred_stations AS predStations, gap, gap_norm AS gapNorm, "
            + "access_norm AS accessNorm, scenario_norm AS scenarioNorm, coverage_norm AS coverageNorm, "
            + "score, suggested_piles AS suggestedPiles, cluster_id AS clusterId, cluster_name AS clusterName, "
            + "rank_overall AS rankOverall, rank_in_district AS rankInDistrict "
            + "FROM ads_grid_summary WHERE grid_id = #{gridId}")
    Map<String, Object> gridDetail(@Param("gridId") String gridId);

    @Select("SELECT district, district_code AS districtCode, population, area_km2 AS areaKm2, "
            + "center_lng AS centerLng, center_lat AS centerLat, grid_cnt AS gridCnt, "
            + "station_cnt AS stationCnt, pile_cnt AS pileCnt, pred_stations AS predStations, "
            + "total_gap AS totalGap, avg_gap AS avgGap, avg_score AS avgScore, "
            + "high_gap_grids AS highGapGrids, covered_grids AS coveredGrids, coverage_rate AS coverageRate, "
            + "candidate_cnt AS candidateCnt, stations_per_10k AS stationsPer10k, rank_by_station AS rankByStation "
            + "FROM ads_district_stats ORDER BY rank_by_station")
    List<Map<String, Object>> districtStats();

    @Select("SELECT cluster_id AS clusterId, cluster_name AS clusterName, grid_cnt AS gridCnt, "
            + "avg_pred AS avgPred, avg_station AS avgStation, avg_gap AS avgGap, avg_score AS avgScore, "
            + "avg_pop AS avgPop, total_gap AS totalGap, avg_gap_norm AS avgGapNorm "
            + "FROM ads_cluster_stats ORDER BY cluster_id")
    List<Map<String, Object>> clusterSummary();

    @Select("SELECT r2_log AS r2Log, rmse_log AS rmseLog, mae_log AS maeLog, mae_cnt AS maeCnt, "
            + "train_cnt AS trainCnt, test_cnt AS testCnt, seed, trained_at AS trainedAt "
            + "FROM ads_model_metrics LIMIT 1")
    Map<String, Object> modelMetrics();

    @Select("SELECT `rank` AS `rank`, feature, feature_label AS featureLabel, importance "
            + "FROM ads_feature_importance ORDER BY `rank`")
    List<Map<String, Object>> featureImportance();

    @Select("SELECT operator, station_cnt AS stationCnt, pile_cnt AS pileCnt, "
            + "station_share AS stationShare, pile_share AS pileShare "
            + "FROM ads_operator_stats ORDER BY station_cnt DESC")
    List<Map<String, Object>> operatorStats();

    @Select("SELECT station_type AS stationType, station_cnt AS stationCnt, pile_cnt AS pileCnt, "
            + "fast_pile_cnt AS fastPileCnt, station_share AS stationShare, pile_share AS pileShare "
            + "FROM ads_type_stats ORDER BY station_cnt DESC")
    List<Map<String, Object>> typeStats();
}
