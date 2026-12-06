/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.auth.security.abuse;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.viglet.turing.shared.exception.TurErrorTypes;
import com.viglet.turing.system.properties.TurAbuseControlProperty;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * T1424 — a throttled visitor gets a 429 a client can tell from a spent AI budget.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurAnonymousAbuseRateLimitFilterTest {

    @Test
    void theThrottled429IsARateLimitedProblemWithItsWait() throws Exception {
        TurAbuseControlProperty properties = new TurAbuseControlProperty();
        properties.getChat().setRequestsPerMinutePerIp(1);
        properties.getChat().setWindowSeconds(42);
        TurAnonymousAbuseRateLimitFilter filter = new TurAnonymousAbuseRateLimitFilter(properties);

        MockHttpServletResponse first = call(filter);
        MockHttpServletResponse second = call(filter);

        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(second.getStatus()).isEqualTo(429);
        assertThat(second.getHeader("Retry-After")).isEqualTo("42");
        assertThat(second.getContentType()).isEqualTo("application/problem+json");
        JsonNode body = JsonMapper.builder().build().readTree(second.getContentAsString());
        assertThat(body.get("type").asString()).isEqualTo(TurErrorTypes.RATE_LIMITED);
        assertThat(body.get("status").asInt()).isEqualTo(429);
        assertThat(body.get("retryAfter").asInt()).isEqualTo(42);
        assertThat(body.get("detail").asString()).contains("42 seconds");
        assertThat(body.get("error").asString()).isEqualTo("Too Many Requests");
    }

    private static MockHttpServletResponse call(TurAnonymousAbuseRateLimitFilter filter) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/sn/site/chat/conversation");
        request.setRemoteAddr("10.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
