/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed to the Apache Software Foundation (ASF) under one or more contributor license
 * agreements. See the NOTICE file distributed with this work for additional information regarding
 * copyright ownership. The ASF licenses this file to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance with the License. You may obtain a
 * copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package com.viglet.turing.searchengine.facet;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.searchengine.TurSEDateMath;
import com.viglet.turing.searchengine.TurSNSiteFacetRangeEnum;
import com.viglet.turing.searchengine.spi.TurSESearchField;

/**
 * T1482 — a DATE field's facet range (day, month or year) as every engine reads
 * it, with Solr's range facet as the contract: a bucket per period, labelled by
 * the period's first instant in UTC ({@code 2020-01-01T00:00:00Z}), and a
 * selected bucket standing for its whole period. Solr builds this from its own
 * range facet; Lucene folds the values it counts into buckets with
 * {@link #fold}, Elasticsearch asks for a {@code date_histogram} on
 * {@link #calendarUnit}, and both widen a selection with {@link #widen}.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurSEDateRangeFacets {

    private static final DateTimeFormatter LABEL = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
            .withZone(ZoneOffset.UTC);

    private TurSEDateRangeFacets() {
    }

    /** Whether {@code field} is a DATE facet bucketed by a day, month or year. */
    public static boolean applies(TurSESearchField field) {
        return field != null && field.type() == TurSEFieldType.DATE && field.facetRange() != null
                && field.facetRange() != TurSNSiteFacetRangeEnum.DISABLED;
    }

    /** The calendar unit of {@code range}: {@code DAY}, {@code MONTH} or {@code YEAR}. */
    public static ChronoUnit calendarUnit(TurSNSiteFacetRangeEnum range) {
        return switch (range) {
            case DAY -> ChronoUnit.DAYS;
            case MONTH -> ChronoUnit.MONTHS;
            case YEAR -> ChronoUnit.YEARS;
            case DISABLED -> throw new IllegalArgumentException("A disabled facet range has no period");
        };
    }

    /** The first instant, in UTC, of the period {@code at} falls in. */
    public static Instant periodStart(Instant at, TurSNSiteFacetRangeEnum range) {
        ZonedDateTime day = at.atZone(ZoneOffset.UTC).truncatedTo(ChronoUnit.DAYS);
        return switch (range) {
            case DAY, DISABLED -> day.toInstant();
            case MONTH -> day.withDayOfMonth(1).toInstant();
            case YEAR -> day.withDayOfYear(1).toInstant();
        };
    }

    /** The first instant of the period after the one {@code start} begins. */
    public static Instant nextPeriodStart(Instant start, TurSNSiteFacetRangeEnum range) {
        return periodStart(start, range).atZone(ZoneOffset.UTC).plus(1, calendarUnit(range)).toInstant();
    }

    /** A bucket's label, as Solr names it: its first instant, to the second, in UTC. */
    public static String label(Instant start) {
        return LABEL.format(start);
    }

    /**
     * The values a field facet counted, folded into one bucket per period and in
     * chronological order; a value that is not a date is left out.
     */
    public static Map<String, Integer> fold(Map<String, Integer> counts, TurSNSiteFacetRangeEnum range) {
        Map<Instant, Integer> byStart = new TreeMap<>();
        counts.forEach((value, count) -> instant(value)
                .ifPresent(at -> byStart.merge(periodStart(at, range), count, Integer::sum)));
        Map<String, Integer> folded = new java.util.LinkedHashMap<>();
        byStart.forEach((start, count) -> folded.put(label(start), count));
        return folded;
    }

    /**
     * A selected bucket as the range of its period, {@code [start TO next}}, so a
     * selection keeps every document of the day, month or year it names. A value
     * that is already a range, date math or not a date is returned as it came.
     */
    public static String widen(String value, TurSNSiteFacetRangeEnum range) {
        if (value == null || range == null || range == TurSNSiteFacetRangeEnum.DISABLED) {
            return value;
        }
        String bare = unquoted(value.trim());
        if (bare.startsWith("[") || bare.startsWith("{") || bare.startsWith("(") || bare.endsWith("*")
                || bare.toUpperCase(java.util.Locale.ROOT).startsWith("NOW")) {
            return value;
        }
        return instant(bare)
                .map(at -> "[" + label(at) + " TO " + label(nextPeriodStart(at, range)) + "}")
                .orElse(value);
    }

    private static Optional<Instant> instant(String value) {
        try {
            return Optional.of(TurSEDateMath.parse(unquoted(value.trim()), Instant.EPOCH));
        } catch (DateTimeParseException | IllegalArgumentException | ArithmeticException e) {
            return Optional.empty();
        }
    }

    private static String unquoted(String value) {
        return value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")
                ? value.substring(1, value.length() - 1)
                : value;
    }
}
