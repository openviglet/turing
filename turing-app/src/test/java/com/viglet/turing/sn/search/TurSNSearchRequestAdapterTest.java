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

package com.viglet.turing.sn.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.commons.sn.bean.TurSNSearchRequest;
import com.viglet.turing.commons.sn.bean.TurSNSitePostParamsBean;
import com.viglet.turing.commons.sn.search.TurSNFilterQueryOperator;

/**
 * T707 / §XLV — tests for the public POST search request adapter.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.4
 */
class TurSNSearchRequestAdapterTest {

    private static final URI POST_URI = URI.create("/api/sn/wknd/search/query");

    @org.junit.jupiter.params.ParameterizedTest(name = "[{0}] -> [{1}]")
    @org.junit.jupiter.params.provider.CsvSource(delimiter = '|', value = {
            "work                 | work*",
            "php work             | php work*",
            "São Pau              | São Pau*",
            "w                    | w",
            "work*                | work*",
            "\"workshop on\"      | \"workshop on\"",
            "title:work           | title:work",
            "php AND work         | php AND work",
            "php -work            | php -work",
            "*                    | *",
            "work.                | work.",
    })
    void testInstantQueryPrefixesOnlyAPlainLastTerm(String typed, String run) {
        assertThat(TurSNSearchRequestAdapter.instantQuery(typed)).isEqualTo(run);
    }

    /** T1490 — a colon that names none of the site's fields does not stop the prefix. */
    @org.junit.jupiter.params.ParameterizedTest(name = "[{0}] -> [{1}]")
    @org.junit.jupiter.params.provider.CsvSource(delimiter = '|', value = {
            "Just Shoot: Sli          | Just Shoot: Sli*",
            "Name : Subti             | Name : Subti*",
            "category:gam             | category:gam",
            "slimes category:gam      | slimes category:gam",
            "\"Just Shoot: Sli\"      | \"Just Shoot: Sli\"",
            "Shoot:Sli                | Shoot:Sli",
    })
    void testInstantQueryReadsAColonThatNamesNoFieldAsText(String typed, String run) {
        assertThat(TurSNSearchRequestAdapter.instantQuery(typed, List.of("title", "category"))).isEqualTo(run);
    }

    @Test
    void testInstantModeWithTheSiteFieldsCompletesAColonTitle() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setQ("Just Shoot: Sli");
        request.setMode(com.viglet.turing.commons.sn.search.TurSNSearchMode.INSTANT);

