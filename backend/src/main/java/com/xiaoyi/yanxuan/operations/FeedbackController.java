package com.xiaoyi.yanxuan.operations;

import com.xiaoyi.yanxuan.account.AccountRateLimit;
import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController @Validated @RequestMapping("/api/feedback")
public class FeedbackController {
    private final OperationsService service; private final AccountRateLimit limit;
    public FeedbackController(OperationsService service,AccountRateLimit limit){this.service=service;this.limit=limit;}
    public record Feedback(@NotBlank @Size(max=32) String category,@NotBlank @Size(max=2000) String content,@NotNull @Size(max=500) String pagePath){}
    @GetMapping public ApiResponse<Map<String,Object>> list(@AuthenticationPrincipal UserPrincipal user,@RequestParam(defaultValue="1") @Min(1) @Max(100000) int page){return ApiResponse.ok(service.feedbackList(user.id(),"",page));}
    @PostMapping public ApiResponse<Void> create(@AuthenticationPrincipal UserPrincipal user,@Valid @RequestBody Feedback data){limit.consume("feedback",Long.toString(user.id()),3600,10);service.feedback(user.id(),data.category(),data.content(),data.pagePath());return ApiResponse.ok("反馈已提交，可在本页查看处理进展。");}
}
