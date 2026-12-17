package com.homeschool.platform.module.attendance.vo;

public record AttendanceClassOptionVO(
        Long id,
        String label,
        Long gradeId,
        String gradeName,
        Long classId,
        String className) {
}
