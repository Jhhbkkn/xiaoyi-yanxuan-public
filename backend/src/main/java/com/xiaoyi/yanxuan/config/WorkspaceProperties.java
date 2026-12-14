package com.xiaoyi.yanxuan.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.workspace")
public record WorkspaceProperties(
        @DefaultValue("2000") int minDataYear,
        @DefaultValue("100") int browsingLimit,
        @DefaultValue("4") int maxComparisonEntries,
        @DefaultValue("12") int maxComparisonSchemes,
        @DefaultValue("8") int maxSelectionSchemes) {
}
