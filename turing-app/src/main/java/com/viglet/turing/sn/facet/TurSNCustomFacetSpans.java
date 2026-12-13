/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.viglet.turing.sn.facet;

import java.time.Instant;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacet;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacetItem;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacetOperatorEnum;

/**
 * T1481 — the items a custom facet generates on a DATE field: one every
 * {@code spanYears} years from {@code spanFrom} up to the current year, each the
 * whole years it covers ({@code [1950-01-01T00:00:00Z TO 1959-12-31T23:59:59Z]}),
 * labelled by the facet's pattern. They are ordinary items, never stored: the
 * catalog adds them to the declared ones, so every engine counts, filters
 * ({@code <name>:<label>}) and drills them down as it does a declared item, and a
 * new decade gains its item without a change to the site.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurSNCustomFacetSpans {

    /** The most items one facet generates, so a one-year step from year 1 stays a facet. */
    public static final int MAX_ITEMS = 200;

    private static final int MAX_YEAR = 9999;
    private static final int MAX_STEP = 1000;

    private TurSNCustomFacetSpans() {
    }

    /**
     * Refuses a span that cannot generate: a step without a start or a start
     * without a step, a step under one or over a thousand years, a start outside
     * 1–9999, or a span on a field that is not a date. Nothing set is no span.
     */
    public static void validate(Integer spanYears, Integer spanFrom, TurSEFieldType fieldType) {
        if (spanYears == null && spanFrom == null) {
            return;
        }
        if (spanYears == null || spanFrom == null) {
            throw new IllegalArgumentException("A generated span needs both 'spanYears' and 'spanFrom'");
        }
        if (spanYears < 1 || spanYears > MAX_STEP) {
            throw new IllegalArgumentException("'spanYears' must be between 1 and " + MAX_STEP + ": " + spanYears);
        }
        if (spanFrom < 1 || spanFrom > MAX_YEAR) {
            throw new IllegalArgumentException("'spanFrom' must be a year between 1 and " + MAX_YEAR + ": " + spanFrom);
        }
        if (!TurSEFieldType.DATE.equals(fieldType)) {
            throw new IllegalArgumentException("A generated span needs a DATE field, not " + fieldType);
        }
    }

    /** The facet's declared items with the ones its span generates up to this year. */
    public static List<TurSNSiteCustomFacetItem> withGenerated(TurSNSiteCustomFacet facet,
            List<TurSNSiteCustomFacetItem> declared, TurSEFieldType fieldType) {
        return withGenerated(facet, declared, fieldType, Year.now(ZoneOffset.UTC).getValue());
    }

    /**
     * The declared items, then the generated ones a declared label does not
     * already name (a declared item wins), numbered after the declared positions
     * so they keep their chronological order.
     */
    public static List<TurSNSiteCustomFacetItem> withGenerated(TurSNSiteCustomFacet facet,
            List<TurSNSiteCustomFacetItem> declared, TurSEFieldType fieldType, int currentYear) {
        List<TurSNSiteCustomFacetItem> generated = generate(facet, fieldType, currentYear);
        if (generated.isEmpty()) {
            return declared;
        }
        Set<String> taken = declared.stream()
                .map(TurSNSiteCustomFacetItem::getLabel)
                .filter(Objects::nonNull)
                .map(label -> label.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        int base = Math.max(declared.size(), declared.stream()
                .map(TurSNSiteCustomFacetItem::getPosition)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0));
        List<TurSNSiteCustomFacetItem> items = new ArrayList<>(declared);
        for (TurSNSiteCustomFacetItem item : generated) {
            if (!taken.contains(item.getLabel().toLowerCase(Locale.ROOT))) {
                item.setPosition(++base);
                items.add(item);
            }
        }
        return items;
    }

    /** The items the facet's span generates up to {@code currentYear}; none without a span. */
    public static List<TurSNSiteCustomFacetItem> generate(TurSNSiteCustomFacet facet, TurSEFieldType fieldType,
            int currentYear) {
        Integer step = facet.getSpanYears();
        Integer from = facet.getSpanFrom();
        if (!TurSEFieldType.DATE.equals(fieldType) || step == null || step < 1 || step > MAX_STEP
                || from == null || from < 1 || from > MAX_YEAR) {
            return List.of();
        }
        List<TurSNSiteCustomFacetItem> items = new ArrayList<>();
        for (int start = from; start <= currentYear && start <= MAX_YEAR && items.size() < MAX_ITEMS;
                start += step) {
            int end = Math.min(start + step - 1, MAX_YEAR);
            items.add(TurSNSiteCustomFacetItem.builder()
                    .label(label(facet.getSpanLabel(), step, start, end))
                    .labels(labels(facet.getSpanLabels(), step, start, end))
                    .operator(TurSNSiteCustomFacetOperatorEnum.BETWEEN_INCLUSIVE)
                    .rangeStartDate(firstInstant(start))
                    .rangeEndDate(end == MAX_YEAR ? Instant.parse("9999-12-31T23:59:59Z")
                            : firstInstant(end + 1).minusSeconds(1))
                    .build());
        }
        return items;
    }

    /** A generated item's label: the pattern with its years, or the default for the step. */
    static String label(String pattern, int step, int start, int end) {
        String chosen = pattern != null && !pattern.isBlank() ? pattern : defaultPattern(step);
        return chosen.replace("{start}", Integer.toString(start)).replace("{end}", Integer.toString(end));
    }

    private static String defaultPattern(int step) {
        if (step == 1) {
            return "{start}";
        }
        return step == 10 ? "{start}s" : "{start}–{end}";
    }

    private static Map<String, String> labels(Map<String, String> patterns, int step, int start, int end) {
        Map<String, String> labels = new HashMap<>();
        if (patterns != null) {
            patterns.forEach((locale, pattern) -> {
                if (locale != null && pattern != null && !pattern.isBlank()) {
                    labels.put(locale, label(pattern, step, start, end));
                }
            });
        }
        return labels;
    }

    private static Instant firstInstant(int year) {
        return Instant.parse(String.format(Locale.ROOT, "%04d-01-01T00:00:00Z", year));
    }
}
