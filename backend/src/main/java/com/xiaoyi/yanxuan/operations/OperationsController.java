package com.xiaoyi.yanxuan.operations;

import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import com.xiaoyi.yanxuan.university.SourceCorrectionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequestMapping("/api/admin/operations")
public class OperationsController {
    private final OperationsService service; private final AiOperations ai; private final SourceCorrectionService sources;
    private final com.xiaoyi.yanxuan.account.MailDelivery mail;
    private final com.xiaoyi.yanxuan.account.AccountRateLimit limit;
    public OperationsController(OperationsService service,AiOperations ai,SourceCorrectionService sources,
            com.xiaoyi.yanxuan.account.MailDelivery mail,com.xiaoyi.yanxuan.account.AccountRateLimit limit){this.service=service;this.ai=ai;this.sources=sources;this.mail=mail;this.limit=limit;}
    public record UserState(boolean enabled,@NotBlank @Size(max=1000) String reason){}
    public record Reply(@NotBlank String status,@Size(max=1000) @NotNull String reply,@NotBlank @Size(max=1000) String reason){}
    public record AiControl(boolean paused,@Min(1) @Max(1000) int userDailyLimit,@Min(1) @Max(10000) int dailyLimit,@NotBlank @Size(max=1000) String reason){}
    @GetMapping("/overview") public ApiResponse<Map<String,Object>> overview(){return ApiResponse.ok(service.overview());}
    @GetMapping("/mail") public ApiResponse<Map<String,Object>> mail(){return ApiResponse.ok(Map.of("ready",mail.ready(),"sender",mail.senderAddress()));}
    @PostMapping("/mail/test") public ApiResponse<Void> testMail(@AuthenticationPrincipal UserPrincipal user){limit.consume("admin-mail-test",Long.toString(user.id()),3600,1);mail.sendTest();return ApiResponse.ok("测试邮件已交给邮件服务器，请检查发件邮箱的收件箱或垃圾邮件。");}
    @GetMapping("/users") public ApiResponse<Map<String,Object>> users(@RequestParam(defaultValue="") @Size(max=120) String q,@RequestParam(defaultValue="1") @Min(1) @Max(100000) int page){return ApiResponse.ok(service.users(q,page));}
    @PatchMapping("/users/{id}") public ApiResponse<Void> enabled(@AuthenticationPrincipal UserPrincipal user,@PathVariable long id,@Valid @RequestBody UserState data){service.enabled(user.id(),id,data.enabled(),data.reason());return ApiResponse.ok("账号状态已更新");}
    @GetMapping("/feedback") public ApiResponse<Map<String,Object>> feedback(@RequestParam(defaultValue="") @Size(max=32) String status,@RequestParam(defaultValue="1") @Min(1) @Max(100000) int page){return ApiResponse.ok(service.feedbackList(null,status,page));}
    @PatchMapping("/feedback/{id}") public ApiResponse<Void> reply(@AuthenticationPrincipal UserPrincipal user,@PathVariable long id,@Valid @RequestBody Reply data){service.reply(user.id(),id,data.status(),data.reply(),data.reason());return ApiResponse.ok("反馈已更新");}
    @GetMapping("/ai") public ApiResponse<Map<String,Object>> ai(){return ApiResponse.ok(ai.usage(30));}
    @PutMapping("/ai") public ApiResponse<Void> ai(@AuthenticationPrincipal UserPrincipal user,@Valid @RequestBody AiControl data){ai.update(user.id(),data.paused(),data.userDailyLimit(),data.dailyLimit(),data.reason());return ApiResponse.ok("AI 设置已保存");}
    @GetMapping("/audit") public ApiResponse<Map<String,Object>> audit(@RequestParam(defaultValue="1") @Min(1) @Max(100000) int page){return ApiResponse.ok(service.audit(page));}
    @GetMapping("/schools") public ApiResponse<Map<String,Object>> schools(@RequestParam(defaultValue="") @Size(max=100) String q,@RequestParam(defaultValue="1") @Min(1) @Max(100000) int page){return ApiResponse.ok(sources.schools(q,page));}
    @GetMapping("/fields") public ApiResponse<Map<String,Object>> fields(@RequestParam @Size(max=100) String school){return ApiResponse.ok(sources.fields(school));}
    @PutMapping("/fields") public ApiResponse<Void> correct(@AuthenticationPrincipal UserPrincipal user,@Valid @RequestBody SourceCorrectionService.Edit data){sources.edit(user.id(),data);return ApiResponse.ok(data.restore()?"已恢复原始资料":"修正已保存，并标记为待核对");}
}
