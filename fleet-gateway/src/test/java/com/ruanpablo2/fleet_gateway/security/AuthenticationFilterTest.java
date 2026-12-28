package com.ruanpablo2.fleet_gateway.security;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthenticationFilterTest {

    private final JwtUtil jwtUtil = mock(JwtUtil.class);
    private final AuthenticationFilter filter = new AuthenticationFilter(jwtUtil);
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final MockFilterChain chain = new MockFilterChain();

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/auth/login",
            "/ws/quotes/info",
            "/v3/api-docs/swagger-config",
            "/swagger-ui/index.html",
            "/api/v1/quotes/v3/api-docs",
            "/api/v1/vehicles/v3/api-docs"
    })
    void publicRoutes_ShouldPassWithoutClientIdentityHeaders(String uri) throws Exception {
        MockHttpServletRequest request = forgedRequest(uri);
        request.addHeader("Accept", "application/json");

        filter.doFilter(request, response, chain);

        HttpServletRequest forwarded = (HttpServletRequest) chain.getRequest();
        assertNotNull(forwarded);
        assertNull(forwarded.getHeader("X-Broker-Email"));
        assertFalse(forwarded.getHeaders("x-broker-email").hasMoreElements());
        assertEquals(1, Collections.list(forwarded.getHeaderNames()).size());
        assertEquals("application/json", forwarded.getHeader("Accept"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/quotes",
            "/api/v1/quotes/1",
            "/api/v1/quotes/1/v3/api-docs",
            "/api/v1/quotes/v3/api-docs/../../1",
            "/api/v1/documents/quotes/1/download"
    })
    void protectedRoutes_ShouldRequireToken(String uri) throws Exception {
        filter.doFilter(forgedRequest(uri), response, chain);

        assertEquals(401, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void validToken_ShouldOverrideForgedIdentity() throws Exception {
        when(jwtUtil.isValid("token")).thenReturn(true);
        when(jwtUtil.extractBrokerName("token")).thenReturn("Corretora");
        when(jwtUtil.extractCnpj("token")).thenReturn("32.268.697/0001-72");
        when(jwtUtil.extractEmail("token")).thenReturn("dono@example.com");
        MockHttpServletRequest request = forgedRequest("/api/v1/quotes/1");
        request.addHeader("Authorization", "Bearer token");

        filter.doFilter(request, response, chain);

        HttpServletRequest forwarded = (HttpServletRequest) chain.getRequest();
        assertNotNull(forwarded);
        assertEquals("dono@example.com", forwarded.getHeader("X-Broker-Email"));
        assertEquals(Collections.singletonList("dono@example.com"),
                Collections.list(forwarded.getHeaders("X-Broker-Email")));
    }

    private MockHttpServletRequest forgedRequest(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.addHeader("X-Broker-Email", "vitima@example.com");
        return request;
    }
}
