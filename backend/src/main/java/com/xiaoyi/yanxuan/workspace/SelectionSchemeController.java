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
@RequestMapping("/api/selection-schemes")
public class SelectionSchemeController {
    private final SelectionSchemeService service;

    public SelectionSchemeController(SelectionSchemeService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<SelectionSchemeService.Scheme>> list(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(service.schemes(user.id()));
    }

    @GetMapping("/{clientKey}")
    public ApiResponse<SelectionSchemeService.Scheme> get(@AuthenticationPrincipal UserPrincipal user,
                                                          @PathVariable String clientKey) {
        return ApiResponse.ok(service.scheme(user.id(), clientKey));
    }

    @PostMapping
    public ApiResponse<SelectionSchemeService.Scheme> create(@AuthenticationPrincipal UserPrincipal user,
                                                             @RequestBody SelectionSchemeService.CreateRequest request) {
        return ApiResponse.ok(service.create(user.id(), request));
    }

    @PutMapping("/{clientKey}")
    public ApiResponse<SelectionSchemeService.Scheme> update(@AuthenticationPrincipal UserPrincipal user,
                                                             @PathVariable String clientKey,
                                                             @RequestBody SelectionSchemeService.UpdateRequest request) {
        return ApiResponse.ok(service.update(user.id(), clientKey, request));
    }

    @DeleteMapping("/{clientKey}")
    public ApiResponse<SelectionSchemeService.DeleteResult> delete(@AuthenticationPrincipal UserPrincipal user,
                                                                   @PathVariable String clientKey,
                                                                   @RequestParam(required = false) Integer baseRevision) {
        return ApiResponse.ok(service.delete(user.id(), clientKey, baseRevision));
    }
}
