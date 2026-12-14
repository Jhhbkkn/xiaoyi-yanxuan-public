package com.xiaoyi.yanxuan.workspace;

import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/comparison")
public class ComparisonController {
    private final ComparisonService service;

    public ComparisonController(ComparisonService service) {
        this.service = service;
    }

    @GetMapping("/current")
    public ApiResponse<ComparisonService.State> current(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(service.state(user.id()));
    }

    @PutMapping("/current")
    public ApiResponse<ComparisonService.State> saveCurrent(@AuthenticationPrincipal UserPrincipal user,
                                                            @RequestBody ComparisonService.SaveRequest request) {
        return ApiResponse.ok(service.saveState(user.id(), request));
    }

    @GetMapping("/schemes")
    public ApiResponse<List<ComparisonService.Scheme>> schemes(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(service.schemes(user.id()));
    }

    @GetMapping("/schemes/{clientKey}")
    public ApiResponse<ComparisonService.Scheme> scheme(@AuthenticationPrincipal UserPrincipal user,
                                                        @PathVariable String clientKey) {
        return ApiResponse.ok(service.scheme(user.id(), clientKey));
    }

    @PostMapping("/schemes")
    public ApiResponse<ComparisonService.Scheme> create(@AuthenticationPrincipal UserPrincipal user,
                                                        @RequestBody ComparisonService.CreateRequest request) {
        return ApiResponse.ok(service.create(user.id(), request));
    }

    @PutMapping("/schemes/{clientKey}")
    public ApiResponse<ComparisonService.Scheme> update(@AuthenticationPrincipal UserPrincipal user,
                                                        @PathVariable String clientKey,
                                                        @RequestBody ComparisonService.UpdateRequest request) {
        return ApiResponse.ok(service.update(user.id(), clientKey, request));
    }

    @DeleteMapping("/schemes/{clientKey}")
    public ApiResponse<ComparisonService.DeleteResult> delete(@AuthenticationPrincipal UserPrincipal user,
                                                              @PathVariable String clientKey,
                                                              @RequestParam(required = false) Integer baseRevision) {
        return ApiResponse.ok(service.delete(user.id(), clientKey, baseRevision));
    }
}
