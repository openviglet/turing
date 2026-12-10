/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0.
 */
package com.viglet.turing.sn.facet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.sn.bean.TurSNFilterParams;
import com.viglet.turing.commons.sn.bean.TurSNSitePostParamsBean;
import com.viglet.turing.commons.sn.bean.TurSNSiteSearchFacetBean;
import com.viglet.turing.commons.sn.TurSNConfig;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.commons.sn.search.TurSNSiteSearchContext;
import com.viglet.turing.sn.persistence.dto.field.TurSNSiteFieldExtDto;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.searchengine.TurSNSiteFacetFieldEnum;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet;
import com.viglet.turing.searchengine.TurSearchEnginePluginFactory;
import com.viglet.turing.searchengine.facet.TurSEFacetResult;
import com.viglet.turing.searchengine.facet.TurSEFacetResultAttr;
import com.viglet.turing.searchengine.result.TurSEResults;

/**
 * Unit tests for {@link TurSNFacetRenderer}, focused on the visibility rules
 * (main vs. secondary), early bail-outs (facet disabled / empty results) and
 * the de-duplicated implementation behind both public entry points.
 */
@ExtendWith(MockitoExtension.class)
class TurSNFacetRendererTest {

    @Mock
    private TurSearchEnginePluginFactory searchEnginePluginFactory;

    @Mock
    private TurSNEnabledFacets turSNEnabledFacets;

    @InjectMocks
    private TurSNFacetRenderer renderer;

    private TurSNSite site;

    @BeforeEach
    void setUp() {
        site = new TurSNSite();
        site.setName("site");
        site.setFacet(1);
    }

    @Test
    void responseFacet_returnsEmptyWhenSiteFacetDisabled() {
        site.setFacet(0);

        List<TurSNSiteSearchFacetBean> result = renderer.responseFacet(
                context(), site, List.of(), Map.of(), resultsWithFacet("category", "books", 5));

        assertThat(result).isEmpty();
    }

    @Test
    void responseFacet_returnsEmptyWhenNoFacetResults() {
        TurSEResults empty = TurSEResults.builder()
                .facetResults(Collections.emptyList())
                .build();

        List<TurSNSiteSearchFacetBean> result = renderer.responseFacet(
                context(), site, List.of(), Map.of(), empty);

        assertThat(result).isEmpty();
    }

    @Test
    void responseFacet_includesMainFacetsAndExcludesSecondary() {
        TurSEResults results = resultsWithFacet("category", "books", 5);
        Map<String, TurSNSiteFieldExtDto> facetMap = singleFacetMap("category", false);

        List<TurSNSiteSearchFacetBean> mainResult = renderer.responseFacet(
                context(), site, List.of(), facetMap, results);
        List<TurSNSiteSearchFacetBean> secondaryResult = renderer.responseSecondaryFacet(
                context(), site, List.of(), facetMap, results);

        assertThat(mainResult).hasSize(1);
        assertThat(mainResult.getFirst().getName()).isEqualTo("category");
        assertThat(secondaryResult).isEmpty();
    }

    @Test
    void responseSecondaryFacet_includesSecondaryAndExcludesMain() {
        TurSEResults results = resultsWithFacet("category", "books", 5);
        Map<String, TurSNSiteFieldExtDto> facetMap = singleFacetMap("category", true);

        List<TurSNSiteSearchFacetBean> mainResult = renderer.responseFacet(
                context(), site, List.of(), facetMap, results);
        List<TurSNSiteSearchFacetBean> secondaryResult = renderer.responseSecondaryFacet(
                context(), site, List.of(), facetMap, results);

        assertThat(mainResult).isEmpty();
        assertThat(secondaryResult).hasSize(1);
        assertThat(secondaryResult.getFirst().getName()).isEqualTo("category");
    }

