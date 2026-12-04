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

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;

import com.viglet.turing.tenant.TurTenantCacheKey;

/**
 * T1404b — a finished deep-dive research, kept for a day so that opening its shared
 * {@code ?research=} link again costs no LLM call. Only a research that ended with
 * {@code done} is kept: a decline, a refusal or a failure is asked again.
 *
 * <p>
 * The key is the tenant, the site, the locale, the question, the step count and the
 * filters, so a research never reaches another tenant or a scope it was not asked in.
 * The entries live in this node's memory, at most {@link #MAX_ENTRIES}, the oldest out
 * first; a reindex does not evict them, which is why they expire. A {@code ttl} of zero
 * turns the cache off.
 * </p>
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Component
public class TurSNResearchCache {

    /** The most researches kept on one node. */
    static final int MAX_ENTRIES = 256;

    private record Entry(List<ServerSentEvent<String>> events, long storedAt) {
    }

    private final long ttlMillis;
    private final UnaryOperator<String> scope;
    private final LongSupplier clock;
    private final Map<String, Entry> entries = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    @Autowired
    public TurSNResearchCache(@Value("${turing.sn.research.cache-ttl:PT24H}") Duration ttl,
            TurTenantCacheKey tenantCacheKey) {
        this(ttl, tenantCacheKey::scoped, System::currentTimeMillis);
    }

    TurSNResearchCache(Duration ttl, UnaryOperator<String> scope, LongSupplier clock) {
        this.ttlMillis = ttl == null || ttl.isNegative() ? 0 : ttl.toMillis();
        this.scope = scope;
        this.clock = clock;
    }

    /** A cache that keeps nothing. */
    static TurSNResearchCache disabled() {
        return new TurSNResearchCache(Duration.ZERO, key -> key, System::currentTimeMillis);
    }

    /**
     * The key of one research, read on the request thread, where the tenant is known.
     * The filters are sorted, so the same scope written in another order is one key.
     */
    public String key(String siteName, String locale, String question, Integer maxSteps,
            Map<String, List<String>> filters) {
        Map<String, List<String>> sorted = new TreeMap<>();
        if (filters != null) {
            filters.forEach((field, values) -> sorted.put(field,
                    values == null ? List.of() : values.stream().sorted().toList()));
        }
        return scope.apply(String.join("\u0001", String.valueOf(siteName), String.valueOf(locale),
                question == null ? "" : question.strip(), String.valueOf(maxSteps), sorted.toString()));
    }

    /** The events of the research under {@code key}, while it is younger than a day. */
    public synchronized Optional<List<ServerSentEvent<String>>> get(String key) {
        if (ttlMillis == 0 || key == null) {
            return Optional.empty();
        }
        Entry entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (clock.getAsLong() - entry.storedAt() >= ttlMillis) {
            entries.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.events());
    }

    /** Keeps {@code events} under {@code key} when they end in {@code done}. */
    public synchronized void put(String key, List<ServerSentEvent<String>> events) {
        if (ttlMillis == 0 || key == null || events.isEmpty()
                || !TurSNDeepDiveService.EVENT_DONE.equals(events.getLast().event())) {
            return;
        }
        entries.put(key, new Entry(List.copyOf(events), clock.getAsLong()));
    }
}
