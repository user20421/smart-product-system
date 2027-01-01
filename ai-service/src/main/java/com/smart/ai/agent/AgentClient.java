package com.smart.ai.agent;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "agent-service", path = "/api/agent", configuration = AgentApiConfiguration.class)
public interface AgentClient {

    @GetMapping("/health")
    AgentHealth health();

    @PostMapping("/echo")
    AgentEcho echo(@RequestBody AgentEchoRequest request);

    record AgentHealth(String status, String service, String version) {
    }

    record AgentEchoRequest(String message) {
    }

    record AgentEcho(String echo, String source) {
    }
}
