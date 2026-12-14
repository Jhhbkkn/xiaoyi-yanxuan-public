package com.xiaoyi.yanxuan.favorite;

import com.xiaoyi.yanxuan.admission.entity.AdmissionOffering;
import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Legacy V1 endpoint disabled by default; current clients use /api/favorites/source. */
@RestController
@ConditionalOnProperty(name = "app.legacy-v1-api.enabled", havingValue = "true")
@RequestMapping("/api/favorites")
public class FavoriteController {
    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    @GetMapping
    public ApiResponse<List<AdmissionOffering>> list(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(favoriteService.list(principal.id()));
    }

    @PostMapping("/{offeringId}")
    public ApiResponse<Void> add(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long offeringId) {
        favoriteService.add(principal.id(), offeringId);
        return ApiResponse.ok("收藏成功");
    }

    @DeleteMapping("/{offeringId}")
    public ApiResponse<Void> remove(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long offeringId) {
        favoriteService.remove(principal.id(), offeringId);
        return ApiResponse.ok("已取消收藏");
    }
}
