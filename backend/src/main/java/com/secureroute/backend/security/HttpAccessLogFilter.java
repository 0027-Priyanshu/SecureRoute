package com.secureroute.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class HttpAccessLogFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(HttpAccessLogFilter.class);

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        long startNanos = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            String method = sanitize(request.getMethod());
            String path = sanitize(request.getRequestURI());
            int status = response.getStatus();
            if (status >= 500) {
                log.error("http_request method={} path={} status={} durationMs={}", method, path, status, durationMs);
            } else if (status >= 400) {
                log.warn("http_request method={} path={} status={} durationMs={}", method, path, status, durationMs);
            } else {
                log.info("http_request method={} path={} status={} durationMs={}", method, path, status, durationMs);
            }
        }
    }

    private String sanitize(String value) {
        if (value == null) {
            return "-";
        }
        return value.replace('\r', '_').replace('\n', '_');
    }
}
