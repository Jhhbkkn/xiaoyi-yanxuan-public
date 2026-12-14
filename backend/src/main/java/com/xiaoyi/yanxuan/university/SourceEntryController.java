package com.xiaoyi.yanxuan.university;

import com.fasterxml.jackson.databind.JsonNode;
import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.common.BusinessException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/universities/source-records")
public class SourceEntryController {
    private final SourceEntryService service;
    public SourceEntryController(SourceEntryService service) { this.service = service; }

    public record AssessmentRequest(@NotNull @Size(min = 1, max = 50) List<@NotBlank @Size(max = 64) String> recordIds,
                                    @Min(2000) @Max(2099) Integer targetYear, @NotNull JsonNode study,
                                    @Size(max = 20) Map<String,@NotNull @Size(max = 20) Set<@NotNull @Min(2000) @Max(2099) Integer>> confirmedYears,
                                    boolean summaryOnly) {}
    public record Coverage(List<Integer> recordedAdmissionYears, List<Integer> recordedPlanYears, List<Integer> missingAdmissionYears) {}
    public record EntrySummary(SourceEntryService.Identity identity, Coverage history) {}
    public record AssessedContext(List<?> entries, Map<String, JsonNode> schoolMaterials,
                                  Map<String, SelectionAssessment.Result> assessments) {}

    @PostMapping("/selection-assessment")
    public ApiResponse<AssessedContext> assess(@Valid @RequestBody AssessmentRequest request) {
        if (!request.study().isObject() || request.study().size() > 7 || request.study().toString().length() > 2000)
            throw new BusinessException(HttpStatus.BAD_REQUEST, "模考信息格式无效。");
        var context = request.summaryOnly() ? null : service.context(request.recordIds(), null, null, request.targetYear());
        var entries = context == null ? service.selectionEntries(request.recordIds(), request.targetYear()) : context.entries();
        var confirmed = request.confirmedYears() == null ? Map.<String,Set<Integer>>of() : request.confirmedYears();
        var assessments = new java.util.LinkedHashMap<String, SelectionAssessment.Result>();
        for (var entry : entries) {
            String id = entry.identity().recordId();
            assessments.put(id, SelectionAssessment.evaluate(entry, request.study(), request.targetYear(), confirmed.getOrDefault(id, Set.of())));
        }
        List<?> responseEntries = context == null ? entries.stream().map(entry -> new EntrySummary(entry.identity(),
                new Coverage(entry.history().recordedAdmissionYears(), entry.history().recordedPlanYears(), entry.history().missingAdmissionYears()))).toList() : entries;
        return ApiResponse.ok(new AssessedContext(responseEntries, context == null ? Map.of() : context.schoolMaterials(), assessments));
    }

    @GetMapping("/availability")
    public ApiResponse<SourceEntryService.Availability> availability() { return ApiResponse.ok(service.availability()); }

    @GetMapping("/entries")
    public ApiResponse<SourceEntryService.SearchResult> entries(
            @RequestParam(required = false) String school, @RequestParam(required = false) String college,
            @RequestParam(required = false) String campus, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String province, @RequestParam(required = false) String subject,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Integer dataYear, @RequestParam(required = false) Integer planYear,
            @RequestParam(required = false) Integer targetYear) {
        return ApiResponse.ok(service.search(school, college, campus, keyword, province, subject, page, size, dataYear, planYear, targetYear));
    }

    @GetMapping("/entries/{recordId}")
    public ApiResponse<SourceEntryService.Context> entry(@PathVariable String recordId,
            @RequestParam(required = false) Integer dataYear, @RequestParam(required = false) Integer planYear,
            @RequestParam(required = false) Integer targetYear) {
        return ApiResponse.ok(service.context(List.of(recordId), dataYear, planYear, targetYear));
    }

    @GetMapping("/entry-context")
    public ApiResponse<SourceEntryService.Context> context(@RequestParam List<String> recordIds,
            @RequestParam(required = false) Integer dataYear, @RequestParam(required = false) Integer planYear,
            @RequestParam(required = false) Integer targetYear) {
        return ApiResponse.ok(service.context(recordIds, dataYear, planYear, targetYear));
    }
}
