package com.xiaoyi.yanxuan.auth.dto;

import com.xiaoyi.yanxuan.security.UserPrincipal;
import java.util.List;

public record UserResponse(Long id, String username, String email, String displayName, List<String> roles) {
    public static UserResponse from(UserPrincipal principal) {
        return new UserResponse(principal.id(), principal.username(), principal.email(), principal.displayName(), principal.roles());
    }
}
