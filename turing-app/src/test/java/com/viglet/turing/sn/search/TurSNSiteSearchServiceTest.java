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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.net.URI;
import java.security.Principal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.sn.TurSNConfig;
import com.viglet.turing.commons.sn.bean.TurSNSearchLatestRequestBean;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.commons.sn.bean.TurSNSitePostParamsBean;
import com.viglet.turing.commons.sn.bean.TurSNSiteSearchBean;
import com.viglet.turing.commons.sn.search.TurSNFilterQueryOperator;
import com.viglet.turing.commons.sn.search.TurSNSearchCacheKey;
import com.viglet.turing.commons.sn.search.TurSNSiteSearchContext;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.locale.TurSNSiteLocale;
import com.viglet.turing.sn.TurSNSearchProcess;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshot;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshotService;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Unit tests for TurSNSiteSearchService. The service now reads site
 * configuration through {@link TurSNSiteSearchSnapshotService}, so all DB
 * dependencies collapse to one mock that returns a pre-built snapshot.
 *
 * @author Alexandre Oliveira
 * @since 2026.2.4
 */
@ExtendWith(MockitoExtension.class)
class TurSNSiteSearchServiceTest {

    private static TurSNSiteSearchSnapshot snapshot(String name, boolean hasHl,
            List<TurSNSiteSearchSnapshot.LocaleView> locales) {
        TurSNSite site = new TurSNSite();
        site.setId("site-id");
        site.setName(name);
        site.setHl(1);
        return new TurSNSiteSearchSnapshot(view(site), null, "solr", hasHl,
                List.of(), Set.of(), Map.of(), Map.of(), locales, List.of());
    }

    private static TurSNSiteSearchSnapshot.LocaleView locale(Locale language, int position) {
        return new TurSNSiteSearchSnapshot.LocaleView(language, "core", position);
    }

