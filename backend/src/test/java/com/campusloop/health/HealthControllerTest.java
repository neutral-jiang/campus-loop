package com.campusloop.health;

import com.campusloop.common.api.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class HealthControllerTest {

    @Test
    void reportsUpWhenDatabaseResponds() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate() {
            @Override
            public <T> T queryForObject(String sql, Class<T> requiredType) {
                return requiredType.cast(1);
            }
        };

        ApiResponse<HealthController.HealthStatus> response = new HealthController(provider(jdbcTemplate)).health();

        assertThat(response.code()).isZero();
        assertThat(response.data().status()).isEqualTo("UP");
        assertThat(response.data().database()).isEqualTo("UP");
        assertThat(response.data().time()).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
    }

    @Test
    void reportsDegradedWhenQueryFails() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate() {
            @Override
            public <T> T queryForObject(String sql, Class<T> requiredType) {
                throw new RuntimeException("database down");
            }
        };

        ApiResponse<HealthController.HealthStatus> response = new HealthController(provider(jdbcTemplate)).health();

        assertThat(response.code()).isZero();
        assertThat(response.data().status()).isEqualTo("DEGRADED");
        assertThat(response.data().database()).isEqualTo("DOWN");
    }

    @Test
    void reportsDegradedWithoutJdbcTemplate() {
        ApiResponse<HealthController.HealthStatus> response = new HealthController(provider(null)).health();

        assertThat(response.data().status()).isEqualTo("DEGRADED");
        assertThat(response.data().database()).isEqualTo("DOWN");
    }

    private ObjectProvider<JdbcTemplate> provider(JdbcTemplate jdbcTemplate) {
        return new ObjectProvider<>() {
            @Override
            public JdbcTemplate getObject(Object... args) {
                return jdbcTemplate;
            }

            @Override
            public JdbcTemplate getIfAvailable() {
                return jdbcTemplate;
            }

            @Override
            public JdbcTemplate getIfUnique() {
                return jdbcTemplate;
            }

            @Override
            public JdbcTemplate getObject() {
                return jdbcTemplate;
            }
        };
    }
}
