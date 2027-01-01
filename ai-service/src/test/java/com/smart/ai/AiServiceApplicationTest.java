package com.smart.ai;

import org.junit.jupiter.api.Test;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.nacos.config.import-check.enabled=false",
        "spring.ai.openai.api-key=test-key"
})
class AiServiceApplicationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OpenAiChatModel chatModel;

    @Test
    void contextLoads() {
    }

    @Test
    void nonThinkingModeIsDefault() {
        OpenAiChatOptions options = (OpenAiChatOptions) chatModel.getDefaultOptions();
        assertEquals(false, options.getExtraBody().get("enable_thinking"));
    }

    @Test
    void defaultModelIsQwen4Max() {
        OpenAiChatOptions options = (OpenAiChatOptions) chatModel.getDefaultOptions();
        assertEquals("qwen4-max", options.getModel());
    }

    @Test
    void healthEndpointIsAvailable() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