    @Test
    void testExecuteSearchReturnsOkResponse() {
        TurSNSearchProcess searchProcess = mock(TurSNSearchProcess.class);
        TurSNSiteSearchCachedAPI cacheApi = mock(TurSNSiteSearchCachedAPI.class);
        TurSNSiteSearchSnapshotService snapshots = mock(TurSNSiteSearchSnapshotService.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(searchProcess, cacheApi, snapshots);
        TurSNSiteSearchContext context = mock(TurSNSiteSearchContext.class);
        TurSNSiteSearchBean expected = new TurSNSiteSearchBean();

        when(searchProcess.search(context)).thenReturn(expected);

        ResponseEntity<TurSNSiteSearchBean> response = service.executeSearch(context);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(expected);
        verify(searchProcess).search(context);
    }

    @Test
    void testExecuteSearchWithCacheUsesCacheKey() {
        TurSNSearchProcess searchProcess = mock(TurSNSearchProcess.class);
        TurSNSiteSearchCachedAPI cacheApi = mock(TurSNSiteSearchCachedAPI.class);
        TurSNSiteSearchSnapshotService snapshots = mock(TurSNSiteSearchSnapshotService.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(searchProcess, cacheApi, snapshots);
        TurSNConfig config = new TurSNConfig();
        TurSNSearchParams params = new TurSNSearchParams();
        params.setQ("java");
        params.setLocale(Locale.US);
        TurSNSiteSearchContext context = new TurSNSiteSearchContext("site", config,
                new TurSEParameters(params), Locale.US, URI.create("http://example.com"));
        TurSNSiteSearchBean expected = new TurSNSiteSearchBean();
        // T858 — the key is derived from the context, never from the transport.
        String key = TurSNSearchCacheKey.of(context);

        when(cacheApi.searchCached(key, context)).thenReturn(expected);

        ResponseEntity<TurSNSiteSearchBean> response = service.executeSearchWithCache(context);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(expected);
        verify(cacheApi).searchCached(key, context);
        // T1397 — recorded here, so a cache hit is counted as well as a miss.
        verify(searchProcess).recordSearch(context, expected);
    }

    /** T1397 — two identical searches through the cache are two searches in the metrics. */
    @Test
    void testEverySearchThroughTheCacheIsRecordedHitOrMiss() {
        TurSNSearchProcess searchProcess = mock(TurSNSearchProcess.class);
        TurSNSiteSearchCachedAPI cacheApi = mock(TurSNSiteSearchCachedAPI.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(searchProcess, cacheApi,
                mock(TurSNSiteSearchSnapshotService.class));
        TurSNSearchParams params = new TurSNSearchParams();
        params.setQ("java");
        TurSNSiteSearchContext context = new TurSNSiteSearchContext("site", new TurSNConfig(),
                new TurSEParameters(params), Locale.US, URI.create("http://example.com"));
        TurSNSiteSearchBean cached = new TurSNSiteSearchBean();
        when(cacheApi.searchCached(anyString(), any(TurSNSiteSearchContext.class))).thenReturn(cached);

        service.executeSearchWithCache(context);
        service.executeSearchWithCache(context);

        verify(searchProcess, times(2)).recordSearch(context, cached);
    }

    @Test
    void testSetSearchParamsAppliesNonNullValues() {
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), mock(TurSNSiteSearchSnapshotService.class));
        TurSNSearchParams params = new TurSNSearchParams();

        service.setSearchParams(params, List.of("fq"), List.of("fqAnd"), List.of("fqOr"),
                TurSNFilterQueryOperator.AND, TurSNFilterQueryOperator.OR, Locale.CANADA);

        assertThat(params.getFq()).containsExactly("fq");
        assertThat(params.getFqAnd()).containsExactly("fqAnd");
        assertThat(params.getFqOr()).containsExactly("fqOr");
        assertThat(params.getFqOp()).isEqualTo(TurSNFilterQueryOperator.AND);
        assertThat(params.getFqiOp()).isEqualTo(TurSNFilterQueryOperator.OR);
        assertThat(params.getLocale()).isEqualTo(Locale.CANADA);
    }

    @Test
    void testDetermineLocalePrefersPostLocale() {
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), mock(TurSNSiteSearchSnapshotService.class));
        TurSNSitePostParamsBean postParams = new TurSNSitePostParamsBean();
        postParams.setLocale("pt_BR");

