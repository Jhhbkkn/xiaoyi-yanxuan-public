package com.xiaoyi.yanxuan.assistant;

/** Provider boundary: browser, retrieval and conversation code do not depend on a vendor SDK. */
public interface AiProvider {
    record Completion(String answer, String model, int inputTokens, int outputTokens, boolean truncated) {}
    Completion complete(String instructions, String context);
}
