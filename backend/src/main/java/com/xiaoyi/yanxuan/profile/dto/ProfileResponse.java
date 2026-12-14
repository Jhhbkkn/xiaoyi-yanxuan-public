package com.xiaoyi.yanxuan.profile.dto;

public record ProfileResponse(boolean saved, ProfileData profile, boolean imported) {
    public ProfileResponse(boolean saved, ProfileData profile) { this(saved, profile, false); }
}
