package com.smart.ai.agent;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class AgentMcpTools {

    @Tool(description = "Return the supplied message from the Java MCP server")
    public AgentClient.AgentEcho agentEcho(
            @ToolParam(description = "Message returned to the MCP client") String message
    ) {
        return new AgentClient.AgentEcho(message, "java-mcp");
    }
}
