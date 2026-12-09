/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.rag.ranking;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.searchengine.result.TurSEResult;
import com.viglet.turing.searchengine.spi.TurSERankingCondition;
import com.viglet.turing.searchengine.spi.TurSERankingExpression;

/**
 * T1449 — a site's ranking expressions applied to a page that hybrid fusion has
 * already ordered, the same for every engine.
 *
 * <p>Each engine applies an expression inside its lexical query, so on a hybrid
 * site it moves only the lexical rank, and fusion keeps positions, not scores.
 * This evaluator runs after fusion (and rerank) on the page's own fields: a
 * result's position gives it a base score from 1 (first) down to {@code 1/n}
 * (last), and every expression it matches adds {@code weight × factor}. The
 * factor is 1 for a plain condition, and for the T1219 DATE forms the curve the
 * Lucene translator uses: {@code upcoming} is {@code pivot / (pivot + distance)}
 * from today for today or later and no match for the past; {@code asc} is the
 * same curve for the past and 1 for a future date. So a weight of 1 or more puts
 * a matching result above every one that matches nothing, and a smaller weight
 * moves it up that share of the page. Ties keep the fused order.
 *
 * <p>The page is only reordered: nothing is added or removed, so filters,
 * partitions and pagination stay as the engine answered them.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurHybridRankingBoost {

    private static final String ASC = "asc";
    private static final String UPCOMING = "upcoming";
    /** The Lucene translator's recency pivot: a year-old date scores half of today's. */
    static final long RECENCY_PIVOT_MS = Math.round(1 / 3.16e-11);

    private TurHybridRankingBoost() {
    }

    /** What one result gained: its boost, and the expressions that gave it. */
    public record Boost(double value, List<String> expressions) {
        static final Boost NONE = new Boost(0, List.of());
    }

    /**
     * The boost {@code fields} earns from {@code expressions}: the sum of
     * {@code weight × factor} over each expression whose conditions all match.
     */
    public static Boost boost(Map<String, Object> fields, List<TurSERankingExpression> expressions,
            Map<String, TurSEFieldType> fieldTypes, long nowMs) {
        if (fields == null || expressions == null || expressions.isEmpty()) {
            return Boost.NONE;
        }
        long origin = Instant.ofEpochMilli(nowMs).truncatedTo(ChronoUnit.DAYS).toEpochMilli();
        double total = 0;
        List<String> matched = new ArrayList<>();
        for (TurSERankingExpression expression : expressions) {
            double factor = expressionFactor(expression, fields, fieldTypes, origin);
            if (factor > 0) {
                total += expression.weight() * factor;
                matched.add(expression.name());
            }
        }
        return total > 0 ? new Boost(total, List.copyOf(matched)) : Boost.NONE;
    }

    /**
     * Reorders {@code page} by position plus boost, best first, and returns each
     * reordered result's boost alongside it in {@code boosts} (same order).
     */
    public static List<TurSEResult> reorder(List<TurSEResult> page, List<TurSERankingExpression> expressions,
            Map<String, TurSEFieldType> fieldTypes, long nowMs, Map<TurSEResult, Boost> boosts) {
        if (page == null || page.size() < 2 || expressions == null || expressions.isEmpty()) {
            return page;
        }
        int n = page.size();
        List<Scored> scored = new ArrayList<>(n);
        boolean any = false;
        for (int i = 0; i < n; i++) {
            TurSEResult result = page.get(i);
            Boost boost = boost(result.getFields(), expressions, fieldTypes, nowMs);
            any |= boost.value() > 0;
            scored.add(new Scored(result, i, (double) (n - i) / n + boost.value(), boost));
        }
        if (!any) {
            return page;
        }
        scored.sort((a, b) -> {
            int byScore = Double.compare(b.score(), a.score());
            return byScore != 0 ? byScore : Integer.compare(a.position(), b.position());
        });
        List<TurSEResult> reordered = new ArrayList<>(n);
        for (Scored s : scored) {
            reordered.add(s.result());
            if (boosts != null && s.boost().value() > 0) {
                boosts.put(s.result(), s.boost());
            }
        }
        return reordered;
    }

    private record Scored(TurSEResult result, int position, double score, Boost boost) {
    }

    /** The expression's factor: the product of its conditions', 0 when one fails or it cannot apply. */
    private static double expressionFactor(TurSERankingExpression expression, Map<String, Object> fields,
            Map<String, TurSEFieldType> fieldTypes, long origin) {
        float weight = expression.weight();
        if (expression.conditions().isEmpty() || !(weight > 0) || Float.isInfinite(weight)) {
            return 0;
        }
        double factor = 1;
        for (TurSERankingCondition condition : expression.conditions()) {
            TurSEFieldType type = fieldTypes == null ? null : fieldTypes.get(condition.attribute());
            factor *= conditionFactor(condition, fields, type, origin);
            if (factor <= 0) {
                return 0;
            }
        }
        return factor;
    }

    static double conditionFactor(TurSERankingCondition condition, Map<String, Object> fields,
            TurSEFieldType type, long origin) {
        String field = condition.attribute();
        if (field == null || field.isBlank()) {
            return 0;
        }
        List<Object> values = values(fields.get(field));
        if (condition.kind() == TurSERankingCondition.Kind.EXISTS) {
            return values.isEmpty() ? 0 : 1;
        }
        String value = condition.value();
        if (value == null) {
            return 0;
        }
        boolean negated = condition.kind() == TurSERankingCondition.Kind.IS_NOT;
        boolean scoredDate = type == TurSEFieldType.DATE
                && (ASC.equalsIgnoreCase(value) || UPCOMING.equalsIgnoreCase(value));
        if (scoredDate) {
            // T1070 — Is not has no meaning on the recency or upcoming form.
            return negated ? 0 : dateFactor(values, value, origin);
        }
        boolean matches = values.stream().anyMatch(v -> matches(v, value, type));
        return matches != negated ? 1 : 0;
    }

    /** The best factor any of the field's dates earns under the {@code asc} or {@code upcoming} form. */
    private static double dateFactor(List<Object> values, String form, long origin) {
        double best = 0;
        for (Object v : values) {
            Long ms = epochMillis(v);
            if (ms == null) {
                continue;
            }
            double factor;
            if (UPCOMING.equalsIgnoreCase(form)) {
                factor = ms >= origin ? curve(ms - origin) : 0;
            } else {
                factor = ms <= origin ? curve(origin - ms) : 1;
            }
            best = Math.max(best, factor);
        }
        return best;
    }

    private static double curve(long distanceMs) {
        return (double) RECENCY_PIVOT_MS / (RECENCY_PIVOT_MS + (double) distanceMs);
    }

    private static boolean matches(Object actual, String expected, TurSEFieldType type) {
        if (type == null) {
            return expected.equals(actual.toString());
        }
        try {
            return switch (type) {
                case DATE -> Objects.equals(epochMillis(actual), Instant.parse(expected).toEpochMilli());
                case TEXT -> actual.toString().toLowerCase(Locale.ROOT)
                        .contains(expected.trim().toLowerCase(Locale.ROOT));
                case INT, LONG -> Long.parseLong(actual.toString().trim()) == Long.parseLong(expected.trim());
                case FLOAT, DOUBLE, CURRENCY -> Double.compare(Double.parseDouble(actual.toString().trim()),
                        Double.parseDouble(expected.trim())) == 0;
                default -> expected.equals(actual.toString());
            };
        } catch (NumberFormatException | DateTimeParseException e) {
            return false;
        }
    }

    private static List<Object> values(Object raw) {
        if (raw == null) {
            return List.of();
        }
        if (raw instanceof Collection<?> many) {
            return many.stream().filter(Objects::nonNull).map(Object.class::cast)
                    .filter(v -> !v.toString().isBlank()).toList();
        }
        return raw.toString().isBlank() ? List.of() : List.of(raw);
    }

    /** A date as the result carries it: a {@link Date}, an instant, epoch millis or ISO-8601 text. */
    static Long epochMillis(Object value) {
        if (value instanceof Date date) {
            return date.getTime();
        }
        if (value instanceof Instant instant) {
            return instant.toEpochMilli();
        }
        if (value instanceof TemporalAccessor temporal) {
            try {
                return Instant.from(temporal).toEpochMilli();
            } catch (RuntimeException e) {
                return null;
            }
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        String text = value == null ? null : value.toString().trim();
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            return Instant.parse(text).toEpochMilli();
        } catch (DateTimeParseException e) {
            try {
                return OffsetDateTime.parse(text).toInstant().toEpochMilli();
            } catch (DateTimeParseException e2) {
                return null;
            }
        }
    }
}
