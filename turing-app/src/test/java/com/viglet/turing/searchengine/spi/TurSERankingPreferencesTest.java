/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.searchengine.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;

/**
 * T1410 — a request's preferences become ranking expressions below the site's own.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSERankingPreferencesTest {

    private static final Map<String, TurSEFieldType> FIELDS = Map.of("site_key", TurSEFieldType.STRING,
            "type", TurSEFieldType.STRING);

    private static TurSEParameters preferring(String... preferences) {
        TurSNSearchParams params = new TurSNSearchParams();
        params.setPrefer(List.of(preferences));
        return new TurSEParameters(params);
    }

    private static TurSERankingExpression site(float weight) {
        return new TurSERankingExpression("site", weight,
                List.of(new TurSERankingCondition("type", TurSERankingCondition.Kind.IS, "news")));
    }

    @Test
    void thePreferParameterReachesTheEngineParameters() {
        assertThat(preferring("site_key:projetos").getBoostQueries()).containsExactly("site_key:projetos");
        assertThat(new TurSEParameters(new TurSNSearchParams()).getBoostQueries()).isNull();
    }

    @Test
    void aPreferenceFollowsTheSitesExpressionsAtHalfTheLightest() {
        List<TurSERankingExpression> all = TurSERankingPreferences.withPreferences(List.of(site(6f), site(3f)),
                preferring("site_key:projetos"), FIELDS);

        assertThat(all).hasSize(3);
        TurSERankingExpression preference = all.get(2);
        assertThat(preference.weight()).isEqualTo(1.5f);
        assertThat(preference.conditions()).containsExactly(
                new TurSERankingCondition("site_key", TurSERankingCondition.Kind.IS, "projetos"));
    }

    @Test
    void onASiteWithNoExpressionsAPreferenceWeighsOne() {
        assertThat(TurSERankingPreferences.withPreferences(List.of(), preferring("site_key:projetos"), FIELDS))
                .singleElement().extracting(TurSERankingExpression::weight).isEqualTo(1f);
    }

    @Test
    void theRuleEditorsWeightCanLowerAPreferenceNeverLiftIt() {
        assertThat(TurSERankingPreferences.withPreferences(List.of(), preferring("type:news^0.4"), FIELDS))
                .singleElement().extracting(TurSERankingExpression::weight).isEqualTo(0.4f);
        assertThat(TurSERankingPreferences.withPreferences(List.of(), preferring("type:news^50"), FIELDS))
                .singleElement().extracting(TurSERankingExpression::weight).isEqualTo(1f);
    }

    @Test
    void anUnknownFieldAnEmptyValueAndAQuoteAreDropped() {
        assertThat(TurSERankingPreferences.withPreferences(List.of(),
                preferring("secret:x", "site_key:", "site_key:a\" OR *:*", "site_key:a\\b", "no-colon"), FIELDS))
                .isEmpty();
    }

    @Test
    void atMostFivePreferencesAreRead() {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            many.add("site_key:s" + i);
        }
        assertThat(TurSERankingPreferences.withPreferences(List.of(), preferring(many.toArray(String[]::new)),
                FIELDS)).hasSize(TurSERankingPreferences.MAX);
    }
}
