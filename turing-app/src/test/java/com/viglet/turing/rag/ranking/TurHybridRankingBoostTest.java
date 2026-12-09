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

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.searchengine.result.TurSEResult;
import com.viglet.turing.searchengine.spi.TurSERankingCondition;
import com.viglet.turing.searchengine.spi.TurSERankingCondition.Kind;
import com.viglet.turing.searchengine.spi.TurSERankingExpression;

/**
 * T1449 — the ranking-expression forms applied after hybrid fusion read the
 * page's fields the way the Lucene translator reads the index.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurHybridRankingBoostTest {

    private static final long NOW = Instant.parse("2026-06-15T12:00:00Z").toEpochMilli();
    private static final long ORIGIN = Instant.parse("2026-06-15T00:00:00Z").toEpochMilli();
    private static final Map<String, TurSEFieldType> TYPES = Map.of(
            "end", TurSEFieldType.DATE, "date", TurSEFieldType.DATE, "type", TurSEFieldType.STRING,
            "year", TurSEFieldType.INT, "title", TurSEFieldType.TEXT);

    private static double factor(Kind kind, String field, String value, Object actual) {
        return TurHybridRankingBoost.conditionFactor(new TurSERankingCondition(field, kind, value),
                actual == null ? Map.of() : Map.of(field, actual), TYPES.get(field), ORIGIN);
    }

    private static String days(long n) {
        return Instant.ofEpochMilli(ORIGIN).plus(Duration.ofDays(n)).toString();
    }

    @Test
    void upcomingScoresTodayOrLaterNearestMostAndThePastNothing() {
        double tomorrow = factor(Kind.IS, "end", "upcoming", days(1));
        double nextYear = factor(Kind.IS, "end", "upcoming", days(365));
        assertThat(factor(Kind.IS, "end", "upcoming", days(0))).isEqualTo(1.0);
        assertThat(tomorrow).isLessThan(1.0).isGreaterThan(nextYear);
        assertThat(nextYear).isBetween(0.49, 0.51);
        assertThat(factor(Kind.IS, "end", "upcoming", days(-1))).isZero();
    }

    @Test
    void ascScoresTheRecentPastMostAndAFutureDateFully() {
        double lastWeek = factor(Kind.IS, "date", "asc", days(-7));
        double lastYear = factor(Kind.IS, "date", "asc", days(-365));
        assertThat(lastWeek).isGreaterThan(lastYear);
        assertThat(lastYear).isBetween(0.49, 0.51);
        assertThat(factor(Kind.IS, "date", "asc", days(7))).isEqualTo(1.0);
    }

    @Test
    void isNotHasNoMeaningOnTheScoredDateForms() {
        assertThat(factor(Kind.IS_NOT, "end", "upcoming", days(3))).isZero();
        assertThat(factor(Kind.IS_NOT, "date", "asc", days(-3))).isZero();
    }

    @Test
    void aFieldValueMatchesByTheFieldsType() {
        assertThat(factor(Kind.IS, "type", "event", List.of("news", "event"))).isEqualTo(1.0);
        assertThat(factor(Kind.IS, "type", "event", "news")).isZero();
        assertThat(factor(Kind.IS_NOT, "type", "event", "news")).isEqualTo(1.0);
        assertThat(factor(Kind.IS, "year", "2026", 2026)).isEqualTo(1.0);
        assertThat(factor(Kind.IS, "title", "open day", "The Open Day 2026")).isEqualTo(1.0);
        assertThat(factor(Kind.IS, "date", "2026-06-20T00:00:00Z", days(5))).isEqualTo(1.0);
        assertThat(factor(Kind.EXISTS, "type", null, "news")).isEqualTo(1.0);
        assertThat(factor(Kind.EXISTS, "type", null, null)).isZero();
    }

    private static TurSEResult doc(String id, Map<String, Object> extra) {
        Map<String, Object> fields = new java.util.HashMap<>(extra);
        fields.put(TurSNFieldName.ID, id);
        return TurSEResult.builder().fields(fields).build();
    }

    private static List<String> ids(List<TurSEResult> page) {
        return page.stream().map(r -> (String) r.getFields().get(TurSNFieldName.ID)).toList();
    }

    private static TurSERankingExpression typeIs(String value, float weight) {
        return new TurSERankingExpression("type " + value, weight,
                List.of(new TurSERankingCondition("type", Kind.IS, value)));
    }

    @Test
    void aWeightOfOneOrMoreLeadsEveryUnboostedResultAndLessMovesPartOfThePage() {
        List<TurSEResult> page = List.of(doc("A", Map.of("type", "news")), doc("B", Map.of("type", "news")),
                doc("C", Map.of("type", "news")), doc("D", Map.of("type", "event")));

        assertThat(ids(TurHybridRankingBoost.reorder(page, List.of(typeIs("event", 1f)), TYPES, NOW, null)))
                .containsExactly("D", "A", "B", "C");
        // Base scores 1, .75, .5, .25: D at .25 + .3 passes C (.5) but not B (.75).
        assertThat(ids(TurHybridRankingBoost.reorder(page, List.of(typeIs("event", 0.3f)), TYPES, NOW, null)))
                .containsExactly("A", "B", "D", "C");
    }

    @Test
    void thePageIsOnlyReorderedNeverWidenedAndUnmatchedKeepsItsOrder() {
        List<TurSEResult> page = List.of(doc("A", Map.of()), doc("B", Map.of("type", "event")),
                doc("C", Map.of()));
        Map<TurSEResult, TurHybridRankingBoost.Boost> boosts = new IdentityHashMap<>();

        List<TurSEResult> ranked = TurHybridRankingBoost.reorder(page, List.of(typeIs("event", 2f)), TYPES,
                NOW, boosts);

        assertThat(ranked).containsExactlyInAnyOrderElementsOf(page);
        assertThat(ids(ranked)).containsExactly("B", "A", "C");
        assertThat(boosts).containsOnlyKeys(page.get(1));
        assertThat(TurHybridRankingBoost.reorder(page, List.of(typeIs("job", 2f)), TYPES, NOW, null))
                .isSameAs(page);
    }

    @Test
    void anExpressionWithANonPositiveWeightOrAFailingConditionBoostsNothing() {
        Map<String, Object> fields = Map.of("type", "event", "year", 2025);
        TurSERankingExpression both = new TurSERankingExpression("both", 3f, List.of(
                new TurSERankingCondition("type", Kind.IS, "event"),
                new TurSERankingCondition("year", Kind.IS, "2026")));
        assertThat(TurHybridRankingBoost.boost(fields, List.of(both), TYPES, NOW).value()).isZero();
        assertThat(TurHybridRankingBoost.boost(fields, List.of(typeIs("event", 0f)), TYPES, NOW).value())
                .isZero();
        assertThat(TurHybridRankingBoost.boost(fields, List.of(typeIs("event", 3f)), TYPES, NOW).value())
                .isEqualTo(3.0);
    }
}
