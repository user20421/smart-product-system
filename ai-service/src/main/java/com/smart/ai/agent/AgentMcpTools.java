package com.smart.ai.agent;

import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
public class AgentMcpTools {

    @McpTool(
            description = "Return the supplied message from the Java MCP server",
            generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, openWorldHint = false)
    )
    public AgentClient.AgentEcho agentEcho(
            @McpToolParam(description = "Message returned to the MCP client") String message
    ) {
        return new AgentClient.AgentEcho(message, "java-mcp");
    }
}
