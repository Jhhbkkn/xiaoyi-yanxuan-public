package com.xiaoyi.yanxuan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class SourcePrecisionMigrationTests {
    @Test
    void restoresTranscribedPrecisionWithoutCalculatingAnnotatedOrSharedValues() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:precision_"+UUID.randomUUID()+";MODE=MySQL", "sa", "")) {
            JdbcTemplate jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
            jdbc.execute("CREATE TABLE source_major_field(record_key VARCHAR(64) PRIMARY KEY,raw_value TEXT,numeric_value DECIMAL(18,4),shared_key VARCHAR(100))");
            jdbc.update("INSERT INTO source_major_field VALUES('A','1.272727273',1.2727,NULL),('B','含调剂 3',3,NULL),('C','9.123456789',9.1235,'SHARED')");
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V9__source_numeric_precision.sql")).populate(connection);
            assertEquals(0, new BigDecimal("1.272727273").compareTo(jdbc.queryForObject("SELECT numeric_value FROM source_major_field WHERE record_key='A'", BigDecimal.class)));
            assertEquals(0, new BigDecimal("3").compareTo(jdbc.queryForObject("SELECT numeric_value FROM source_major_field WHERE record_key='B'", BigDecimal.class)));
            assertEquals(0, new BigDecimal("9.1235").compareTo(jdbc.queryForObject("SELECT numeric_value FROM source_major_field WHERE record_key='C'", BigDecimal.class)));
            assertEquals("1.272727273",jdbc.queryForObject("SELECT raw_value FROM source_major_field WHERE record_key='A'",String.class));
        }
    }
}
