package edu.kuet.classsync.actuator;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureObservability
@TestPropertySource(properties = "app.metrics.prometheus.password=test-prometheus-password")
class ActuatorIT {

    @Autowired MockMvc mvc;
    @Autowired TestAuthHelper auth;

    @Test
    void health_isPublic() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void info_isPublic() throws Exception {
        mvc.perform(get("/actuator/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.app.name").value("ClassSync"))
                .andExpect(jsonPath("$.app.version", not(emptyOrNullString())))
                .andExpect(jsonPath("$.app.version", not(containsString("@project.version@"))));
    }

    @Test
    void prometheus_withoutAuth_returns401() throws Exception {
        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void prometheus_withWrongCredentials_returns401() throws Exception {
        mvc.perform(get("/actuator/prometheus")
                        .with(httpBasic("prometheus", "wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void prometheus_withScraperCredentials_returnsMetrics() throws Exception {
        // Trigger a public request so HTTP request timer & histogram buckets are populated
        mvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk());

        mvc.perform(get("/actuator/prometheus")
                        .with(httpBasic("prometheus", "test-prometheus-password")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("http_server_requests_seconds_count")))
                .andExpect(content().string(containsString("http_server_requests_seconds_bucket")))
                .andExpect(content().string(containsString("jvm_memory_used_bytes")))
                .andExpect(content().string(containsString("process_uptime_seconds")))
                .andExpect(content().string(containsString("classsync_notices_total")))
                .andExpect(content().string(containsString("classsync_assignments_completed_total")))
                .andExpect(content().string(containsString("classsync_chat_messages_total")))
                .andExpect(content().string(containsString("application=\"classsync\"")));
    }

    @Test
    void otherActuatorEndpoints_requireAdmin() throws Exception {
        mvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/actuator/metrics")
                        .header("Authorization", auth.bearer(RoleName.STUDENT)))
                .andExpect(status().isForbidden());

        mvc.perform(get("/actuator/metrics")
                        .header("Authorization", auth.bearer(RoleName.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names").isArray());
    }
}
