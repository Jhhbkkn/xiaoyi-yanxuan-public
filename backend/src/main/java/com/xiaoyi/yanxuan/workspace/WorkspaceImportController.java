package com.xiaoyi.yanxuan.workspace;

import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workspace/import")
public class WorkspaceImportController {
    private final WorkspaceImportService service;

    public WorkspaceImportController(WorkspaceImportService service) {
        this.service = service;
    }

    @PostMapping("/precheck")
    public ApiResponse<WorkspaceImportService.Report> precheck(@AuthenticationPrincipal UserPrincipal user,
                                                               @RequestBody WorkspaceImportService.Request request) {
        return ApiResponse.ok(service.precheck(user.id(), request));
    }

    @PostMapping
    public ApiResponse<WorkspaceImportService.Report> confirm(@AuthenticationPrincipal UserPrincipal user,
                                                              @RequestBody WorkspaceImportService.Request request) {
        return ApiResponse.ok(service.confirm(user.id(), request));
    }
}
