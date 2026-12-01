/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package com.viglet.turing.sn.insights;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.metric.TurSNSearchOrigin;
import com.viglet.turing.sn.persistence.repository.metric.TurSNSiteMetricAccessRepository;
import com.viglet.turing.sn.api.TurSNSiteMetricAccessTerm;
import com.viglet.turing.sn.persistence.repository.metric.TurSNSiteMetricTerms;

/**
 * What visitors searched for and did not find (T1119): the zero-result queries
 * and the content gaps, read from the search-access log. The one implementation
 * both the REST metrics and the MCP analytics tools call, so the two surfaces
 * cannot disagree.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.6
 */
@Service
public class TurSNSearchInsightsService {

    public static final int DEFAULT_ROWS = 10;
    public static final int MAX_ROWS = 50;
    /** A query is a content gap when its average result count is below this. */
    public static final double LOW_COVERAGE_THRESHOLD = 3.0;
    /** How wide to scan the popular queries when filtering for low coverage. */
    private static final int GAP_SCAN_MULTIPLIER = 5;

    private final TurSNSiteMetricAccessRepository metricAccessRepository;
    private Clock clock = Clock.systemUTC();

    @Value("${turing.search.metrics.enabled:false}")
    private boolean metricsEnabled;

    void setClockForTest(Clock clock) {
        this.clock = clock;
    }

    public TurSNSearchInsightsService(TurSNSiteMetricAccessRepository metricAccessRepository) {
        this.metricAccessRepository = metricAccessRepository;
    }

    /** One term of a report: how often it was searched, what it found, when last. */
    public record Term(String term, long searches, long avgResults, Instant lastSeen) {

        static Term of(TurSNSiteMetricAccessTerm term) {
            return new Term(term.getTerm(), term.getTotal(), (long) term.getNumFound(), term.getAcessDate());
        }
    }

    /** The window a report covers; {@code from} is {@code null} for all time. */
    public record Window(Instant from, Instant to) {
    }

    /**
     * A report as the REST metrics answer it: the window it covers, its terms,
     * and (T1149) whether search metrics are recorded at all, so an empty report
     * of a site that logs nothing does not read as a quiet site.
     */
    public record Report(Instant from, Instant to, List<Term> terms, boolean metricsEnabled) {

        public static Report of(Window window, List<Term> terms, boolean metricsEnabled) {
            return new Report(window.from(), window.to(), terms, metricsEnabled);
        }
    }

    /** Whether searches are logged ({@code turing.search.metrics.enabled}), T1149. */
    public boolean metricsEnabled() {
        return metricsEnabled;
    }

    /**
     * Resolves a report window: explicit instants win, then the {@code period}
     * shorthand ({@code today}, {@code this-week}, {@code this-month},
     * {@code all-time}); nothing at all is all time, up to now.
     *
     * @throws IllegalArgumentException for an unknown period or {@code from} after {@code to}
     */
    public Window window(String period, Instant from, Instant to) {
        Instant now = clock.instant();
        Instant end = to != null ? to : now;
        Instant start = from != null ? from : periodStart(period, now);
        if (start != null && start.isAfter(end)) {
            throw new IllegalArgumentException("'from' must not be after 'to'");
        }
        return new Window(start, end);
    }

    private static Instant periodStart(String period, Instant now) {
        if (period == null || period.isBlank()) {
            return null;
        }
        return switch (period.toLowerCase()) {
            case "all-time" -> null;
            case "today" -> now.minus(1, ChronoUnit.DAYS);
            case "this-week", "week" -> now.minus(7, ChronoUnit.DAYS);
            case "this-month", "month" -> now.minus(30, ChronoUnit.DAYS);
            default -> throw new IllegalArgumentException("Unknown period '" + period
                    + "': use today, this-week, this-month or all-time");
        };
    }

    /** Queries that returned nothing every time they ran, most searched first. */
    @Transactional(readOnly = true)
    public List<Term> failedSearches(TurSNSite site, Window window, Integer rows) {
        return failedSearches(site, window, rows, null);
    }

    /**
     * T1388 — {@link #failedSearches(TurSNSite, Window, Integer)} for the searches of
     * one origin ({@code 404}), or for all of them when {@code origin} is
     * {@code null}. An origin that is not a valid tag matches nothing.
     */
    @Transactional(readOnly = true)
    public List<Term> failedSearches(TurSNSite site, Window window, Integer rows, String origin) {
        PageRequest page = PageRequest.of(0, clamp(rows));
        if (origin != null) {
            return ofOrigin(site, origin, tag -> metricAccessRepository.zeroResultTermsBetweenDatesOfOrigin(site,
                    start(window), window.to(), tag, partitionKey().orElse(null), page));
        }
        // T1133 — a key bound to a partition of a shared site reads its partition's searches.
        List<TurSNSiteMetricAccessTerm> terms = partitionKey()
                .map(partition -> metricAccessRepository.zeroResultTermsBetweenDatesInPartition(site,
                        start(window), window.to(), partition, page))
                .orElseGet(() -> metricAccessRepository.zeroResultTermsBetweenDates(site, start(window),
                        window.to(), page));
        // T1179 — each search reads as visitors typed it, not as its grouping key.
        return TurSNSiteMetricTerms.asTyped(metricAccessRepository, site, terms).stream().map(Term::of).toList();
    }

