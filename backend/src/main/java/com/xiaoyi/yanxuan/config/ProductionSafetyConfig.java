package com.xiaoyi.yanxuan.config;

import com.xiaoyi.yanxuan.operations.OperationAudit;

import java.net.URI;
import java.util.Base64;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/** Refuse production startup with development credentials or an unintended database. */
@Configuration(proxyBeanMethods = false)
@Profile("prod")
public class ProductionSafetyConfig {
    private static final String LEGACY_KEY_HASH =
            "7e78c92efe8bbd33bb8bfb3206de301f301c0ae9661f6587705e69b3e34de607";

    public ProductionSafetyConfig(Environment environment) {
        String secret = environment.getProperty("app.jwt.secret", "");
        int keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(secret).length;
        } catch (IllegalArgumentException error) {
            throw invalid("JWT_SECRET 必须是至少 32 字节随机密钥的 Base64 编码");
        }
        if (keyBytes < 32 || LEGACY_KEY_HASH.equals(OperationAudit.hash(secret))) {
            throw invalid("请配置独立的 JWT_SECRET，不能使用开发默认密钥");
        }
        if (!environment.getProperty("spring.datasource.url", "").startsWith("jdbc:mysql://")) {
            throw invalid("生产环境必须使用 MySQL 持久数据库");
        }
        if (environment.getProperty("spring.datasource.password", "").isBlank()) {
            throw invalid("生产数据库密码不能为空");
        }
        String origins = environment.getProperty("app.cors.allowed-origins", "");
        if (origins.isBlank()) throw invalid("请配置网站的 HTTPS 域名白名单");
        for (String origin : origins.split(",", -1)) {
            try {
                URI uri = URI.create(origin.trim());
                if (!"https".equals(uri.getScheme()) || uri.getHost() == null
                        || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                        || (uri.getPath() != null && !uri.getPath().isEmpty())
                        || "localhost".equalsIgnoreCase(uri.getHost())
                        || "127.0.0.1".equals(uri.getHost())) {
                    throw invalid("域名白名单必须是明确的 HTTPS Origin，不能使用本机地址或通配符");
                }
            } catch (IllegalArgumentException error) {
                throw invalid("域名白名单必须是有效的 HTTPS Origin");
            }
        }
    }

    private static IllegalStateException invalid(String message) {
        return new IllegalStateException("生产配置检查未通过：" + message);
    }
}
