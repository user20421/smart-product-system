package com.smart.ai.agent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(named = "AGENT_SMOKE_ENABLED", matches = "true")
@SpringBootTest(properties = {
        "spring.cloud.nacos.discovery.enabled=true",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.nacos.config.import-check.enabled=false",
        "spring.ai.openai.api-key=test-key"
})
class AgentClientIntegrationTest {

    @Autowired
    private AgentClient agentClient;

    @Test
    void shouldCallPythonAgentThroughNacos() {
        AgentClient.AgentHealth health = agentClient.health();
        AgentClient.AgentEcho echo = agentClient.echo(new AgentClient.AgentEchoRequest("java-nacos-smoke"));

        assertEquals("UP", health.status());
        assertEquals("agent-service", health.service());
        assertEquals("java-nacos-smoke", echo.echo());
        assertEquals("agent-service", echo.source());
    }
}
