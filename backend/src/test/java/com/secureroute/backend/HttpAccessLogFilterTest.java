package com.secureroute.backend;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.secureroute.backend.security.HttpAccessLogFilter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpAccessLogFilterTest {

    @Test
    void logsMethodPathStatusAndLatencyWithoutSecretsOrQueryStrings() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(HttpAccessLogFilter.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            HttpAccessLogFilter filter = new HttpAccessLogFilter();
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setQueryString("secret=should-not-appear");
            req.addHeader("Authorization", "Bearer super-secret-jwt-token");
            MockHttpServletResponse res = new MockHttpServletResponse();
            res.setStatus(200);

            FilterChain chain = (request, response) -> {};
            filter.doFilter(req, res, chain);

            assertEquals(1, appender.list.size());
            String message = appender.list.get(0).getFormattedMessage();
            assertTrue(message.contains("method=POST"));
            assertTrue(message.contains("path=/api/auth/login"));
            assertTrue(message.contains("status=200"));
            assertTrue(message.contains("durationMs="));
            assertFalse(message.contains("super-secret-jwt-token"));
            assertFalse(message.contains("should-not-appear"));
        } finally {
            logger.detachAppender(appender);
        }
    }
}
