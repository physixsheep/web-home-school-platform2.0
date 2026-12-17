package com.homeschool.platform.module.score.controller;

import com.homeschool.platform.common.api.ApiResponse;
import com.homeschool.platform.module.score.dto.ScoreBatchRequest;
import com.homeschool.platform.module.score.dto.ScorePublishRequest;
import com.homeschool.platform.module.score.service.ScoreService;
import com.homeschool.platform.module.score.service.ScoreSheetService;
import com.homeschool.platform.module.score.vo.ScoreChangeHistoryVO;
import com.homeschool.platform.module.score.vo.ScoreEntryRowVO;
import com.homeschool.platform.module.score.vo.ScoreImportResultVO;
import com.homeschool.platform.module.score.vo.ScoreReportVO;
import com.homeschool.platform.module.score.vo.ScoreStatsVO;
import com.homeschool.platform.module.score.vo.ScoreWorkspaceOptionsVO;
import com.homeschool.platform.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Tag(name = "学业成绩")
@RestController
@RequestMapping("/api/v1/scores")
public class ScoreController {

    private final ScoreService scoreService;
    private final ScoreSheetService sheetService;

    public ScoreController(
            ScoreService scoreService,
            ScoreSheetService sheetService) {
        this.scoreService = scoreService;
        this.sheetService = sheetService;
    }

    @Operation(summary = "查询教师成绩录入工作区选项")
    @GetMapping("/workspace-options")
    @PreAuthorize("hasAuthority('score:manage')")
    public ApiResponse<ScoreWorkspaceOptionsVO> workspaceOptions(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(scoreService.workspaceOptions(principal));
    }

    @Operation(summary = "查询班级学生成绩录入表")
    @GetMapping("/entry")
    @PreAuthorize("hasAuthority('score:manage')")
    public ApiResponse<List<ScoreEntryRowVO>> entryRows(
            @RequestParam Long examId,
            @RequestParam Long classId,
            @RequestParam Long subjectId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(
                scoreService.entryRows(examId, classId, subjectId, principal));
    }

    @Operation(summary = "批量保存或修改成绩")
    @PutMapping("/batch")
    @PreAuthorize("hasAuthority('score:manage')")
    public ApiResponse<Void> batchSave(
            @Valid @RequestBody ScoreBatchRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        scoreService.batchSave(request, principal);
        return ApiResponse.success();
    }

    @Operation(summary = "查询班级单科成绩统计")
    @GetMapping("/statistics")
    @PreAuthorize("hasAuthority('score:manage')")
    public ApiResponse<ScoreStatsVO> statistics(
            @RequestParam Long examId,
            @RequestParam Long classId,
            @RequestParam Long subjectId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(
                scoreService.statistics(examId, classId, subjectId, principal));
    }

    @Operation(summary = "下载班级学科成绩导入模板")
    @GetMapping("/import-template")
    @PreAuthorize("hasAuthority('score:manage')")
    public ResponseEntity<byte[]> importTemplate(
            @RequestParam Long examId,
            @RequestParam Long classId,
            @RequestParam Long subjectId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return excelResponse(
                sheetService.createTemplate(examId, classId, subjectId, principal),
                "成绩导入模板.xlsx");
    }

    @Operation(summary = "批量导入班级学科成绩")
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('score:manage')")
    public ApiResponse<ScoreImportResultVO> importScores(
            @RequestParam Long examId,
            @RequestParam Long classId,
            @RequestParam Long subjectId,
            @RequestParam(required = false) String changeReason,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(sheetService.importScores(
                examId,
                classId,
                subjectId,
                changeReason,
                file,
                principal));
    }

    @Operation(summary = "导出班级考试成绩单")
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('score:manage')")
    public ResponseEntity<byte[]> exportScores(
            @RequestParam Long examId,
            @RequestParam Long classId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return excelResponse(
                sheetService.exportScoreSheet(examId, classId, principal),
                "班级考试成绩单.xlsx");
    }

    @Operation(summary = "发布班级学科成绩")
    @PostMapping("/publish")
    @PreAuthorize("hasAuthority('score:manage')")
    public ApiResponse<Map<String, Integer>> publish(
            @Valid @RequestBody ScorePublishRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        int notifiedCount = scoreService.publishScores(request, principal);
        return ApiResponse.success(Map.of("notifiedCount", notifiedCount));
    }

    @Operation(summary = "管理员撤回班级学科成绩发布")
    @PostMapping("/withdraw")
    @PreAuthorize("hasAuthority('score:manage')")
    public ApiResponse<Void> withdraw(
            @Valid @RequestBody ScorePublishRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        scoreService.withdrawScores(request, principal);
        return ApiResponse.success();
    }

    @Operation(summary = "查询成绩修改历史")
    @GetMapping("/history")
    @PreAuthorize("hasAuthority('score:manage')")
    public ApiResponse<List<ScoreChangeHistoryVO>> history(
            @RequestParam Long examId,
            @RequestParam Long classId,
            @RequestParam Long subjectId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(
                scoreService.history(examId, classId, subjectId, principal));
    }

    @Operation(summary = "查询学生或绑定孩子的成绩报告")
    @GetMapping("/report")
    @PreAuthorize("hasAuthority('score:read')")
    public ApiResponse<ScoreReportVO> report(
            @RequestParam(required = false) Long studentId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(scoreService.report(studentId, principal));
    }

    private ResponseEntity<byte[]> excelResponse(byte[] content, String filename) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .contentLength(content.length)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(filename, StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(content);
    }
}