    /**
     * T1115 — a drill-down site hides an applied facet from the legacy list, and
     * the structured list keeps it.
     */
    @Test
    void responseStructuredFacet_keepsTheAppliedFacetADrillDownSiteHides() {
        TurSEResults results = resultsWithFacet("category", "books", 5);
        Map<String, TurSNSiteFieldExtDto> facetMap = singleFacetMap("category", false);
        List<String> applied = List.of("category");

        List<TurSNSiteSearchFacetBean> legacy = renderer.responseFacet(
                context(), site, applied, facetMap, results);
        List<TurSNSiteSearchFacetBean> structured = renderer.responseStructuredFacet(
                context(), site, applied, facetMap, results);

        assertThat(legacy).isEmpty();
        assertThat(structured).extracting(TurSNSiteSearchFacetBean::getName)
                .containsExactly("category");
    }

    /** T1115 — nothing to hand off when the legacy list already holds every facet. */
    @Test
    void responseStructuredFacet_isNullWhenTheLegacyListAlreadyKeepsEveryFacet() {
        TurSEResults results = resultsWithFacet("category", "books", 5);
        Map<String, TurSNSiteFieldExtDto> facetMap = singleFacetMap("category", false);

        assertThat(renderer.responseStructuredFacet(context(), site, List.of(), facetMap,
                results)).isNull();
        site.setFacetItemType(TurSNSiteFacetFieldEnum.OR);
        assertThat(renderer.responseStructuredSecondaryFacet(context(), site,
                List.of("category"), facetMap, results)).isNull();
    }

    @Test
    void responseFacetToRemove_returnsEmptyBeanWhenNoActiveFilters() {
        TurSNSiteSearchFacetBean bean = renderer.responseFacetToRemove(context(), site);

        assertThat(bean.getFacets()).isNullOrEmpty();
        verify(turSNEnabledFacets, never()).facetFieldsInFilterQuery(any());
    }

    @Test
    void responseFacetToRemove_emitsBeanWhenFiltersMatchKnownFacets() {
        TurSNSiteSearchContext ctx = contextWithFilters(List.of("category:books"));
        when(turSNEnabledFacets.facetFieldsInFilterQuery(any()))
                .thenReturn(List.of("category"));

        TurSNSiteSearchFacetBean bean = renderer.responseFacetToRemove(ctx, site);

        assertThat(bean.getFacets()).hasSize(1);
        assertThat(bean.getFacets().getFirst().isSelected()).isTrue();
        assertThat(bean.getFacets().getFirst().getFilterQuery()).isEqualTo("category:books");
    }

    @Test
    void responseFacetToRemove_skipsFiltersOnUnknownFacets() {
        TurSNSiteSearchContext ctx = contextWithFilters(List.of("category:books"));
        when(turSNEnabledFacets.facetFieldsInFilterQuery(any()))
                .thenReturn(List.of("color"));

        TurSNSiteSearchFacetBean bean = renderer.responseFacetToRemove(ctx, site);

        assertThat(bean.getFacets()).isNullOrEmpty();
    }

