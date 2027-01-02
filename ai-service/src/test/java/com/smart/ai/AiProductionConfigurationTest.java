package com.smart.ai;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AiProductionConfigurationTest {

    @Test
    void shouldBindProductionInternalToken() throws Exception {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("INTERNAL_SERVICE_TOKEN", "prod-test-token");
        environment.getPropertySources().addLast(new YamlPropertySourceLoader()
                .load("application-prod", new ClassPathResource("application-prod.yml")).get(0));

        assertEquals("prod-test-token", environment.getProperty("security.internal.token"));
    }
}