        assertThat(service.determineLocale(postParams, Locale.US)).hasToString("pt_BR");
    }

    @Test
    void testDetermineLocaleFallsBackToRequestLocale() {
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), mock(TurSNSiteSearchSnapshotService.class));
        TurSNSitePostParamsBean postParams = new TurSNSitePostParamsBean();

        assertThat(service.determineLocale(postParams, Locale.UK)).isEqualTo(Locale.UK);
    }

    @Test
    void testIsLatestImpersonateReturnsRequestUserId() {
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), mock(TurSNSiteSearchSnapshotService.class));
        TurSNSearchLatestRequestBean bean = new TurSNSearchLatestRequestBean();
        bean.setUserId("impersonated");
        Principal principal = () -> "principal";

        assertThat(service.isLatestImpersonate(Optional.of(bean), principal)).isEqualTo("impersonated");
    }

    @Test
    void testIsLatestImpersonateFallsBackToPrincipal() {
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), mock(TurSNSiteSearchSnapshotService.class));
        Principal principal = () -> "principal";

        assertThat(service.isLatestImpersonate(Optional.empty(), principal)).isEqualTo("principal");
    }

    @Test
    void testExecuteGetSearchUsesCacheWhenEnabled() throws Exception {
        TurSNSearchProcess searchProcess = mock(TurSNSearchProcess.class);
        TurSNSiteSearchCachedAPI cacheApi = mock(TurSNSiteSearchCachedAPI.class);
        TurSNSiteSearchSnapshotService snapshots = mock(TurSNSiteSearchSnapshotService.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(searchProcess, cacheApi, snapshots);
        Field field = TurSNSiteSearchService.class.getDeclaredField("searchCacheEnabled");
        field.setAccessible(true);
        field.set(service, true);

        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRequestURL()).thenReturn(new StringBuffer("http://example.com/api"));

        TurSNSearchParams params = new TurSNSearchParams();
        params.setQ("hello");
        params.setLocale(Locale.US);
        when(snapshots.getSnapshot("site", null)).thenReturn(Optional.of(snapshot("site", false, List.of())));
        TurSNSiteSearchBean expected = new TurSNSiteSearchBean();
        when(cacheApi.searchCached(anyString(), any(TurSNSiteSearchContext.class)))
                .thenReturn(expected);

        ResponseEntity<TurSNSiteSearchBean> response = service.executeGetSearch(params, request, "site");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(expected);
        // T858 — the key describes the effective parameters, not the transport:
        // this request carries no query string at all, and the key is still
        // specific to the search that ran.
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(cacheApi).searchCached(key.capture(), any(TurSNSiteSearchContext.class));
        assertThat(key.getValue()).contains("site=site").contains("q=hello")
                .contains("locale=en_US");
    }

    @Test
    void testNotFoundResponseReturns404() {
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), mock(TurSNSiteSearchSnapshotService.class));

        ResponseEntity<Object> response = service.notFoundResponse();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNull();
    }

    @Test
    void testHasSiteHLFieldsReturnsTrueWhenSnapshotReportsTrue() {
        TurSNSiteSearchSnapshotService snapshots = mock(TurSNSiteSearchSnapshotService.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), snapshots);
        when(snapshots.getSnapshot("site", null)).thenReturn(Optional.of(snapshot("site", true, List.of())));

        assertThat(service.hasSiteHLFields("site")).isTrue();
    }

    @Test
    void testHasSiteHLFieldsReturnsFalseWhenSnapshotReportsFalseOrMissing() {
        TurSNSiteSearchSnapshotService snapshots = mock(TurSNSiteSearchSnapshotService.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), snapshots);
        when(snapshots.getSnapshot("missing", null)).thenReturn(Optional.empty());

        assertThat(service.hasSiteHLFields("missing")).isFalse();
    }

    @Test
    void testResolveDefaultLocaleReturnsFirstLocale() {
        TurSNSiteSearchSnapshotService snapshots = mock(TurSNSiteSearchSnapshotService.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), snapshots);
        when(snapshots.getSnapshot("site", null)).thenReturn(Optional.of(
                snapshot("site", false, List.of(locale(Locale.US, 0), locale(Locale.CANADA, 1)))));

        assertThat(service.resolveDefaultLocale("site")).isEqualTo(Locale.US);
    }

    @Test
    void testResolveDefaultLocaleReturnsNullWhenSiteMissing() {
        TurSNSiteSearchSnapshotService snapshots = mock(TurSNSiteSearchSnapshotService.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), snapshots);
        when(snapshots.getSnapshot("missing", null)).thenReturn(Optional.empty());

        assertThat(service.resolveDefaultLocale("missing")).isNull();
    }

    /** T1189 — both spellings of an indexed locale resolve to it. */
    @Test
    void testResolveIndexedLocaleKeepsAnIndexedLocaleInEitherSpelling() {
        TurSNSearchProcess searchProcess = mock(TurSNSearchProcess.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(searchProcess,
                mock(TurSNSiteSearchCachedAPI.class), mock(TurSNSiteSearchSnapshotService.class));
        when(searchProcess.existsByTurSNSiteAndLanguage("site", Locale.US)).thenReturn(true);

        assertThat(service.resolveIndexedLocale("en_US", "site")).isEqualTo(Locale.US);
        assertThat(service.resolveIndexedLocale("en-US", "site")).isEqualTo(Locale.US);
    }

    /** T1189 — {@code en} on an {@code en_US} site, or no locale at all, reads the site default. */
    @Test
    void testResolveIndexedLocaleFallsBackToTheSiteDefault() {
        TurSNSearchProcess searchProcess = mock(TurSNSearchProcess.class);
        TurSNSiteSearchSnapshotService snapshots = mock(TurSNSiteSearchSnapshotService.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(searchProcess,
                mock(TurSNSiteSearchCachedAPI.class), snapshots);
        when(snapshots.getSnapshot("site", null)).thenReturn(Optional.of(
                snapshot("site", false, List.of(locale(Locale.US, 0)))));
        when(searchProcess.existsByTurSNSiteAndLanguage("site", Locale.ENGLISH)).thenReturn(false);
        when(searchProcess.existsByTurSNSiteAndLanguage("site", Locale.US)).thenReturn(true);

        assertThat(service.resolveIndexedLocale("en", "site")).isEqualTo(Locale.US);
        assertThat(service.resolveIndexedLocale(null, "site")).isEqualTo(Locale.US);
        assertThat(service.resolveIndexedLocale("not a locale", "site")).isEqualTo(Locale.US);
    }

    @Test
    void testGetTurSNConfigEnablesHlOnlyWhenSnapshotHasHlFields() {
        TurSNSiteSearchSnapshotService snapshots = mock(TurSNSiteSearchSnapshotService.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), snapshots);
        when(snapshots.getSnapshot("site", null)).thenReturn(Optional.of(snapshot("site", true, List.of())));

        TurSNConfig config = service.getTurSNConfig("site");

        assertThat(config.isHlEnabled()).isTrue();
    }

    @Test
    void testExecutePostSearchUsesCacheAndUpdatesLocale() throws Exception {
        TurSNSearchProcess searchProcess = mock(TurSNSearchProcess.class);
        TurSNSiteSearchCachedAPI cacheApi = mock(TurSNSiteSearchCachedAPI.class);
        TurSNSiteSearchSnapshotService snapshots = mock(TurSNSiteSearchSnapshotService.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(searchProcess, cacheApi, snapshots);
        Field field = TurSNSiteSearchService.class.getDeclaredField("searchCacheEnabled");
        field.setAccessible(true);
        field.set(service, true);

        TurSNSearchParams params = new TurSNSearchParams();
        TurSNSitePostParamsBean postParams = new TurSNSitePostParamsBean();
        postParams.setLocale("pt_BR");
        postParams.setTargetingRules(List.of("role:admin"));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/sn/site/search");
        when(snapshots.getSnapshot("site", null)).thenReturn(Optional.of(snapshot("site", false, List.of())));
        ResponseEntity<TurSNSiteSearchBean> expected = new ResponseEntity<>(new TurSNSiteSearchBean(), HttpStatus.OK);

        when(searchProcess.requestTargetingRules(postParams.getTargetingRules()))
                .thenReturn(List.of("role:\"admin\""));
        TurSNSiteSearchService spyService = org.mockito.Mockito.spy(service);
        doReturn(expected).when(spyService).executeSearchWithCache(any(TurSNSiteSearchContext.class));

        ResponseEntity<TurSNSiteSearchBean> response = spyService.executePostSearch(params, postParams, request, "site");

        assertThat(response).isSameAs(expected);
        assertThat(params.getLocale()).hasToString("pt_BR");
        assertThat(postParams.getTargetingRules()).containsExactly("role:\"admin\"");
        verify(searchProcess).requestTargetingRules(List.of("role:admin"));
    }

    private static com.viglet.turing.sn.snapshot.TurSNSiteSearchSiteView view(
            com.viglet.turing.sn.persistence.model.TurSNSite site) {
        return com.viglet.turing.sn.snapshot.TurSNSiteSearchSiteView.from(site, "solr");
    }

    // ---- T1195: an authenticated GET search may stay out of the site's metrics ----

    private static boolean counted(String populateMetrics, Principal principal) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/sn/site/search");
        if (populateMetrics != null) {
            request.setParameter(TurSNSiteSearchService.POPULATE_METRICS, populateMetrics);
        }
        request.setUserPrincipal(principal);
        TurSNSiteSearchContext context = new TurSNSiteSearchContext("site", null, null, Locale.US, null);
        TurSNSiteSearchService.applyMetricsOptOut(context, request);
        return context.getTurSNSitePostParamsBean() == null
                || context.getTurSNSitePostParamsBean().isPopulateMetrics();
    }

    @Test
    void anAuthenticatedGetSearchCanStayOutOfTheMetrics() {
        Principal key = () -> "connector";

        assertThat(counted("false", key)).isFalse();
        assertThat(counted("FALSE", key)).isFalse();
        assertThat(counted("true", key)).isTrue();
        assertThat(counted(null, key)).isTrue();
    }

    @Test
    void anAnonymousGetSearchIsAlwaysCounted() {
        assertThat(counted("false", null)).isTrue();
    }

    // ---- T1388: a GET search says where it came from ----

    private static TurSNSiteSearchContext withOrigin(String origin) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/sn/site/search");
        if (origin != null) {
            request.setParameter("origin", origin);
        }
        TurSNSiteSearchContext context = new TurSNSiteSearchContext("site", null, null, Locale.US, null);
        TurSNSiteSearchService.applyOrigin(context, request);
        return context;
    }

    @Test
    void aGetSearchCarriesItsOriginToTheMetric() {
        assertThat(withOrigin(" 404 ").getTurSNSitePostParamsBean().getOrigin()).isEqualTo("404");
        assertThat(withOrigin(null).getTurSNSitePostParamsBean().getOrigin()).isNull();
        assertThat(withOrigin("<b>404</b>").getTurSNSitePostParamsBean().getOrigin()).isNull();
    }

    @Test
    void aPostNativeSearchCarriesItsOriginFromTheQueryString() {
        TurSNSearchProcess searchProcess = mock(TurSNSearchProcess.class);
        TurSNSiteSearchService service = new TurSNSiteSearchService(searchProcess,
                mock(TurSNSiteSearchCachedAPI.class), mock(TurSNSiteSearchSnapshotService.class));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/sn/site/search/query");
        request.setParameter("origin", "404");
        TurSNSearchParams params = new TurSNSearchParams();
        params.setLocale(Locale.US);

        TurSNSiteSearchContext context = service.publicPostSearchContext(new com.viglet.turing.commons.sn.bean.TurSNSearchRequest(), params,
                request, "site");

        assertThat(context.getTurSNSitePostParamsBean().getOrigin()).isEqualTo("404");
    }

    // ---- T1392: the origin in the structured body, as a stale SDK sends it ----

    private static String postOrigin(String query, String body) {
        TurSNSiteSearchService service = new TurSNSiteSearchService(mock(TurSNSearchProcess.class),
                mock(TurSNSiteSearchCachedAPI.class), mock(TurSNSiteSearchSnapshotService.class));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/sn/site/search/query");
        if (query != null) {
            request.setParameter("origin", query);
        }
        com.viglet.turing.commons.sn.bean.TurSNSearchRequest searchRequest =
                new com.viglet.turing.commons.sn.bean.TurSNSearchRequest();
        searchRequest.setOrigin(body);
        TurSNSearchParams params = new TurSNSearchParams();
        params.setLocale(Locale.US);
        return service.publicPostSearchContext(searchRequest, params, request, "site")
                .getTurSNSitePostParamsBean().getOrigin();
    }

    @Test
    void aPostNativeSearchCarriesAnOriginSentInTheBody() {
        assertThat(postOrigin(null, " 404 ")).isEqualTo("404");
    }

    @Test
    void theQueryStringOriginWinsOverTheBody() {
        assertThat(postOrigin("404", "home")).isEqualTo("404");
        assertThat(postOrigin("<b>", "home")).isEqualTo("home");
    }

    @Test
    void aBodyOriginThatIsNotATagIsIgnored() {
        assertThat(postOrigin(null, "<script>")).isNull();
        assertThat(postOrigin(null, null)).isNull();
    }
}
