package com.xiaoyi.yanxuan.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xiaoyi.yanxuan.account.AccountPassword;
import com.xiaoyi.yanxuan.account.AccountRateLimit;
import com.xiaoyi.yanxuan.auth.dto.AuthResponse;
import com.xiaoyi.yanxuan.auth.dto.LoginRequest;
import com.xiaoyi.yanxuan.auth.dto.RegisterRequest;
import com.xiaoyi.yanxuan.auth.dto.UserResponse;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.security.JwtService;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import com.xiaoyi.yanxuan.user.entity.Role;
import com.xiaoyi.yanxuan.user.entity.User;
import com.xiaoyi.yanxuan.user.mapper.RoleMapper;
import com.xiaoyi.yanxuan.user.mapper.UserMapper;
import com.xiaoyi.yanxuan.user.mapper.UserRoleMapper;
import java.time.LocalDateTime;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AccountRateLimit rateLimit;
    private final int registerIpMax;
    private final int loginIpMax;
    private final int loginIdentityMax;

    public AuthService(UserMapper userMapper, RoleMapper roleMapper, UserRoleMapper userRoleMapper,
                       PasswordEncoder passwordEncoder, AuthenticationManager authenticationManager,
                       JwtService jwtService, AccountRateLimit rateLimit,
                       @Value("${app.auth.rate-limit.register-ip-max:30}") int registerIpMax,
                       @Value("${app.auth.rate-limit.login-ip-max:60}") int loginIpMax,
                       @Value("${app.auth.rate-limit.login-id-max:15}") int loginIdentityMax) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.rateLimit = rateLimit;
        this.registerIpMax = Math.max(1, registerIpMax);
        this.loginIpMax = Math.max(1, loginIpMax);
        this.loginIdentityMax = Math.max(1, loginIdentityMax);
    }

    @Transactional
    public void register(RegisterRequest request, String ip) {
        rateLimit.consume("auth-register-ip", clientIp(ip), 3600, registerIpMax);
        String identity = request.identity().trim().toLowerCase(Locale.ROOT);
        boolean phone = identity.matches("^1[3-9]\\d{9}$");
        boolean email = identity.length() <= 120 && identity.matches("^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+$");
        if (!phone && !email) throw new BusinessException(HttpStatus.BAD_REQUEST, "请输入有效的手机号或邮箱");
        AccountPassword.validate(request.password(), identity);
        long duplicates = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(phone ? User::getPhone : User::getEmail, identity));
        if (duplicates > 0) throw new BusinessException(HttpStatus.CONFLICT, "手机号或邮箱已被注册");
        User user = new User();
        user.setUsername("u_" + java.util.UUID.randomUUID().toString().replace("-", ""));
        if (phone) user.setPhone(identity); else user.setEmail(identity);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setDisplayName(identity);
        user.setEnabled(true);
        user.setEmailVerified(false);
        user.setAuthVersion(0);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.insert(user);
        Role userRole = roleMapper.selectOne(new LambdaQueryWrapper<Role>().eq(Role::getCode, "USER"));
        userRoleMapper.insertRelation(user.getId(), userRole.getId());
    }

    public AuthResponse login(LoginRequest request, String ip) {
        String identity = request.identity().trim().toLowerCase(Locale.ROOT);
        String remote = clientIp(ip);
        rateLimit.consume("auth-login-ip", remote, 900, loginIpMax);
        rateLimit.consume("auth-login-id", identity, 900, loginIdentityMax);
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(identity, request.password()));
        } catch (AuthenticationException exception) {
            log.warn("Login failed from ip={} role={}", remote, request.role());
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "用户名/邮箱或密码错误");
        }
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        if (request.role() != null && !principal.roles().contains(request.role())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "账号与所选登录身份不匹配");
        }
        return issueToken(principal);
    }

    public boolean logout(UserPrincipal principal, String token) {
        return jwtService.revokeToken(token, principal.id());
    }

    private AuthResponse issueToken(UserPrincipal principal) {
        return new AuthResponse(jwtService.createToken(principal), "Bearer", jwtService.expirationSeconds(), UserResponse.from(principal));
    }

    private static String clientIp(String ip) {
        return ip == null || ip.isBlank() ? "unknown" : ip.trim();
    }
}
