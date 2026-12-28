package com.campusloop.health;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.security.PublicEndpoint;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final ObjectProvider<JdbcTemplate> jdbcTemplateProvider;

    public HealthController(ObjectProvider<JdbcTemplate> jdbcTemplateProvider) {
        this.jdbcTemplateProvider = jdbcTemplateProvider;
    }

    @PublicEndpoint
    @GetMapping("/health")
    public ApiResponse<HealthStatus> health() {
        String database = "DOWN";
        JdbcTemplate jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
        if (jdbcTemplate != null) {
            try {
                Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
                if (result != null && result == 1) {
                    database = "UP";
                }
            } catch (RuntimeException ignored) {
                database = "DOWN";
            }
        }
        String status = "UP".equals(database) ? "UP" : "DEGRADED";
        String now = LocalDateTime.now(ZoneId.of("Asia/Shanghai")).format(TIME_FORMAT);
        return ApiResponse.ok(new HealthStatus(status, "campus-loop-backend", now, database));
    }

    public record HealthStatus(String status, String application, String time, String database) {
    }
}
