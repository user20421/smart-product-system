package com.smart.ai.inspection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@EnabledIfEnvironmentVariable(named = "AGENT_SMOKE_ENABLED", matches = "true")
@SpringBootTest(properties = {
        "spring.cloud.nacos.discovery.enabled=true",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.nacos.config.import-check.enabled=false",
        "spring.ai.openai.api-key=test-key"
})
class AgentInspectionClientIntegrationTest {

    @Autowired
    private AgentInspectionClient agentInspectionClient;

    @Test
    void shouldRunAndReadLatestInspection() {
        InspectionReport report = agentInspectionClient.run(1L);
        InspectionReport latest = agentInspectionClient.latest(1L);

        assertNotNull(report.status());
        assertEquals(1L, report.requestedBy());
        assertEquals(3, report.sources().size());
        assertEquals(report.generatedAt(), latest.generatedAt());
    }
}
