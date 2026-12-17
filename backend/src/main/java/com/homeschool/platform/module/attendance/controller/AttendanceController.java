package com.homeschool.platform.module.attendance.controller;

import com.homeschool.platform.common.api.ApiResponse;
import com.homeschool.platform.module.attendance.dto.AttendanceBatchRequest;
import com.homeschool.platform.module.attendance.service.AttendanceService;
import com.homeschool.platform.module.attendance.vo.AttendanceClassOptionVO;
import com.homeschool.platform.module.attendance.vo.AttendanceClassSummaryVO;
import com.homeschool.platform.module.attendance.vo.AttendanceEntryRowVO;
import com.homeschool.platform.module.attendance.vo.AttendanceMonthlyVO;
import com.homeschool.platform.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Tag(name = "学生考勤")
@RestController
@RequestMapping("/api/v1/attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @Operation(summary = "查询可管理的班级")
    @GetMapping("/classes")
    @PreAuthorize("hasAuthority('attendance:manage')")
    public ApiResponse<List<AttendanceClassOptionVO>> classes(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(attendanceService.classOptions(principal));
    }

    @Operation(summary = "查询班级每日考勤登记表")
    @GetMapping("/entry")
    @PreAuthorize("hasAuthority('attendance:manage')")
    public ApiResponse<List<AttendanceEntryRowVO>> entry(
            @RequestParam Long classId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate attendanceDate,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(
                attendanceService.entryRows(classId, attendanceDate, principal));
    }

    @Operation(summary = "批量登记当天考勤")
    @PutMapping("/batch")
    @PreAuthorize("hasAuthority('attendance:manage')")
    public ApiResponse<Map<String, Integer>> batchSave(
            @Valid @RequestBody AttendanceBatchRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        int notifiedParents = attendanceService.batchSave(request, principal);
        return ApiResponse.success(Map.of("notifiedParents", notifiedParents));
    }

    @Operation(summary = "查询班级考勤汇总")
    @GetMapping("/class-summary")
    @PreAuthorize("hasAuthority('attendance:manage')")
    public ApiResponse<List<AttendanceClassSummaryVO>> classSummary(
            @RequestParam Long classId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(
                attendanceService.classSummary(classId, fromDate, toDate, principal));
    }

    @Operation(summary = "查询学生月历考勤")
    @GetMapping("/monthly")
    @PreAuthorize("hasAuthority('attendance:read')")
    public ApiResponse<AttendanceMonthlyVO> monthly(
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) String month,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(
                attendanceService.monthly(studentId, month, principal));
    }
}
