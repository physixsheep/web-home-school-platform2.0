package com.homeschool.platform.module.backup.controller;

import com.homeschool.platform.common.api.ApiResponse;
import com.homeschool.platform.common.api.PageResponse;
import com.homeschool.platform.module.backup.dto.BackupCreateRequest;
import com.homeschool.platform.module.backup.dto.BackupRestoreRequest;
import com.homeschool.platform.module.backup.service.BackupService;
import com.homeschool.platform.module.backup.vo.BackupRecordVO;
import com.homeschool.platform.module.backup.vo.BackupRestoreResultVO;
import com.homeschool.platform.module.backup.vo.BackupScheduleVO;
import com.homeschool.platform.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@Tag(name = "管理员-数据备份与恢复")
@RestController
@RequestMapping("/api/v1/admin/backups")
@PreAuthorize("hasAuthority('backup:manage')")
public class BackupController {

    private final BackupService backupService;

    public BackupController(BackupService backupService) {
        this.backupService = backupService;
    }

    @Operation(summary = "分页查询备份记录")
    @GetMapping
    public ApiResponse<PageResponse<BackupRecordVO>> page(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return ApiResponse.success(backupService.page(page, size));
    }

    @Operation(summary = "查询自动备份计划配置")
    @GetMapping("/schedule")
    public ApiResponse<BackupScheduleVO> schedule() {
        return ApiResponse.success(backupService.schedule());
    }

    @Operation(summary = "立即创建全量或增量备份")
    @PostMapping("/create")
    public ApiResponse<BackupRecordVO> create(
            @Valid @RequestBody BackupCreateRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(backupService.createManual(request, principal));
    }

    @Operation(summary = "下载备份文件")
    @GetMapping("/{backupId}/download")
    public ResponseEntity<org.springframework.core.io.Resource> download(
            @PathVariable Long backupId) {
        var file = backupService.download(backupId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(file.fileSize())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.fileName(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(file.resource());
    }

    @Operation(summary = "恢复指定备份及其增量备份链")
    @PostMapping("/{backupId}/restore")
    public ApiResponse<BackupRestoreResultVO> restore(
            @PathVariable Long backupId,
            @Valid @RequestBody BackupRestoreRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(
                backupService.restore(backupId, request, principal));
    }
}
