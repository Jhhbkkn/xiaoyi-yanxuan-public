package com.xiaoyi.yanxuan.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record AssistantRequest(
        @NotBlank @Pattern(regexp = "comparison|selection") String scope,
        @Min(1) @Max(4) int step,
        @NotBlank @Size(max = 500) String question,
        @NotNull @Size(max = 4) List<@NotNull @Valid EntryRef> records,
        @Min(2000) @Max(2099) Integer targetYear,
        @NotNull JsonNode study,
        @NotNull @Size(max = 6) List<@NotNull @Valid HistoryTurn> history,
        @Min(0) @Max(10000) Integer candidateCount,
        @Size(max = 4) Map<String,@NotNull @Size(max = 20) Set<@NotNull @Min(2000) @Max(2099) Integer>> confirmedYears) {
    public record EntryRef(@NotBlank @Size(max = 64) String recordId,
                           @NotBlank @Size(max = 100) String school,
                           @NotBlank @Size(max = 200) String college,
                           @NotNull @Size(max = 100) String campus,
                           @Min(2000) @Max(2099) Integer dataYear,
                           @Min(2000) @Max(2099) Integer planYear) {}
    public record HistoryTurn(@NotBlank @Size(max = 500) String question,
                              @NotBlank @Size(max = 2000) String answer,
                              @Size(max = 500) String context) {}
}
