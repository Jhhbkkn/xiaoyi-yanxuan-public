package com.xiaoyi.yanxuan.workspace;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** Payload attached to a 409 response. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record WorkspaceConflict(
        String type,
        String clientKey,
        Integer currentRevision,
        Object current,
        List<?> differences) {
}
