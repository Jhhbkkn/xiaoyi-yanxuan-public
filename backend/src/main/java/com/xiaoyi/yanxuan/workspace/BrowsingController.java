package com.xiaoyi.yanxuan.workspace;

import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequestMapping("/api/browsing")
public class BrowsingController {
    private final BrowsingService service;

    public BrowsingController(BrowsingService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<BrowsingService.Listing> list(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(service.list(user.id()));
    }

    @PutMapping
    public ApiResponse<BrowsingService.Listing> upsert(@AuthenticationPrincipal UserPrincipal user,
                                                       @RequestBody BrowsingService.UpsertRequest request) {
        return ApiResponse.ok(service.upsert(user.id(), request));
    }

    @DeleteMapping
    public ApiResponse<BrowsingService.ClearResult> clear(@AuthenticationPrincipal UserPrincipal user,@RequestParam(defaultValue="0") Integer baseRevision) {
        return ApiResponse.ok(service.clear(user.id(),baseRevision));
    }

    @DeleteMapping("/{itemKey}")
    public ApiResponse<BrowsingService.Listing> delete(@AuthenticationPrincipal UserPrincipal user,
                                                       @PathVariable String itemKey,@RequestParam(defaultValue="0") Integer baseRevision) {
        return ApiResponse.ok(service.delete(user.id(), itemKey,baseRevision));
    }
}