    /**
     * T1388 — every term searched in the window with how often and what it found,
     * most searched first, for the searches of one origin or all of them: a 404
     * page's list, with and without results, is the redirects still missing.
     */
    @Transactional(readOnly = true)
    public List<Term> searchedTerms(TurSNSite site, Window window, Integer rows, String origin) {
        PageRequest page = PageRequest.of(0, clamp(rows));
        if (origin != null) {
            return ofOrigin(site, origin, tag -> metricAccessRepository.termsWithLastSeenBetweenDatesOfOrigin(site,
                    start(window), window.to(), tag, partitionKey().orElse(null), page));
        }
        List<TurSNSiteMetricAccessTerm> terms = partitionKey()
                .map(partition -> metricAccessRepository.termsWithLastSeenBetweenDatesInPartition(site,
                        start(window), window.to(), partition, page))
                .orElseGet(() -> metricAccessRepository.termsWithLastSeenBetweenDates(site, start(window),
                        window.to(), page));
        return TurSNSiteMetricTerms.asTyped(metricAccessRepository, site, terms).stream().map(Term::of).toList();
    }

    /** The report of one origin, cleaned as it was stored; a tag never stored matches nothing. */
    private List<Term> ofOrigin(TurSNSite site, String origin,
            Function<String, List<TurSNSiteMetricAccessTerm>> query) {
        String tag = TurSNSearchOrigin.clean(origin);
        if (tag == null) {
            return List.of();
        }
        return TurSNSiteMetricTerms.asTyped(metricAccessRepository, site, query.apply(tag)).stream()
                .map(Term::of).toList();
    }

    private static java.util.Optional<String> partitionKey() {
        return com.viglet.turing.auth.security.auth.TurApiKeyPartitionContext.current()
                .map(com.viglet.turing.commons.se.TurSEPartition::key);
    }

    /**
     * Queries searched often whose average result count is below
     * {@link #LOW_COVERAGE_THRESHOLD}: what to write next.
     */
    @Transactional(readOnly = true)
    public List<Term> contentGaps(TurSNSite site, Window window, Integer rows) {
        return contentGaps(site, window, rows, null);
    }

    /** T1388 — {@link #contentGaps(TurSNSite, Window, Integer)} for one origin, or all when {@code null}. */
    @Transactional(readOnly = true)
    public List<Term> contentGaps(TurSNSite site, Window window, Integer rows, String origin) {
        int limit = clamp(rows);
        if (origin != null) {
            PageRequest scan = PageRequest.of(0, limit * GAP_SCAN_MULTIPLIER);
            return ofOrigin(site, origin, tag -> metricAccessRepository.termsWithLastSeenBetweenDatesOfOrigin(site,
                    start(window), window.to(), tag, partitionKey().orElse(null), scan)).stream()
                    .filter(term -> term.avgResults() < LOW_COVERAGE_THRESHOLD).limit(limit).toList();
        }
        List<Term> gaps = new ArrayList<>();
        PageRequest page = PageRequest.of(0, limit * GAP_SCAN_MULTIPLIER);
        List<TurSNSiteMetricAccessTerm> searched = partitionKey()
                .map(partition -> metricAccessRepository.termsWithLastSeenBetweenDatesInPartition(site,
                        start(window), window.to(), partition, page))
                .orElseGet(() -> metricAccessRepository.termsWithLastSeenBetweenDates(site, start(window),
                        window.to(), page));
        TurSNSiteMetricTerms.asTyped(metricAccessRepository, site, searched);
        for (TurSNSiteMetricAccessTerm term : searched) {
            if (term.getNumFound() < LOW_COVERAGE_THRESHOLD) {
                gaps.add(Term.of(term));
                if (gaps.size() >= limit) {
                    break;
                }
            }
        }
        return gaps;
    }

    private static Instant start(Window window) {
        return window.from() != null ? window.from() : Instant.EPOCH;
    }

    public static int clamp(Integer rows) {
        if (rows == null || rows < 1) {
            return DEFAULT_ROWS;
        }
        return Math.min(rows, MAX_ROWS);
    }
}
