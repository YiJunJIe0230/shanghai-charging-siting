package com.charging.server.controller;

import com.charging.server.common.ApiResponse;
import com.charging.server.mapper.DashboardMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 可视化大屏所需的 9 个只读数据接口 + 健康检查。
 */
@RestController
@RequestMapping("/api")
public class DashboardController {

    private final DashboardMapper mapper;

    public DashboardController(DashboardMapper mapper) {
        this.mapper = mapper;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", "UP");
        m.put("time", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        return m;
    }

    /** 顶部 KPI 与数据更新时间 */
    @GetMapping("/overview")
    public Map<String, Object> overview() {
        return ApiResponse.ok(mapper.overview());
    }

    /** 网格供给分布（可按区筛选） */
    @GetMapping("/map/supply")
    public Map<String, Object> mapSupply(@RequestParam(value = "district", required = false) String district) {
        return ApiResponse.ok(mapper.mapSupply(district));
    }

    /** 网格需求预测与缺口（可按区、聚类类型筛选） */
    @GetMapping("/map/demand")
    public Map<String, Object> mapDemand(@RequestParam(value = "district", required = false) String district,
                                         @RequestParam(value = "cluster", required = false) Integer cluster) {
        return ApiResponse.ok(mapper.mapDemand(district, cluster));
    }

    /** 选址候选点排名 */
    @GetMapping("/site/candidates")
    public Map<String, Object> candidates(@RequestParam(value = "district", required = false) String district,
                                          @RequestParam(value = "limit", required = false, defaultValue = "100") Integer limit) {
        int lim = Math.max(1, Math.min(limit, 200));
        return ApiResponse.ok(mapper.candidates(district, lim));
    }

    /** 单个网格详情 */
    @GetMapping("/site/{gridId}")
    public Map<String, Object> siteDetail(@PathVariable("gridId") String gridId) {
        Map<String, Object> row = mapper.gridDetail(gridId);
        if (row == null) {
            return ApiResponse.fail(404, "网格不存在: " + gridId);
        }
        return ApiResponse.ok(row);
    }

    /** 16 个区统计 */
    @GetMapping("/district/stats")
    public Map<String, Object> districtStats() {
        return ApiResponse.ok(mapper.districtStats());
    }

    /** 聚类分区汇总 */
    @GetMapping("/cluster/summary")
    public Map<String, Object> clusterSummary() {
        return ApiResponse.ok(mapper.clusterSummary());
    }

    /** 模型指标 + 特征重要性 */
    @GetMapping("/model/metrics")
    public Map<String, Object> modelMetrics() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("metrics", mapper.modelMetrics());
        data.put("features", mapper.featureImportance());
        return ApiResponse.ok(data);
    }

    /** 运营商与站点类型统计（区域分析页用） */
    @GetMapping("/stats/station")
    public Map<String, Object> stationStats() {
        Map<String, Object> data = new LinkedHashMap<>();
        List<Map<String, Object>> ops = mapper.operatorStats();
        List<Map<String, Object>> types = mapper.typeStats();
        data.put("operators", ops);
        data.put("types", types);
        return ApiResponse.ok(data);
    }
}
