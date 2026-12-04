/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.answer.deepdive;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.http.codec.ServerSentEvent;

/**
 * T1404b — a finished research is kept for a day, per tenant and scope; anything that did
 * not finish is asked again.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNResearchCacheTest {

    private static final long DAY = Duration.ofDays(1).toMillis();

    private final AtomicLong now = new AtomicLong(1_000);
    private final TurSNResearchCache cache = new TurSNResearchCache(Duration.ofDays(1), key -> "t1::" + key,
            now::get);

    private static ServerSentEvent<String> event(String name) {
        return ServerSentEvent.<String>builder("{}").event(name).build();
    }

    private static final List<ServerSentEvent<String>> DONE = List.of(event("plan"), event("done"));

    @Test
    void aFinishedResearchIsServedForADayThenAskedAgain() {
        String key = cache.key("site", "pt_BR", "saúde?", null, Map.of());
        cache.put(key, DONE);

        now.addAndGet(DAY - 1);
        assertThat(cache.get(key)).contains(DONE);
        now.addAndGet(1);
        assertThat(cache.get(key)).isEmpty();
    }

    @Test
    void aDeclineOrAFailureIsNotKept() {
        String key = cache.key("site", "pt_BR", "saúde?", null, Map.of());
        cache.put(key, List.of(event("declined"), event("error")));
        assertThat(cache.get(key)).isEmpty();
    }

    @Test
    void theScopeTheTenantAndTheStepsAreInTheKeyAndFilterOrderIsNot() {
        String key = cache.key("site", "pt_BR", "saúde?", 5,
                Map.of("site_key", List.of("b", "a"), "type", List.of("event")));
        assertThat(key).startsWith("t1::")
                .isEqualTo(cache.key("site", "pt_BR", " saúde? ", 5,
                        Map.of("type", List.of("event"), "site_key", List.of("a", "b"))))
                .isNotEqualTo(cache.key("site", "pt_BR", "saúde?", 5, Map.of("site_key", List.of("a"))))
                .isNotEqualTo(cache.key("site", "pt_BR", "saúde?", 3,
                        Map.of("site_key", List.of("a", "b"), "type", List.of("event"))))
                .isNotEqualTo(cache.key("site", "en_US", "saúde?", 5,
                        Map.of("site_key", List.of("a", "b"), "type", List.of("event"))));
    }

    @Test
    void aZeroTtlKeepsNothing() {
        TurSNResearchCache off = new TurSNResearchCache(Duration.ZERO, key -> key, now::get);
        String key = off.key("site", "pt_BR", "saúde?", null, null);
        off.put(key, DONE);
        assertThat(off.get(key)).isEmpty();
    }
}
