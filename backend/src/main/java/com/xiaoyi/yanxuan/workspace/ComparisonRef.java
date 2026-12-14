package com.xiaoyi.yanxuan.workspace;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Objects;

/** One concrete major reference. The array position is the user's order and is never re-sorted. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ComparisonRef(
        String school,
        String college,
        String campus,
        String majorId,
        Integer dataYear,
        Integer planYear) {

    public String normalizedCampus() {
        return campus == null ? "" : campus;
    }

    /** Uniqueness key: school + college + campus + major record id. Years are deliberately excluded. */
    public String identityKey() {
        return String.join("\u0000",
                Objects.toString(school, ""),
                Objects.toString(college, ""),
                normalizedCampus(),
                Objects.toString(majorId, ""));
    }
}
