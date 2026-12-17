package com.homeschool.platform.module.statistics.controller;

import com.homeschool.platform.common.api.ApiResponse;
import com.homeschool.platform.module.statistics.service.StatisticsService;
import com.homeschool.platform.module.statistics.vo.StatisticsOverviewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "综合数据统计")
@RestController
@RequestMapping("/api/v1/statistics")
public class StatisticsController {

    private final StatisticsService statisticsService;

    public StatisticsController(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    @Operation(summary = "管理员综合统计与可视化数据")
    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('statistics:read')")
    public ApiResponse<StatisticsOverviewVO> overview() {
        return ApiResponse.success(statisticsService.overview());
    }
}
