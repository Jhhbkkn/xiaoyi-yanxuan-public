package com.xiaoyi.yanxuan.favorite;

import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/favorites/source")
public class SourceFavoriteController {
    private final SourceFavoriteService service;
    public SourceFavoriteController(SourceFavoriteService service) { this.service = service; }
    @GetMapping
    public ApiResponse<SourceFavoriteService.Favorites> list(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(service.list(user.id()));
    }
    @PutMapping("/schools")
    public ApiResponse<SourceFavoriteService.Favorites> addSchool(@AuthenticationPrincipal UserPrincipal user, @RequestParam String school) {
        return ApiResponse.ok(service.school(user.id(), school, true));
    }
    @DeleteMapping("/schools")
    public ApiResponse<SourceFavoriteService.Favorites> removeSchool(@AuthenticationPrincipal UserPrincipal user, @RequestParam String school) {
        return ApiResponse.ok(service.school(user.id(), school, false));
    }
    @PutMapping("/majors")
    public ApiResponse<SourceFavoriteService.Favorites> addMajor(@AuthenticationPrincipal UserPrincipal user,
            @RequestParam String school, @RequestParam String recordId) {
        return ApiResponse.ok(service.major(user.id(), school, recordId, true));
    }
    @DeleteMapping("/majors")
    public ApiResponse<SourceFavoriteService.Favorites> removeMajor(@AuthenticationPrincipal UserPrincipal user,
            @RequestParam String school, @RequestParam String recordId) {
        return ApiResponse.ok(service.major(user.id(), school, recordId, false));
    }
}
