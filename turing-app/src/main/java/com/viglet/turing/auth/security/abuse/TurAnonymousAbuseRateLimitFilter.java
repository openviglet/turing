/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.auth.security.abuse;

import java.io.IOException;
import java.util.regex.Pattern;

import org.jetbrains.annotations.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import com.viglet.turing.shared.exception.TurErrorTypes;
import com.viglet.turing.system.properties.TurAbuseControlProperty;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * T641 / §XXXVII.3 — per-IP / per-session request throttle for the anonymous
 * public chat + search surface. The public SN endpoints are {@code permitAll}
 * by design and the shipped nginx config provided no {@code limit_req}, so a
 * loop of {@code POST /api/sn/{site}/chat/conversation} (each turn = embedding
 * + retrieval + completion) could drive unbounded LLM spend. This in-process
 * fixed-window limiter is the app-layer backstop that does not depend on a
 * correctly-configured reverse proxy.
 *
 * <p>Only the anonymous cost/abuse-sensitive paths are throttled; everything
 * else passes straight through. Over the limit → HTTP 429 with a
 * {@code Retry-After} header. Enabled by default, tunable via
 * {@code turing.abuse.chat.*}.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.4
 */
@Slf4j
@Component
public class TurAnonymousAbuseRateLimitFilter extends OncePerRequestFilter {

    /**
     * The anonymous, <b>LLM-cost-bearing</b> SN endpoints: RAG chat, the answer
     * stream, the catalog copilot and the persona content-fit call. Cheap
     * high-frequency reads (autocomplete {@code /ac}, {@code /search},
     * {@code /query}) are deliberately NOT limited here — throttling per-keystroke
     * autocomplete would break normal search UX; they are shed at the
     * reverse-proxy layer with a looser zone instead. This filter is the app-layer
     * backstop for the unbounded-spend chat surface (§XXXVII.3). Admin/console
     * paths never match a site name so are never hit.
     *
     * <p>T966 / §LXXV — {@code answer} and {@code copilot} were missing. Both are
     * anonymous and both spend a completion per call; {@code copilot} was left to
     * "nginx rate limiting on the demo host", which is precisely the dependency on
     * a correctly-configured proxy this filter exists to remove, and
     * {@code answer} was documented as covered here while it was not.
     * {@code TurLlmCostSurfaceCoverageTest} now fails when a public SN path is
     * declared LLM-cost and missing from this pattern.
     */
    private static final Pattern RATE_LIMITED_PATH = Pattern.compile(
            "^/api/sn/[^/]+/(?:chat|answer|copilot|nl-filters|research)(?:/.*)?$"
                    + "|^/api/sn/[^/]+/persona/[^/]+/content-fit$");

    /** T1425 — the body bytes read for its conversation; a longer body passes on whole, unparsed. */
    static final int BODY_PEEK_BYTES = 64 * 1024;
    private static final String CONVERSATION_ID = "conversationId";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final TurAbuseControlProperty properties;
    private final TurFixedWindowRateLimiter ipLimiter;
    private final TurFixedWindowRateLimiter sessionLimiter;
    private final int retryAfterSeconds;

    public TurAnonymousAbuseRateLimitFilter(TurAbuseControlProperty properties) {
        this.properties = properties;
        TurAbuseControlProperty.Chat chat = properties.getChat();
        long windowMillis = Math.max(1, chat.getWindowSeconds()) * 1000L;
        this.retryAfterSeconds = Math.max(1, chat.getWindowSeconds());
        this.ipLimiter = new TurFixedWindowRateLimiter(chat.getRequestsPerMinutePerIp(), windowMillis);
        this.sessionLimiter = new TurFixedWindowRateLimiter(chat.getRequestsPerMinutePerSession(), windowMillis);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NotNull HttpServletResponse response,
            @NotNull FilterChain filterChain) throws ServletException, IOException {
        if (!properties.getChat().isRateLimitEnabled() || !isRateLimited(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        HttpServletRequest forwarded = request;
        String conversationId = request.getParameter(CONVERSATION_ID);
        if (!StringUtils.hasText(conversationId) && isJson(request)) {
            TurReplayableBodyRequest replayable = TurReplayableBodyRequest.of(request, BODY_PEEK_BYTES);
            forwarded = replayable;
            conversationId = conversationId(replayable.completeBody());
        }

        String ip = clientIp(request);
        String session = sessionKey(conversationId, request);
        boolean ipOk = ipLimiter.tryAcquire(ip);
        // T1425 — no conversation and no session: the dimension is skipped, never one
        // bucket every anonymous visitor of the site shares.
        boolean sessionOk = session == null || sessionLimiter.tryAcquire(session);

        if (ipOk && sessionOk) {
            filterChain.doFilter(forwarded, response);
            return;
        }

        log.warn("[AbuseControl] Rate limit exceeded for {} (ip={}, session={})",
                request.getRequestURI(), ip, session);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write(problem(retryAfterSeconds));
    }

    /**
     * T1424 — the 429 body as RFC 7807 problem details with its own type, so a
     * client tells "wait a few seconds" from a spent AI budget
     * ({@code quota-exhausted}), which answers 429 as well. {@code error} is kept
     * for clients that read the earlier body.
     *
     * @since 2026.3.8
     */
    static String problem(int retryAfterSeconds) {
        return "{\"type\":\"" + TurErrorTypes.RATE_LIMITED + "\",\"title\":\"Too Many Requests\",\"status\":429,"
                + "\"detail\":\"Too many requests in a short time. Try again in " + retryAfterSeconds
                + " seconds.\",\"retryAfter\":" + retryAfterSeconds + ",\"error\":\"Too Many Requests\"}";
    }

    private boolean isRateLimited(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        return limits(uri);
    }

    /**
     * T966 / §LXXV — whether {@code uri} is throttled. Exposed so the coverage
     * test can assert the pattern against the security config's declared LLM-cost
     * surface rather than against a second copy of the same list.
     *
     * @since 2026.3.4
     */
    public static boolean limits(String uri) {
        return RATE_LIMITED_PATH.matcher(uri).find();
    }

    /**
     * Best-effort client IP. Trusts the left-most {@code X-Forwarded-For} hop /
     * {@code X-Real-IP} when present (the reverse proxy sets them), else the
     * socket address. Header spoofing only lets an attacker throttle themselves
     * more aggressively across the two dimensions; the session limiter is the
     * spoof-resistant companion.
     */
    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    /**
     * Session dimension: the conversation the request carries, else the HTTP
     * session id; {@code null} when it has neither, so the dimension is skipped.
     */
    private static String sessionKey(String conversationId, HttpServletRequest request) {
        if (StringUtils.hasText(conversationId)) {
            return "conv:" + conversationId.trim();
        }
        var session = request.getSession(false);
        return session != null ? "sess:" + session.getId() : null;
    }

    private static boolean isJson(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType == null) {
            return false;
        }
        try {
            return MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(contentType));
        } catch (InvalidMediaTypeException e) {
            return false;
        }
    }

    /**
     * T1425 — the top-level {@code conversationId} of a JSON body, as the SDKs and
     * the WordPress plugin send it; {@code null} for a body that did not fit the
     * peek, is not JSON or carries none.
     */
    static String conversationId(byte[] body) {
        if (body == null || body.length == 0) {
            return null;
        }
        try {
            JsonNode node = JSON.readTree(body).get(CONVERSATION_ID);
            return node != null && node.isString() && StringUtils.hasText(node.asString()) ? node.asString() : null;
        } catch (JacksonException e) {
            return null;
        }
    }
}
