package com.xiaoyi.yanxuan.account;

import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account")
public class AccountController {
    private final AccountService service;
    private final MailDelivery mail;
    public AccountController(AccountService service,MailDelivery mail) {this.service=service;this.mail=mail;}
    public record Email(@NotBlank @Size(max=120) String email) {}
    public record Verification(@NotBlank @Size(max=120) String email,@NotBlank @Size(max=72) String password) {}
    public record Reset(@NotBlank @Size(max=120) String email,@NotBlank @Pattern(regexp="[0-9]{6}",message="请输入6位数字验证码") String code,@NotBlank @Size(max=72) String password) {}
    public record Confirmation(@NotBlank @Size(max=120) String email,@NotBlank @Pattern(regexp="[0-9]{6}",message="请输入6位数字验证码") String code) {}
    public record Change(@NotBlank @Size(max=72) String oldPassword,@NotBlank @Size(max=72) String password) {}
    @GetMapping("/mail-status") public ApiResponse<java.util.Map<String,Boolean>> ready() {return ApiResponse.ok(java.util.Map.of("ready",mail.ready()));}
    @GetMapping("/security") public ApiResponse<AccountService.Status> status(@AuthenticationPrincipal UserPrincipal user) {return ApiResponse.ok(service.status(user));}
    @PostMapping("/forgot-password") public ApiResponse<AccountService.Dispatch> forgot(@Valid @RequestBody Email data,HttpServletRequest request) {
        return ApiResponse.ok(service.requestReset(data.email(),request.getRemoteAddr()));
    }
    @PostMapping("/reset-password") public ApiResponse<Void> reset(@Valid @RequestBody Reset data,HttpServletRequest request) {
        service.reset(data.email(),data.code(),data.password(),request.getRemoteAddr());return ApiResponse.ok("密码已重置，请使用新密码登录。旧登录已失效。");
    }
    @PostMapping("/verify-email") public ApiResponse<AccountService.Dispatch> verify(@AuthenticationPrincipal UserPrincipal user,@Valid @RequestBody Verification data,HttpServletRequest request) {
        return ApiResponse.ok(service.requestVerification(user,data.email(),data.password(),request.getRemoteAddr()));
    }
    @PostMapping("/confirm-email") public ApiResponse<Void> confirm(@AuthenticationPrincipal UserPrincipal user,@Valid @RequestBody Confirmation data,HttpServletRequest request) {
        service.confirmEmail(user,data.email(),data.code(),request.getRemoteAddr());return ApiResponse.ok("邮箱已验证，请重新登录。原登录已失效。");
    }
    @PostMapping("/change-password") public ApiResponse<Void> change(@AuthenticationPrincipal UserPrincipal user,@Valid @RequestBody Change data,HttpServletRequest request) {
        service.change(user,data.oldPassword(),data.password(),request.getRemoteAddr());return ApiResponse.ok("密码已修改，请重新登录。旧登录已失效。");
    }
}
