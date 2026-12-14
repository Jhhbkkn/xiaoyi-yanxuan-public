package com.xiaoyi.yanxuan.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xiaoyi.yanxuan.user.entity.Role;
import com.xiaoyi.yanxuan.user.entity.User;
import com.xiaoyi.yanxuan.user.mapper.RoleMapper;
import com.xiaoyi.yanxuan.user.mapper.UserMapper;
import com.xiaoyi.yanxuan.user.mapper.UserRoleMapper;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Component
public class BootstrapAdminRunner implements ApplicationRunner {
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String password;
    private final String email;

    public BootstrapAdminRunner(UserMapper userMapper, RoleMapper roleMapper, UserRoleMapper userRoleMapper,
                                PasswordEncoder passwordEncoder,
                                @Value("${app.bootstrap-admin.username:}") String username,
                                @Value("${app.bootstrap-admin.password:}") String password,
                                @Value("${app.bootstrap-admin.email:}") String email) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.username = username;
        this.password = password;
        this.email = email;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password) || !StringUtils.hasText(email)) {
            return;
        }
        String normalizedUsername = username.trim().toLowerCase(java.util.Locale.ROOT);
        String normalizedEmail = email.trim().toLowerCase(java.util.Locale.ROOT);
        User existing = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, normalizedUsername));
        if (existing != null) {
            if (!userMapper.selectRoleCodes(existing.getId()).contains("ADMIN"))
                throw new IllegalStateException("管理员账号与已有普通账号冲突");
            return;
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getEmail, normalizedEmail)) > 0)
            throw new IllegalStateException("管理员邮箱已被其他账号使用");
        int types = (password.matches(".*[A-Za-z].*") ? 1 : 0) + (password.matches(".*[0-9].*") ? 1 : 0) + (password.matches(".*[!-/:-@\\[-`{-~].*") ? 1 : 0);
        if (password.length() < 8 || password.length() > 72 || !password.matches("^[!-~]+$") || types < 2 || password.equalsIgnoreCase(normalizedUsername))
            throw new IllegalStateException("管理员密码需为8至72位，且包含至少两类字符");
        User admin = new User();
        admin.setUsername(normalizedUsername);
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setDisplayName("系统管理员");
        admin.setEnabled(true);
        admin.setEmailVerified(false);
        admin.setAuthVersion(0);
        admin.setCreatedAt(LocalDateTime.now());
        admin.setUpdatedAt(LocalDateTime.now());
        userMapper.insert(admin);
        Role role = roleMapper.selectOne(new LambdaQueryWrapper<Role>().eq(Role::getCode, "ADMIN"));
        userRoleMapper.insertRelation(admin.getId(), role.getId());
    }
}
