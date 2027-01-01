package com.smart.ai.agent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AgentMcpToolsTest {

    private final AgentMcpTools tools = new AgentMcpTools();

    @Test
    void shouldEchoMessageFromJava() {
        AgentClient.AgentEcho result = tools.agentEcho("hello-mcp");

        assertEquals("hello-mcp", result.echo());
        assertEquals("java-mcp", result.source());
    }
}
