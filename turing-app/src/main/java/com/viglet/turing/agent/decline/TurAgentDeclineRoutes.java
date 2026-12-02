/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.agent.decline;

import java.net.URI;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * T1393 — what an agent answers when it declines a question for lack of grounded
 * content: an operator's own refusal text, and routes that send an out-of-scope
 * topic (tuition, admissions) to an official link.
 *
 * <p>Stored as the agent's {@code declineRoutesJson}:
 * <pre>{@code
 * {
 *   "message": {"default": "...", "pt": "..."},
 *   "routes": [
 *     {"keywords": ["mensalidade", "preço"], "url": "https://...", "message": {"pt": "..."}}
 *   ]
 * }
 * }</pre>
 * A message is keyed by language ({@code pt}, {@code en}) or {@code default}.
 *
 * <p>Matching is a keyword match on the question, without an LLM, so a route can
 * never be talked into: it replaces only the decline's words, never the decision
 * to decline. Nothing configured means the canonical refusal, as before.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public record TurAgentDeclineRoutes(Map<String, String> message, List<Route> routes) {

    /** One topic the site does not cover and where it is answered instead. */
    public record Route(List<String> keywords, String url, Map<String, String> message) {
    }

    /** The routes of an agent that has none: the canonical refusal answers. */
    public static final TurAgentDeclineRoutes NONE = new TurAgentDeclineRoutes(Map.of(), List.of());

    /** The key of a message that answers in every language without one of its own. */
    public static final String DEFAULT_KEY = "default";

    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

    /** The lead a route without a message of its own answers with, before its link. */
    private static final Map<String, String> ROUTE_LEAD = Map.of(
            "en", "That is answered on the official page:",
            "pt", "Essa informação está na página oficial:",
            "es", "Esa información está en la página oficial:",
            "ca", "Aquesta informació és a la pàgina oficial:");

    public TurAgentDeclineRoutes {
        message = message == null ? Map.of() : message;
        routes = routes == null ? List.of() : routes;
    }

    /**
     * The routes stored on an agent; {@link #NONE} when there are none or the JSON
     * cannot be read, so a bad value never breaks a chat.
     */
    public static TurAgentDeclineRoutes parse(String json) {
        if (StringUtils.isBlank(json)) {
            return NONE;
        }
        try {
            TurAgentDeclineRoutes routes = JSON.readValue(json, TurAgentDeclineRoutes.class);
            return routes == null ? NONE : routes;
        } catch (JacksonException e) {
            return NONE;
        }
    }

    /**
     * Refuses routes an operator is about to save that would not work: JSON that
     * does not read, a route with no keyword, or a link that is not an absolute
     * http(s) address.
     *
     * @throws IllegalArgumentException naming what is wrong
     */
    public static void validate(String json) {
        if (StringUtils.isBlank(json)) {
            return;
        }
        TurAgentDeclineRoutes routes;
        try {
            routes = JSON.readValue(json, TurAgentDeclineRoutes.class);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Decline routes are not valid JSON.");
        }
        if (routes == null) {
            return;
        }
        for (int i = 0; i < routes.routes().size(); i++) {
            Route route = routes.routes().get(i);
            if (route == null || keywords(route).isEmpty()) {
                throw new IllegalArgumentException("Decline route " + (i + 1) + " has no keyword.");
            }
            if (!isWebAddress(route.url())) {
                throw new IllegalArgumentException(
                        "Decline route " + (i + 1) + " needs an http or https link.");
            }
        }
    }

    /** True when nothing would change the canonical refusal. */
    public boolean isEmpty() {
        return routes.isEmpty() && message.values().stream().allMatch(StringUtils::isBlank);
    }

    /**
     * The decline for this question: the first route whose keyword the question
     * holds, with its message and link; else the agent's own refusal text; else
     * empty, and the caller answers the canonical refusal.
     */
    public Optional<String> decline(String question, Locale locale) {
        String folded = " " + fold(question) + " ";
        for (Route route : routes) {
            if (route == null || !isWebAddress(route.url())) {
                continue;
            }
            boolean matches = keywords(route).stream()
                    .anyMatch(keyword -> folded.contains(" " + keyword + " "));
            if (matches) {
                String lead = localized(route.message(), locale)
                        .orElseGet(() -> localized(ROUTE_LEAD, locale).orElse(ROUTE_LEAD.get("en")));
                String url = route.url().trim();
                return Optional.of(lead + "\n\n[" + url + "](" + url + ")");
            }
        }
        return localized(message, locale);
    }

    private static List<String> keywords(Route route) {
        if (route.keywords() == null) {
            return List.of();
        }
        List<String> folded = new ArrayList<>();
        for (String keyword : route.keywords()) {
            String f = fold(keyword);
            if (!f.isEmpty()) {
                folded.add(f);
            }
        }
        return folded;
    }

    /** Lower case, without accents, words joined by one space: "Preço!" is "preco". */
    static String fold(String text) {
        if (text == null) {
            return "";
        }
        String bare = MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
        return String.join(" ", Arrays.stream(NON_WORD.split(bare.toLowerCase(Locale.ROOT)))
                .filter(word -> !word.isEmpty())
                .toList());
    }

    static boolean isWebAddress(String url) {
        if (StringUtils.isBlank(url)) {
            return false;
        }
        try {
            URI uri = new URI(url.trim());
            String scheme = uri.getScheme();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && StringUtils.isNotBlank(uri.getHost());
        } catch (java.net.URISyntaxException e) {
            return false;
        }
    }

    private static Optional<String> localized(Map<String, String> byLanguage, Locale locale) {
        if (byLanguage == null || byLanguage.isEmpty()) {
            return Optional.empty();
        }
        String language = locale == null ? "" : locale.getLanguage().toLowerCase(Locale.ROOT);
        for (String key : List.of(language, DEFAULT_KEY, "en")) {
            String text = byLanguage.get(key);
            if (StringUtils.isNotBlank(text)) {
                return Optional.of(text.trim());
            }
        }
        return byLanguage.values().stream().filter(StringUtils::isNotBlank).map(String::trim).findFirst();
    }
}
