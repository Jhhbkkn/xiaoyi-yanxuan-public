package com.xiaoyi.yanxuan.workspace;

import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.config.WorkspaceProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workspace")
public class WorkspaceMetaController {
    private final WorkspaceProperties properties;

    public WorkspaceMetaController(WorkspaceProperties properties) {
        this.properties = properties;
    }

    public record Meta(int minDataYear, int browsingLimit, int maxComparisonEntries,
                       int maxComparisonSchemes, int maxSelectionSchemes) {}

    @GetMapping("/meta")
    public ApiResponse<Meta> meta() {
        return ApiResponse.ok(new Meta(properties.minDataYear(), properties.browsingLimit(),
                properties.maxComparisonEntries(), properties.maxComparisonSchemes(),
                properties.maxSelectionSchemes()));
    }
}
