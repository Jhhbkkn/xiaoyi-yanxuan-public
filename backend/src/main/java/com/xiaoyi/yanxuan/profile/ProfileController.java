package com.xiaoyi.yanxuan.profile;

import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.profile.dto.ProfileData;
import com.xiaoyi.yanxuan.profile.dto.ProfileResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {
    private final ProfileService service;

    public ProfileController(ProfileService service) { this.service = service; }

    @GetMapping
    public ApiResponse<ProfileResponse> get(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(service.get(user));
    }

    @PutMapping
    public ApiResponse<ProfileResponse> save(@AuthenticationPrincipal UserPrincipal user,
                                            @Valid @RequestBody ProfileData data) {
        return ApiResponse.ok(service.save(user, data, false));
    }

    @PostMapping("/import-local")
    public ApiResponse<ProfileResponse> importLocal(@AuthenticationPrincipal UserPrincipal user,
                                                   @Valid @RequestBody ProfileData data) {
        return ApiResponse.ok(service.save(user, data, true));
    }
}
