package com.smart.common.web.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.common.security.InternalServiceSecurity;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InternalApiSecurityFilterTest {

    private final InternalApiSecurityFilter filter = new InternalApiSecurityFilter(
            "test-token",
            new ObjectMapper().findAndRegisterModules()
    );

    @Test
    void shouldRejectRequestWithoutInternalToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/internal/products/skus/1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertNull(chain.getRequest());
        assertTrue(response.getContentAsString().contains("INTERNAL_UNAUTHORIZED"));
    }

    @Test
    void shouldAllowRequestWithValidInternalToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/internal/products/skus/1");
        request.addHeader(InternalServiceSecurity.TOKEN_HEADER, "test-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest());
    }
}
