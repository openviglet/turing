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

package com.viglet.turing.sn.field;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

import lombok.extern.slf4j.Slf4j;

/**
 * Normalizes the values of a {@code DATE_RANGE} field into the Solr
 * {@code DateRangeField} syntax, so every search engine receives the same
 * validated string.
 *
 * <p>Accepted inputs, per value (a collection or JSON array yields one range per
 * element):
 * <ul>
 * <li>an object {@code {"start": "2026-03-01", "end": "2026-06-30"}} — either
 * bound may be omitted, {@code null} or {@code "*"} for an open range;</li>
 * <li>a native range string {@code [2026-03-01 TO 2026-06-30]};</li>
 * <li>a single date, possibly truncated ({@code 2026-03} means the whole month),
 * as a string or a {@code Date}/{@code Instant}/{@code java.time} value.</li>
 * </ul>
 * Dates without an offset are taken as UTC, like Solr does. A date-time string
 * with an explicit offset ({@code 2026-11-29T23:59:59-03:00}) is converted to
 * UTC, so a period can end at a precise local time.
 * Invalid values (unparseable date, start after end, no bound at all) are
 * dropped with a warning instead of reaching the engine, where Solr would reject
 * the whole document.
 *
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
@Slf4j
public final class TurSNDateRangeNormalizer {
    public static final String START = "start";
    public static final String END = "end";
    private static final String OPEN = "*";

    /** A date at any precision from year down to milliseconds, optional trailing Z. */
    private static final Pattern DATE_TOKEN = Pattern.compile(
            "^(\\d{4})(?:-(\\d{2})(?:-(\\d{2})(?:T(\\d{2})(?::(\\d{2})(?::(\\d{2})(?:\\.(\\d{1,3}))?)?)?)?)?)?Z?$");
    private static final Pattern RANGE = Pattern.compile("^\\[\\s*(\\S+)\\s+TO\\s+(\\S+)\\s*]$");
    /** A date-time ending in an explicit offset such as {@code -03:00} or {@code +05:30}. */
    private static final Pattern OFFSET_DATE_TIME = Pattern.compile(
            "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(?::\\d{2}(?:\\.\\d{1,9})?)?[+-]\\d{2}:\\d{2}$");

    private TurSNDateRangeNormalizer() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * Normalizes a field value into zero or more Solr range strings.
     *
     * @param fieldName used only for logging
     * @param value     the raw attribute value
     * @return the valid ranges, in input order; empty when nothing was valid
     */
    public static List<String> normalize(String fieldName, Object value) {
        List<String> ranges = new ArrayList<>();
        collect(fieldName, value, ranges);
        return ranges;
    }

    private static void collect(String fieldName, Object value, List<String> ranges) {
        switch (value) {
            case null -> {
                // nothing to index
            }
            case Collection<?> collection -> collection.forEach(item -> collect(fieldName, item, ranges));
            case JSONArray jsonArray -> {
                for (int i = 0; i < jsonArray.length(); i++) {
                    collect(fieldName, jsonArray.opt(i), ranges);
                }
            }
            default -> normalizeSingle(value).ifPresentOrElse(ranges::add,
                    () -> log.warn("Skipping invalid date range value for field '{}': {}", fieldName, value));
        }
    }

    /**
     * Normalizes a single (non-collection) value.
     *
     * @return the Solr range string, or empty when the value is not a valid range
     */
    public static Optional<String> normalizeSingle(Object value) {
        return switch (value) {
            case null -> Optional.empty();
            case Map<?, ?> map -> fromBounds(map.get(START), map.get(END));
            case JSONObject jsonObject -> fromBounds(jsonObject.opt(START), jsonObject.opt(END));
            case String string -> fromString(string);
            default -> toDateToken(value);
        };
    }

    private static Optional<String> fromString(String raw) {
        String value = raw.trim();
        if (value.isEmpty()) {
            return Optional.empty();
        }
        Matcher range = RANGE.matcher(value);
        if (range.matches()) {
            return fromBounds(range.group(1), range.group(2));
        }
        return toDateToken(value);
    }

    private static Optional<String> fromBounds(Object startValue, Object endValue) {
        Optional<String> start = toBound(startValue);
        Optional<String> end = toBound(endValue);
        if (start.isEmpty() || end.isEmpty()) {
            return Optional.empty();
        }
        String startToken = start.get();
        String endToken = end.get();
        if (OPEN.equals(startToken) && OPEN.equals(endToken)) {
            return Optional.empty();
        }
        if (!OPEN.equals(startToken) && !OPEN.equals(endToken)
                && !lowerBound(startToken).isBefore(exclusiveUpperBound(endToken))) {
            return Optional.empty();
        }
        return Optional.of(String.format("[%s TO %s]", startToken, endToken));
    }

    /** A bound is a date token or {@code *}; empty means "invalid". */
    private static Optional<String> toBound(Object value) {
        if (value == null || JSONObject.NULL.equals(value)) {
            return Optional.of(OPEN);
        }
        if (value instanceof String string && (string.isBlank() || OPEN.equals(string.trim()))) {
            return Optional.of(OPEN);
        }
        return toDateToken(value);
    }

    private static Optional<String> toDateToken(Object value) {
        return switch (value) {
            case Instant instant -> Optional.of(instant.truncatedTo(ChronoUnit.MILLIS).toString());
            case Date date -> toDateToken(date.toInstant());
            case OffsetDateTime offsetDateTime -> toDateToken(offsetDateTime.toInstant());
            case ZonedDateTime zonedDateTime -> toDateToken(zonedDateTime.toInstant());
            case LocalDateTime localDateTime -> toDateToken(localDateTime.toInstant(ZoneOffset.UTC));
            case LocalDate localDate -> Optional.of(localDate.toString());
            case String string -> fromStringToken(string.trim());
            default -> Optional.empty();
        };
    }

    /**
     * A UTC (or offset-less) token is kept as is, preserving truncation (e.g.
     * {@code 2026-03}). A date-time with an explicit offset (e.g.
     * {@code 2026-11-29T23:59:59-03:00}) is converted to its UTC instant, since
     * Solr interprets every date as UTC.
     */
    private static Optional<String> fromStringToken(String token) {
        if (parseDateToken(token).isPresent()) {
            return Optional.of(token);
        }
        if (!OFFSET_DATE_TIME.matcher(token).matches()) {
            return Optional.empty();
        }
        try {
            return toDateToken(OffsetDateTime.parse(token, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant());
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    private static Optional<ParsedDate> parseDateToken(String token) {
        Matcher matcher = DATE_TOKEN.matcher(token);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        int precision = 1;
        while (precision < 7 && matcher.group(precision + 1) != null) {
            precision++;
        }
        try {
            LocalDateTime lower = LocalDateTime.of(
                    Integer.parseInt(matcher.group(1)),
                    intGroup(matcher, 2, 1), intGroup(matcher, 3, 1),
                    intGroup(matcher, 4, 0), intGroup(matcher, 5, 0), intGroup(matcher, 6, 0),
                    millis(matcher.group(7)) * 1_000_000);
            return Optional.of(new ParsedDate(lower.toInstant(ZoneOffset.UTC), precision));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    private static int intGroup(Matcher matcher, int group, int defaultValue) {
        String value = matcher.group(group);
        return value == null ? defaultValue : Integer.parseInt(value);
    }

    private static int millis(String fraction) {
        if (fraction == null) {
            return 0;
        }
        return Integer.parseInt((fraction + "00").substring(0, 3));
    }

    private static Instant lowerBound(String token) {
        return parseDateToken(token).map(ParsedDate::lower).orElseThrow();
    }

    /** First instant after the period a (possibly truncated) date token covers. */
    private static Instant exclusiveUpperBound(String token) {
        ParsedDate parsed = parseDateToken(token).orElseThrow();
        LocalDateTime lower = LocalDateTime.ofInstant(parsed.lower(), ZoneOffset.UTC);
        LocalDateTime upper = switch (parsed.precision()) {
            case 1 -> lower.plusYears(1);
            case 2 -> lower.plusMonths(1);
            case 3 -> lower.plusDays(1);
            case 4 -> lower.plusHours(1);
            case 5 -> lower.plusMinutes(1);
            case 6 -> lower.plusSeconds(1);
            default -> lower.plus(1, ChronoUnit.MILLIS);
        };
        return upper.toInstant(ZoneOffset.UTC);
    }

    /**
     * @param lower     first instant covered by the token
     * @param precision 1=year, 2=month, 3=day, 4=hour, 5=minute, 6=second, 7=millisecond
     */
    private record ParsedDate(Instant lower, int precision) {
    }
}
