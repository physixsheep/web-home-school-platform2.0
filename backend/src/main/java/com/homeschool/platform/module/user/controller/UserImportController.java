package com.homeschool.platform.module.user.controller;

import com.homeschool.platform.common.api.ApiResponse;
import com.homeschool.platform.module.user.service.UserImportService;
import com.homeschool.platform.module.user.vo.UserImportResultVO;
import com.homeschool.platform.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

@Tag(name = "管理员-用户批量导入")
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasAuthority('user:manage')")
public class UserImportController {

    private final UserImportService importService;

    public UserImportController(UserImportService importService) {
        this.importService = importService;
    }

    @Operation(summary = "下载用户批量导入模板")
    @GetMapping("/import-template")
    public ResponseEntity<byte[]> template() {
        byte[] content = importService.createTemplate();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .contentLength(content.length)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("用户批量导入模板.xlsx", StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(content);
    }

    @Operation(summary = "批量导入用户")
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<UserImportResultVO> importUsers(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(
                importService.importFile(file, principal.getUserId()));
    }
}
