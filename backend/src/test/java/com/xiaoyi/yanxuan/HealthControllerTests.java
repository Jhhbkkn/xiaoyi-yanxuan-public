package com.xiaoyi.yanxuan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.xiaoyi.yanxuan.common.HealthController;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

class HealthControllerTests {
    @Test
    @SuppressWarnings("unchecked")
    void databaseFailureReturns503WithoutLeakingConnectionDetails() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.execute(any(ConnectionCallback.class))).thenThrow(new DataAccessResourceFailureException("private connection details"));
        var response = new HealthController(jdbc).health();
        assertEquals(503, response.getStatusCode().value());
        assertEquals("数据库暂时不可用，请稍后重试。", response.getBody().message());
    }
}
