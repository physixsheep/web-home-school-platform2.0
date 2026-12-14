package com.homeschool.platform.module.statistics.service;

import com.homeschool.platform.module.statistics.mapper.StatisticsMapper;
import com.homeschool.platform.module.statistics.vo.StatisticsOverviewVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StatisticsService {

    private final StatisticsMapper statisticsMapper;

    public StatisticsService(StatisticsMapper statisticsMapper) {
        this.statisticsMapper = statisticsMapper;
    }

    @Transactional(readOnly = true)
    public StatisticsOverviewVO overview() {
        StatisticsOverviewVO overview = statisticsMapper.selectSummary();
        overview.setGrades(statisticsMapper.selectGradeStatistics());
        overview.setClasses(statisticsMapper.selectClassStatistics());
        overview.setGenderDistribution(
                statisticsMapper.selectStudentGenderDistribution());
        return overview;
    }
}
