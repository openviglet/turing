/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.searchengine;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.Date;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * T1428 — a DATE field's value as an instant, whatever shape the engine returned
 * it in: the Lucene engine stores a DATE as epoch milliseconds and returns the
 * number, Solr returns a {@link Date}, Elasticsearch and stored documents an
 * ISO-8601 string. Callers that know a field is a DATE read it through here
 * instead of each parsing it their own way; a bare number is read as epoch
 * millis, so a caller passes only values it knows are dates.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurSEDateValue {

    private static final Pattern EPOCH = Pattern.compile("-?\\d{9,}");

    private TurSEDateValue() {
    }

    /**
     * The instant {@code value} names: a {@link Date}, an {@link Instant} or other
     * date-time, epoch millis (a number or a string of digits), ISO-8601 text with or
     * without an offset (UTC when it has none), or a date alone (its start, UTC). The
     * first element of a collection. Empty for anything else.
     */
    public static Optional<Instant> instant(Object value) {
        Object single = value instanceof Collection<?> collection
                ? collection.stream().filter(java.util.Objects::nonNull).findFirst().orElse(null)
                : value;
        return switch (single) {
            case null -> Optional.empty();
            case Date date -> Optional.of(date.toInstant());
            case Instant instant -> Optional.of(instant);
            case OffsetDateTime dateTime -> Optional.of(dateTime.toInstant());
            case ZonedDateTime dateTime -> Optional.of(dateTime.toInstant());
            case LocalDateTime dateTime -> Optional.of(dateTime.toInstant(ZoneOffset.UTC));
            case LocalDate date -> Optional.of(date.atStartOfDay(ZoneOffset.UTC).toInstant());
            case Number number -> Optional.of(Instant.ofEpochMilli(number.longValue()));
            default -> parse(single.toString().strip());
        };
    }

    /** {@link #instant} as ISO-8601 in UTC ({@code 2026-06-26T12:03:40Z}); {@code null} when none. */
    public static String iso(Object value) {
        return instant(value).map(DateTimeFormatter.ISO_INSTANT::format).orElse(null);
    }

    /** Whether {@code text} is a date alone, {@code yyyy-MM-dd}, with no time. */
    public static boolean dateOnly(String text) {
        return text != null && text.strip().length() == 10 && parseDate(text.strip()) != null;
    }

    private static Optional<Instant> parse(String text) {
        if (text.isEmpty()) {
            return Optional.empty();
        }
        if (EPOCH.matcher(text).matches()) {
            try {
                return Optional.of(Instant.ofEpochMilli(Long.parseLong(text)));
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
        try {
            return Optional.of(OffsetDateTime.parse(text).toInstant());
        } catch (DateTimeParseException notOffset) {
            // a local date-time or a date alone
        }
        try {
            return Optional.of(LocalDateTime.parse(text).toInstant(ZoneOffset.UTC));
        } catch (DateTimeParseException notLocal) {
            // a date alone
        }
        LocalDate date = parseDate(text);
        return date == null ? Optional.empty() : Optional.of(date.atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    private static LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
