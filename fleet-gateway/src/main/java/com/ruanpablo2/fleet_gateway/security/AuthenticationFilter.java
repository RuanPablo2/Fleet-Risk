package com.ruanpablo2.fleet_gateway.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class AuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;

    private static final List<String> OPEN_ENDPOINTS = List.of(
            "/api/v1/auth",
            "/ws",
            "/v3/api-docs",
            "/swagger-ui",
            "/swagger-resources",
            "/webjars"
    );

    private static final Set<String> SERVICE_API_DOCS = Set.of(
            "/api/v1/quotes/v3/api-docs",
            "/api/v1/vehicles/v3/api-docs"
    );

    private static final Set<String> IDENTITY_HEADERS = Set.of(
            "x-broker-name",
            "x-broker-cnpj",
            "x-broker-email"
    );

    public AuthenticationFilter(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String uri = request.getRequestURI();

        boolean isPublicRoute = OPEN_ENDPOINTS.stream().anyMatch(uri::startsWith) || SERVICE_API_DOCS.contains(uri);

        if (isPublicRoute) {
            filterChain.doFilter(withoutIdentityHeaders(request), response);
            return;
        }

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Access Denied: Missing token or invalid format");
            return;
        }

        String token = authHeader.substring(7);

        if (!jwtUtil.isValid(token)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Access Denied: Invalid or expired token");
            return;
        }

        String rawBrokerName = jwtUtil.extractBrokerName(token);
        String cnpj = jwtUtil.extractCnpj(token);
        String email = jwtUtil.extractEmail(token);

        String safeBrokerName = URLEncoder.encode(rawBrokerName, StandardCharsets.UTF_8);

        System.out.println("🔐 [GATEWAY] Token validated! Forwarding broker's request: " + rawBrokerName);

        HttpServletRequestWrapper mutatedRequest = new HttpServletRequestWrapper(request) {
            @Override
            public String getHeader(String name) {
                if ("X-Broker-Name".equalsIgnoreCase(name)) return safeBrokerName;
                if ("X-Broker-Cnpj".equalsIgnoreCase(name)) return cnpj;
                if ("X-Broker-Email".equalsIgnoreCase(name)) return email;
                return super.getHeader(name);
            }

            @Override
            public Enumeration<String> getHeaders(String name) {
                if ("X-Broker-Name".equalsIgnoreCase(name)) return Collections.enumeration(List.of(safeBrokerName));
                if ("X-Broker-Cnpj".equalsIgnoreCase(name)) return Collections.enumeration(List.of(cnpj));
                if ("X-Broker-Email".equalsIgnoreCase(name)) return Collections.enumeration(List.of(email));
                return super.getHeaders(name);
            }

            @Override
            public Enumeration<String> getHeaderNames() {
                List<String> names = Collections.list(super.getHeaderNames());
                names.add("X-Broker-Name");
                names.add("X-Broker-Cnpj");
                names.add("X-Broker-Email");
                return Collections.enumeration(names);
            }
        };

        filterChain.doFilter(mutatedRequest, response);
    }

    private static boolean isIdentityHeader(String name) {
        return name != null && IDENTITY_HEADERS.contains(name.toLowerCase(Locale.ROOT));
    }

    private static HttpServletRequest withoutIdentityHeaders(HttpServletRequest request) {
        return new HttpServletRequestWrapper(request) {
            @Override
            public String getHeader(String name) {
                return isIdentityHeader(name) ? null : super.getHeader(name);
            }

            @Override
            public Enumeration<String> getHeaders(String name) {
                return isIdentityHeader(name) ? Collections.emptyEnumeration() : super.getHeaders(name);
            }

            @Override
            public Enumeration<String> getHeaderNames() {
                return Collections.enumeration(Collections.list(super.getHeaderNames()).stream()
                        .filter(name -> !isIdentityHeader(name))
                        .toList());
            }
        };
    }
}