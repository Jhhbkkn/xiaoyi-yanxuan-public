package com.xiaoyi.yanxuan.assistant;

import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private final AssistantService service;
    public AssistantController(AssistantService service) { this.service = service; }
    @GetMapping("/status")
    public ApiResponse<AssistantService.Status> status() { return ApiResponse.ok(service.status()); }
    @PostMapping("/chat")
    public ApiResponse<AssistantService.Reply> chat(@AuthenticationPrincipal UserPrincipal user, @Valid @RequestBody AssistantRequest request) {
        return ApiResponse.ok(service.chat(user.id(), request));
    }
}
