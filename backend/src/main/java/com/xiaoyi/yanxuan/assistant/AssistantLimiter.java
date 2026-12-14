package com.xiaoyi.yanxuan.assistant;

import com.xiaoyi.yanxuan.common.BusinessException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Per-process concurrency and cooldown. Daily budgets live in the database through AiOperations. */
@Component
public class AssistantLimiter {
    private final Map<Long, Long> lastRequest = new HashMap<>();
    private final Set<Long> active = new HashSet<>();
    private LocalDate day = today();
    private LocalDate today() { return LocalDate.now(ZoneId.of("Asia/Shanghai")); }
    public synchronized void acquire(long user) {
        if (!day.equals(today())) { day = today(); lastRequest.clear(); }
        if (active.contains(user)) reject("小怡正在回答上一条问题，请等待完成。");
        if (active.size() >= 2) reject("小怡当前正在回答其他问题，请稍后再试。");
        if (System.currentTimeMillis() - lastRequest.getOrDefault(user, 0L) < 10000) reject("提问太快了，请间隔 10 秒再试。");
        active.add(user); lastRequest.put(user, System.currentTimeMillis());
    }
    public synchronized void release(long user) { active.remove(user); }
    private void reject(String message) { throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, message); }
}