    @Test
    void responseFacet_skipsItemsWithZeroCountByDefault() {
        TurSEResults results = resultsWithFacetMulti("category",
                Map.of("books", 5, "movies", 0));
        Map<String, TurSNSiteFieldExtDto> facetMap = singleFacetMap("category", false);
        // showAllFacetItems defaults to null/false; zero-count items must be filtered out.

        List<TurSNSiteSearchFacetBean> result = renderer.responseFacet(
                context(), site, List.of(), facetMap, results);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getFacets()).hasSize(1);
        assertThat(result.getFirst().getFacets().getFirst().getLabel()).isEqualTo("books");
    }

    /**
     * T809 / §LVI.2 — an auto-provisioned crawl/feed facet field has no locale label
     * rows <em>and</em> a null {@code facetName}, which used to render a blank group
     * header next to a fully populated facet.
     */
    @Test
    void responseFacet_groupLabelFallsBackToHumanizedFieldNameWhenNothingIsConfigured() {
        List<TurSNSiteSearchFacetBean> result = renderFacet(
                labelledFacetMap("contextWindow", null, null));

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getLabel().getText()).isEqualTo("Context Window");
    }

    @Test
    void responseFacet_groupLabelUsesFacetNameWhenThereIsNoLocaleLabel() {
        List<TurSNSiteSearchFacetBean> result = renderFacet(
                labelledFacetMap("kind", "Model Type", null));

        assertThat(result.getFirst().getLabel().getText()).isEqualTo("Model Type");
    }

    @Test
    void responseFacet_groupLabelPrefersTheLocaleMatchedLabel() {
        List<TurSNSiteSearchFacetBean> result = renderFacet(
                labelledFacetMap("kind", "Model Type", "Kind (en_US)"));

        assertThat(result.getFirst().getLabel().getText()).isEqualTo("Kind (en_US)");
    }

    @Test
    void responseFacet_groupLabelSkipsABlankLocaleLabel() {
        List<TurSNSiteSearchFacetBean> result = renderFacet(
                labelledFacetMap("kind", "Model Type", "  "));

        assertThat(result.getFirst().getLabel().getText()).isEqualTo("Model Type");
    }

    @Test
    void responseFacet_groupLabelFallsBackToHumanizedNameWhenBothLabelSourcesAreBlank() {
        List<TurSNSiteSearchFacetBean> result = renderFacet(
                labelledFacetMap("pricing_inputPer1M", "  ", null));

        assertThat(result.getFirst().getLabel().getText()).isEqualTo("Pricing Input Per 1M");
    }

    @Test
    void facetInFilterQuery_staysVisibleWhenSiteItemTypeIsOr() {
        site.setFacetItemType(TurSNSiteFacetFieldEnum.OR);
        Map<String, TurSNSiteFieldExtDto> facetMap = singleFacetMap("category", true);
        // AND-OR on an applied facet re-queries it without its own filter; an engine with
        // nothing to add leaves the facet the main search returned.
        when(searchEnginePluginFactory.getPluginForSeInstance(any()))
                .thenReturn(org.mockito.Mockito.mock(com.viglet.turing.searchengine.TurSearchEnginePlugin.class));

        List<TurSNSiteSearchFacetBean> result = renderer.responseSecondaryFacet(
                contextWithFilters(List.of("category:books")), site, List.of("category"),
                facetMap, resultsWithFacet("category", "books", 5));

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getFacets().getFirst().isSelected()).isTrue();
    }

    /** T1457 — a drill-down the engine fails is counted from the search, not a 500. */
    @Test
    void facetInFilterQuery_aFailingDrillDownKeepsTheSearchsFacet() {
        site.setFacetItemType(TurSNSiteFacetFieldEnum.OR);
        Map<String, TurSNSiteFieldExtDto> facetMap = singleFacetMap("category", true);
        var plugin = org.mockito.Mockito.mock(com.viglet.turing.searchengine.TurSearchEnginePlugin.class);
        when(plugin.retrieveFacetResults(any(), any()))
                .thenThrow(new org.apache.lucene.search.IndexSearcher.TooManyClauses());
        when(searchEnginePluginFactory.getPluginForSeInstance(any())).thenReturn(plugin);

        List<TurSNSiteSearchFacetBean> result = renderer.responseSecondaryFacet(
                contextWithFilters(List.of("category:books")), site, List.of("category"),
                facetMap, resultsWithFacet("category", "books", 5));

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getFacets().getFirst().isSelected()).isTrue();
    }

    @Test
    void facetInFilterQuery_fieldItemTypeAndOverridesSiteOr() {
        site.setFacetType(TurSNSiteFacetFieldEnum.AND);
        site.setFacetItemType(TurSNSiteFacetFieldEnum.OR);
        Map<String, TurSNSiteFieldExtDto> facetMap = singleFacetMap("category", true);
        facetMap.get("category").setFacetType(TurSNSiteFacetFieldEnum.AND);
        facetMap.get("category").setFacetItemType(TurSNSiteFacetFieldEnum.AND);
        TurSEResults results = resultsWithFacet("category", "books", 5);
        TurSNSiteSearchContext ctx = contextWithFilters(List.of("category:books"));

        List<TurSNSiteSearchFacetBean> legacy = renderer.responseSecondaryFacet(
                ctx, site, List.of("category"), facetMap, results);
        List<TurSNSiteSearchFacetBean> structured = renderer.responseStructuredSecondaryFacet(
                ctx, site, List.of("category"), facetMap, results);

        assertThat(legacy).isEmpty();
        assertThat(structured).extracting(TurSNSiteSearchFacetBean::getName)
                .containsExactly("category");
    }

    // ---- helpers ---------------------------------------------------------

    /** Renders the main facets for the single facet field declared in {@code facetMap}. */
    private List<TurSNSiteSearchFacetBean> renderFacet(
            Map<String, TurSNSiteFieldExtDto> facetMap) {
        String fieldName = facetMap.keySet().iterator().next();
        return renderer.responseFacet(context(), site, List.of(), facetMap,
                resultsWithFacet(fieldName, "CHAT", 3));
    }

    /**
     * A one-field facet map with an explicit {@code facetName} (the non-localized
     * label) and, when {@code localeLabel} is non-null, one {@code en_US} label row.
     */
    private Map<String, TurSNSiteFieldExtDto> labelledFacetMap(String name, String facetName,
            String localeLabel) {
        TurSNSiteFieldExtDto dto = new TurSNSiteFieldExtDto();
        dto.setName(name);
        dto.setFacetName(facetName);
        dto.setSecondaryFacet(false);
        dto.setFacetLocales(localeLabel == null ? Collections.emptySet()
                : Set.of(TurSNSiteFieldExtFacet.builder().locale(Locale.US).label(localeLabel)
                        .build()));
        Map<String, TurSNSiteFieldExtDto> map = new HashMap<>();
        map.put(name, dto);
        return map;
    }

    private TurSNSiteSearchContext context() {
        TurSNSearchParams searchParams = new TurSNSearchParams();
        searchParams.setQ("*");
        searchParams.setLocale(Locale.US);
        TurSNSitePostParamsBean post = new TurSNSitePostParamsBean();
        return new TurSNSiteSearchContext("site", new TurSNConfig(),
                new TurSEParameters(searchParams, post), Locale.US,
                URI.create("http://localhost/search"), post);
    }

    private TurSNSiteSearchContext contextWithFilters(List<String> filters) {
        TurSNSearchParams searchParams = new TurSNSearchParams();
        searchParams.setQ("*");
        searchParams.setLocale(Locale.US);
        TurSNSitePostParamsBean post = new TurSNSitePostParamsBean();
        TurSEParameters params = new TurSEParameters(searchParams, post);
        params.getTurSNFilterParams().setDefaultValues(filters);
        return new TurSNSiteSearchContext("site", new TurSNConfig(), params, Locale.US,
                URI.create("http://localhost/search"), post);
    }

    private Map<String, TurSNSiteFieldExtDto> singleFacetMap(String name, boolean secondary) {
        TurSNSiteFieldExtDto dto = new TurSNSiteFieldExtDto();
        dto.setName(name);
        dto.setFacetName(name);
        dto.setSecondaryFacet(secondary);
        dto.setFacetLocales(Collections.emptySet());
        Map<String, TurSNSiteFieldExtDto> map = new HashMap<>();
        map.put(name, dto);
        return map;
    }

    private TurSEResults resultsWithFacet(String facetName, String value, int count) {
        return resultsWithFacetMulti(facetName, Map.of(value, count));
    }

    private TurSEResults resultsWithFacetMulti(String facetName, Map<String, Integer> items) {
        TurSEFacetResult facet = new TurSEFacetResult();
        facet.setFacet(facetName);
        items.forEach((value, count) -> facet.add(value, new TurSEFacetResultAttr(value, count)));
        List<TurSEFacetResult> list = new ArrayList<>();
        list.add(facet);
        return TurSEResults.builder().facetResults(list).build();
    }
}