        assertThat(TurSNSearchRequestAdapter.toSearchParams(request, Locale.US, List.of("title")).getQ())
                .isEqualTo("Just Shoot: Sli*");
        assertThat(TurSNSearchRequestAdapter.toSearchParams(request, Locale.US).getQ())
                .isEqualTo("Just Shoot: Sli");
    }

    /** T1120 — an instant search runs the prefix, echoes what was typed and stays out of the log. */
    @Test
    void testInstantModeRunsThePrefixAndEchoesTheTypedQuery() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setQ("work");
        request.setMode(com.viglet.turing.commons.sn.search.TurSNSearchMode.INSTANT);

        TurSNSearchParams params = TurSNSearchRequestAdapter.toSearchParams(request, Locale.US);
        TurSNSearchRequest echo = TurSNSearchRequestAdapter.effectiveRequest(request, params, Locale.US);

        assertThat(params.getQ()).isEqualTo("work*");
        assertThat(echo.getQ()).isEqualTo("work");
        assertThat(echo.getMode()).isEqualTo(com.viglet.turing.commons.sn.search.TurSNSearchMode.INSTANT);
        assertThat(TurSNSearchRequestAdapter.toPostParams(request).isPopulateMetrics()).isFalse();
    }

    @Test
    void testStandardModeRunsTheQueryAsTypedAndIsLogged() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setQ("work");

        assertThat(TurSNSearchRequestAdapter.toSearchParams(request, Locale.US).getQ()).isEqualTo("work");
        assertThat(TurSNSearchRequestAdapter.toPostParams(request).isPopulateMetrics()).isTrue();
    }

    /** T1200 — a standard search can opt out of the log, runs as typed, and the echo opts back in. */
    @Test
    void testPopulateMetricsFalseKeepsAStandardSearchOutOfTheLog() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setQ("work");
        request.setPopulateMetrics(false);

        TurSNSearchParams params = TurSNSearchRequestAdapter.toSearchParams(request, Locale.US);
        TurSNSearchRequest echo = TurSNSearchRequestAdapter.effectiveRequest(request, params, Locale.US);

        assertThat(params.getQ()).isEqualTo("work");
        assertThat(TurSNSearchRequestAdapter.toPostParams(request).isPopulateMetrics()).isFalse();
        assertThat(echo.isPopulateMetrics()).isTrue();
    }

    /** T1200 — {@code true} cannot put an instant search into the log. */
    @Test
    void testPopulateMetricsTrueDoesNotLogAnInstantSearch() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setQ("work");
        request.setMode(com.viglet.turing.commons.sn.search.TurSNSearchMode.INSTANT);
        request.setPopulateMetrics(true);

        assertThat(TurSNSearchRequestAdapter.toPostParams(request).isPopulateMetrics()).isFalse();
    }

    /** T1396 — close matches are asked for per search, echoed, and never for an instant one. */
    @Test
    void testRelaxNoResultsIsAskedPerSearchAndNeverWhileTyping() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setQ("exposicao casarao anos");
        assertThat(TurSNSearchRequestAdapter.toPostParams(request).isRelaxNoResults()).isFalse();

        request.setRelaxNoResults(true);
        TurSNSearchParams params = TurSNSearchRequestAdapter.toSearchParams(request, Locale.US);
        assertThat(TurSNSearchRequestAdapter.toPostParams(request).isRelaxNoResults()).isTrue();
        assertThat(TurSNSearchRequestAdapter.effectiveRequest(request, params, Locale.US).isRelaxNoResults())
                .isTrue();

        request.setMode(com.viglet.turing.commons.sn.search.TurSNSearchMode.INSTANT);
        assertThat(TurSNSearchRequestAdapter.toPostParams(request).isRelaxNoResults()).isFalse();
    }

    @Test
    void testEmptyRequestKeepsGetDefaults() {
        TurSNSearchParams params = TurSNSearchRequestAdapter
                .toSearchParams(new TurSNSearchRequest(), Locale.US);
        TurSNSearchParams getDefaults = new TurSNSearchParams();

        assertThat(params.getQ()).isEqualTo(getDefaults.getQ());
        assertThat(params.getP()).isEqualTo(getDefaults.getP());
        assertThat(params.getSort()).isEqualTo(getDefaults.getSort());
        assertThat(params.getRows()).isEqualTo(getDefaults.getRows());
        assertThat(params.getNfpr()).isEqualTo(getDefaults.getNfpr());
        assertThat(params.getFqOp()).isEqualTo(TurSNFilterQueryOperator.NONE);
        assertThat(params.getFqiOp()).isEqualTo(TurSNFilterQueryOperator.NONE);
        assertThat(params.getFq()).isNull();
        assertThat(params.getFqAnd()).isNull();
        assertThat(params.getFqOr()).isNull();
        assertThat(params.getFl()).isNull();
        assertThat(params.getLocale()).isEqualTo(Locale.US);
    }

    @Test
    void testRequestFieldsMapOntoSearchParams() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setQ("solr");
        request.setFq(List.of("section:RAG & Chat"));
        request.setFqAnd(List.of("type:page"));
        request.setFqOr(List.of("tag:a", "tag:b"));
        request.setFqOperator(TurSNFilterQueryOperator.AND);
        request.setFqItemOperator(TurSNFilterQueryOperator.OR);
        request.setPage(3);
        request.setRows(20);
        request.setSort("newest");
        request.setGroup("type");
        request.setFieldList(List.of("id", "title"));
        request.setAutoCorrectionDisabled(false);

        TurSNSearchParams params = TurSNSearchRequestAdapter.toSearchParams(request, Locale.US);

        assertThat(params.getQ()).isEqualTo("solr");
        assertThat(params.getFq()).containsExactly("section:RAG & Chat");
        assertThat(params.getFqAnd()).containsExactly("type:page");
        assertThat(params.getFqOr()).containsExactly("tag:a", "tag:b");
        assertThat(params.getFqOp()).isEqualTo(TurSNFilterQueryOperator.AND);
        assertThat(params.getFqiOp()).isEqualTo(TurSNFilterQueryOperator.OR);
        assertThat(params.getP()).isEqualTo(3);
        assertThat(params.getRows()).isEqualTo(20);
        assertThat(params.getSort()).isEqualTo("newest");
        assertThat(params.getGroup()).isEqualTo("type");
        assertThat(params.getFl()).containsExactly("id", "title");
        assertThat(params.getNfpr()).isZero();
    }

    /** T1250 — excludeFacets reaches the search, is echoed, and survives the canonical URI. */
    @Test
    void testExcludeFacetsMapsEchoesAndRoundTrips() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setFq(List.of("year:2024"));
        request.setExcludeFacets(List.of("year"));

        TurSNSearchParams params = TurSNSearchRequestAdapter.toSearchParams(request, Locale.US);
        assertThat(params.getExf()).containsExactly("year");
        assertThat(params.getFq()).as("a filter on an excluded field still applies")
                .containsExactly("year:2024");
        com.viglet.turing.commons.se.TurSEParameters seParams =
                new com.viglet.turing.commons.se.TurSEParameters(params);
        assertThat(seParams.isFacetExcluded("year")).isTrue();
        assertThat(seParams.isFacetExcluded("type")).isFalse();

        assertThat(TurSNSearchRequestAdapter.effectiveRequest(request, params, Locale.US).getExcludeFacets())
                .containsExactly("year");
        assertThat(TurSNSearchRequestAdapter.canonicalUri(POST_URI, request, Locale.US).getRawQuery())
                .contains("exf=year");
        assertThat(new TurSNSearchRequest().getExcludeFacets()).isEmpty();
        assertThat(TurSNSearchRequestAdapter.toSearchParams(new TurSNSearchRequest(), Locale.US).getExf())
                .isNull();
    }

    /** T1410 - a preference reaches the engine, is echoed for the next page and stays in the link. */
    @Test
    void testPreferMapsEchoesAndRoundTrips() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setPrefer(List.of("site_key:projetos"));

        TurSNSearchParams params = TurSNSearchRequestAdapter.toSearchParams(request, Locale.US);
        assertThat(params.getPrefer()).containsExactly("site_key:projetos");
        assertThat(new com.viglet.turing.commons.se.TurSEParameters(params).getBoostQueries())
                .containsExactly("site_key:projetos");
        assertThat(TurSNSearchRequestAdapter.effectiveRequest(request, params, Locale.US).getPrefer())
                .containsExactly("site_key:projetos");
        assertThat(TurSNSearchRequestAdapter.canonicalUri(POST_URI, request, Locale.US).getRawQuery())
                .contains("prefer=site_key:projetos");
        assertThat(TurSNSearchRequestAdapter.toSearchParams(new TurSNSearchRequest(), Locale.US).getPrefer())
                .isNull();
    }

    /**
     * The whole point of the block: a facet value carrying reserved characters
     * arrives verbatim because the JSON body has no query-string grammar.
     */
    @Test
    void testReservedCharactersInFilterValueSurviveVerbatim() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setFq(List.of("section:RAG & Chat", "path:a=b+c#d%e", "title:Deploy & Operate"));

        TurSNSearchParams params = TurSNSearchRequestAdapter.toSearchParams(request, Locale.US);

        assertThat(params.getFq()).containsExactly(
                "section:RAG & Chat", "path:a=b+c#d%e", "title:Deploy & Operate");
    }

    @Test
    void testCanonicalUriDropsTheQuerySegmentAndEncodesValues() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setQ("chat");
        request.setFq(List.of("section:RAG & Chat"));

        URI canonical = TurSNSearchRequestAdapter.canonicalUri(POST_URI, request, Locale.US);

        assertThat(canonical.getRawPath()).isEqualTo("/api/sn/wknd/search");
        assertThat(canonical.getRawQuery())
                .contains("q=chat")
                .contains("fq[]=section:RAG%20%26%20Chat")
                .contains("_setlocale=en_US");
    }

    /**
     * Re-parsing the canonical URI must give back the original value — that is the
     * contract the legacy link-bearing response still depends on.
     */
    @Test
    void testCanonicalUriRoundTripsTheReservedValue() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setFq(List.of("section:RAG & Chat"));

        URI canonical = TurSNSearchRequestAdapter.canonicalUri(POST_URI, request, null);
        String fqValue = java.net.URLDecoder.decode(
                canonical.getRawQuery().split("fq\\[\\]=")[1].split("&")[0],
                java.nio.charset.StandardCharsets.UTF_8);

        assertThat(fqValue).isEqualTo("section:RAG & Chat");
    }

    /**
     * T712 / §XLV — the other POST variants ({@code /ac/query} and
     * {@code /search/list/query}) must also canonicalise onto their GET
     * counterpart, so a link rendered from one of them stays deep-linkable.
     */
    @Test
    void testCanonicalUriStripsTheQuerySegmentOfEveryPostVariant() {
        TurSNSearchRequest request = new TurSNSearchRequest();

        assertThat(TurSNSearchRequestAdapter
                .canonicalUri(URI.create("/api/sn/wknd/ac/query"), request, null).getRawPath())
                        .isEqualTo("/api/sn/wknd/ac");
        assertThat(TurSNSearchRequestAdapter
                .canonicalUri(URI.create("/api/sn/wknd/search/list/query"), request, null)
                .getRawPath()).isEqualTo("/api/sn/wknd/search/list");
    }

    @Test
    void testCanonicalUriOmitsAbsentOptionalParameters() {
        URI canonical = TurSNSearchRequestAdapter.canonicalUri(POST_URI,
                new TurSNSearchRequest(), null);

        assertThat(canonical.getRawQuery())
                .isEqualTo("q=*&p=1")
                .doesNotContain("rows=")
                .doesNotContain("sort=")
                .doesNotContain("_setlocale=");
    }

    @Test
    void testNoneOperatorsAreNotEmittedInTheCanonicalUri() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setFqOperator(TurSNFilterQueryOperator.NONE);
        request.setFqItemOperator(TurSNFilterQueryOperator.NONE);

        URI canonical = TurSNSearchRequestAdapter.canonicalUri(POST_URI, request, null);

        assertThat(canonical.getRawQuery()).doesNotContain("fq.op").doesNotContain("fqi.op");
    }

    /**
     * The anonymous path must not be able to reach the impersonation surface.
     */
    @Test
    void testPostParamsNeverCarryImpersonationFields() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        request.setTargetingRules(List.of("rule-a"));

        TurSNSitePostParamsBean postParams = TurSNSearchRequestAdapter.toPostParams(request);

        assertThat(postParams.getTargetingRules()).containsExactly("rule-a");
        assertThat(postParams.getUserId()).isNull();
        assertThat(postParams.getTargetingRulesWithCondition()).isEmpty();
        assertThat(postParams.getTargetingRulesWithConditionAND()).isEmpty();
        assertThat(postParams.getTargetingRulesWithConditionOR()).isEmpty();
    }

    @Test
    void testLocaleResolution() {
        TurSNSearchRequest request = new TurSNSearchRequest();
        assertThat(TurSNSearchRequestAdapter.resolveLocale(request)).isNull();

        request.setLocale("pt_BR");
        assertThat(TurSNSearchRequestAdapter.resolveLocale(request))
                .isEqualTo(Locale.of("pt", "BR"));
    }
}
