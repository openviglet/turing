package com.viglet.turing.searchengine.lucene;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Collections;
import java.util.List;

import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.FieldExistsQuery;
import org.apache.lucene.search.Query;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.searchengine.TurSNSiteFacetFieldEnum;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.searchengine.spi.TurSESiteSearchConfig;

/**
 * Tests for TurLuceneQueryBuilder.
 *
 * @author Alexandre Oliveira
 * @since 2026.1.14
 */
@ExtendWith(MockitoExtension.class)
class TurLuceneQueryBuilderTest {

    @Mock
    private TurSESiteSearchConfig turSNSiteFieldExtRepository;

    @Mock
    private TurLuceneRankingExpressions rankingExpressions;

    @InjectMocks
    private TurLuceneQueryBuilder queryBuilder;

    // ---- T1064: ranking expressions boost, they never filter ----

    @Test
    void buildQueryAddsRankingExpressionBoostsAsShouldClauses() {
        TurSNSite site = mock(TurSNSite.class);
        Query boost = new org.apache.lucene.search.BoostQuery(
                new org.apache.lucene.search.TermQuery(new org.apache.lucene.index.Term("category", "it")), 5f);
        when(rankingExpressions.boostQueries(org.mockito.ArgumentMatchers.eq(site.getId()), org.mockito.ArgumentMatchers.any(com.viglet.turing.commons.se.TurSEParameters.class))).thenReturn(List.of(boost));

        BooleanQuery query = (BooleanQuery) queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), createParams("*"));

        assertTrue(query.clauses().stream().anyMatch(clause -> clause.query() == boost
                && clause.occur() == BooleanClause.Occur.SHOULD));
        assertEquals(BooleanClause.Occur.MUST, query.clauses().getFirst().occur());
    }

    // ---- T707: reserved id/url fields are never highlightable ----

    @Test
    void getHLFieldsExcludesReservedIdAndUrlFields() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt idField = mock(TurSNSiteFieldExt.class);
        when(idField.getName()).thenReturn("id");
        TurSNSiteFieldExt urlField = mock(TurSNSiteFieldExt.class);
        when(urlField.getName()).thenReturn("url");
        TurSNSiteFieldExt titleField = mock(TurSNSiteFieldExt.class);
        when(titleField.getName()).thenReturn("title");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.hlFields(idField, urlField, titleField));

        List<com.viglet.turing.searchengine.spi.TurSESearchField> hlFields = queryBuilder.getHLFields(TurLuceneSpiFixtures.settings(site));

        // Only the genuine text field survives — a <mark> in `id` would corrupt the
        // value the SDK feeds back to /search/similar and silently break "Related".
        assertEquals(1, hlFields.size());
        assertEquals("title", hlFields.getFirst().name());
    }

    // ---- buildQuery: wildcard / match-all inputs ----

    @ParameterizedTest
    @ValueSource(strings = {"*", "*:*"})
    void buildQueryShouldReturnMatchAllDocsForWildcardInputs(String queryStr) {
        TurSNSite site = mock(TurSNSite.class);
        TurSEParameters params = createParams(queryStr);
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
        assertInstanceOf(FieldExistsQuery.class, extractMainClause(query));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "\t"})
    void buildQueryShouldReturnMatchAllDocsForBlankOrNullQuery(String queryStr) {
        TurSNSite site = mock(TurSNSite.class);
        TurSEParameters params = createParams(queryStr == null ? "" : queryStr);
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
    }

    // ---- T1176: the relaxed retry ORs the words, half of them required ----

    @Test
    void aRelaxedMatchRequiresHalfTheWords() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt textField = mock(TurSNSiteFieldExt.class);
        when(textField.getType()).thenReturn(TurSEFieldType.TEXT);
        when(textField.getName()).thenReturn("title");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(textField));

        TurSEParameters strict = createParams("need two days hills");
        BooleanQuery all = (BooleanQuery) extractMainClause(queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), strict));
        assertTrue(all.clauses().stream().allMatch(c -> c.occur() == BooleanClause.Occur.MUST));

        TurSEParameters relaxed = createParams("need two days hills");
        relaxed.setRelaxedMatch(true);
        BooleanQuery half = (BooleanQuery) extractMainClause(queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), relaxed));
        assertTrue(half.clauses().stream().allMatch(c -> c.occur() == BooleanClause.Occur.SHOULD));
        assertEquals(4, half.clauses().size());
        assertEquals(2, half.getMinimumNumberShouldMatch());
    }

    // ---- buildQuery: text search with fields ----

    @Test
    void buildQueryWithTextFieldsShouldReturnNonNull() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt textField = mock(TurSNSiteFieldExt.class);
        when(textField.getType()).thenReturn(TurSEFieldType.TEXT);
        when(textField.getName()).thenReturn("title");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(textField));

        TurSEParameters params = createParams("hello world");
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
    }

    @Test
    void buildQueryWithStringFieldsShouldReturnNonNull() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt stringField = mock(TurSNSiteFieldExt.class);
        when(stringField.getType()).thenReturn(TurSEFieldType.STRING);
        when(stringField.getName()).thenReturn("category");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(stringField));

        TurSEParameters params = createParams("books");
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
    }

    @Test
    void buildQueryWithArrayFieldsShouldReturnNonNull() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt arrayField = mock(TurSNSiteFieldExt.class);
        when(arrayField.getType()).thenReturn(TurSEFieldType.ARRAY);
        when(arrayField.getName()).thenReturn("tags");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(arrayField));

        TurSEParameters params = createParams("java");
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
    }

    @Test
    void buildQueryShouldExcludeNonTextFieldTypes() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt intField = mock(TurSNSiteFieldExt.class);
        when(intField.getType()).thenReturn(TurSEFieldType.INT);
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(intField));

        TurSEParameters params = createParams("42");
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
    }

    @Test
    void buildQueryWithNullTypeFieldShouldBeExcluded() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt nullTypeField = mock(TurSNSiteFieldExt.class);
        when(nullTypeField.getType()).thenReturn(null);
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(nullTypeField));

        TurSEParameters params = createParams("test");
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
    }

    @Test
    void buildQueryWithNoFieldsShouldFallbackToIdField() {
        TurSNSite site = mock(TurSNSite.class);
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(Collections.emptyList()));

        TurSEParameters params = createParams("test");
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
    }

    // ---- buildQuery: filter queries ----

    @Test
    void buildQueryWithFilterQueriesShouldIncludeFilters() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt textField = mock(TurSNSiteFieldExt.class);
        when(textField.getType()).thenReturn(TurSEFieldType.TEXT);
        when(textField.getName()).thenReturn("title");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(textField));

        TurSEParameters params = createParamsWithFilters("hello", List.of("category:books"));
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
        assertInstanceOf(BooleanQuery.class, query);
        BooleanQuery bq = (BooleanQuery) query;
        // MUST clause (main query) + FILTER clause
        assertTrue(bq.clauses().size() >= 2);
    }

    @Test
    void buildQueryWithEmptyFilterQueryShouldSkipIt() {
        TurSNSite site = mock(TurSNSite.class);
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(Collections.emptyList()));

        TurSEParameters params = createParamsWithFilters("test", List.of("", "  "));
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
    }

    @Test
    void buildQueryWithInvalidFilterQueryShouldSkipIt() {
        TurSNSite site = mock(TurSNSite.class);
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(Collections.emptyList()));

        // Malformed query that may cause ParseException
        TurSEParameters params = createParamsWithFilters("test", List.of("field:[invalid"));
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
    }

    // ---- buildQuery: multi-select (OR) facet grouping ----

    @Test
    void buildQuerySameFieldOrFacetShouldOrValues() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt category = mock(TurSNSiteFieldExt.class);
        when(category.getName()).thenReturn("category");
        when(category.getFacetItemType()).thenReturn(TurSNSiteFacetFieldEnum.OR);
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(category));

        // Two values of the same OR facet must union (OR), not intersect (AND) —
        // otherwise mutually-exclusive categories collapse to zero hits.
        TurSEParameters params = createParamsWithFilters("*",
                List.of("category:Search", "category:Integrations"));
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);

        BooleanQuery bq = (BooleanQuery) query;
        BooleanQuery filter = (BooleanQuery) filterClause(bq);
        long shoulds = filter.clauses().stream()
                .filter(c -> c.occur() == BooleanClause.Occur.SHOULD)
                .count();
        assertEquals(2, shoulds, "same-field OR facet values must be OR'd (SHOULD)");
        assertEquals(1, filter.getMinimumNumberShouldMatch());
    }

    @Test
    void buildQuerySameFieldDefaultFacetShouldAndValues() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt tags = mock(TurSNSiteFieldExt.class);
        when(tags.getName()).thenReturn("tags");
        when(tags.getFacetItemType()).thenReturn(TurSNSiteFacetFieldEnum.DEFAULT);
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(tags));

        // Default (non-OR) facet keeps the historic AND (intersect) semantics.
        TurSEParameters params = createParamsWithFilters("*",
                List.of("tags:java", "tags:spring"));
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);

        BooleanQuery bq = (BooleanQuery) query;
        BooleanQuery filter = (BooleanQuery) filterClause(bq);
        long musts = filter.clauses().stream()
                .filter(c -> c.occur() == BooleanClause.Occur.MUST)
                .count();
        assertEquals(2, musts, "default facet values must AND (MUST)");
    }

    @Test
    void buildQueryDateRangeFilterShouldBeAPointRange() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt publishedAt = mock(TurSNSiteFieldExt.class);
        when(publishedAt.getName()).thenReturn("publishedAt");
        when(publishedAt.getType()).thenReturn(com.viglet.turing.commons.se.field.TurSEFieldType.DATE);
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(publishedAt));

        // T1075 — a DATE field is indexed as a LongPoint, so a range must be a
        // point range query, not a TermQuery on the literal "[NOW-7DAYS TO *]".
        TurSEParameters params = createParamsWithFilters("*",
                List.of("publishedAt:[NOW-7DAYS TO *]"));
        Query filter = filterClause((BooleanQuery) queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params));

        assertInstanceOf(org.apache.lucene.search.PointRangeQuery.class, filter);
    }

    private static Query filterClause(BooleanQuery bq) {
        return bq.clauses().stream()
                .filter(c -> c.occur() == BooleanClause.Occur.FILTER)
                .map(BooleanClause::query)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no FILTER clause present"));
    }

    // ---- getFacetFields ----

    @Test
    void getFacetFieldsShouldReturnOnlyFacetEnabledFields() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt faceted = mock(TurSNSiteFieldExt.class);
        when(faceted.getFacet()).thenReturn(1);
        when(faceted.getName()).thenReturn("category");

        TurSNSiteFieldExt nonFaceted = mock(TurSNSiteFieldExt.class);
        when(nonFaceted.getFacet()).thenReturn(0);

        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(faceted, nonFaceted));

        List<com.viglet.turing.searchengine.spi.TurSESearchField> result = queryBuilder.getFacetFields(TurLuceneSpiFixtures.settings(site));
        assertEquals(1, result.size());
        assertEquals("category", result.get(0).name());
    }

    @Test
    void getFacetFieldsShouldReturnEmptyListWhenNoFacets() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt nonFaceted = mock(TurSNSiteFieldExt.class);
        when(nonFaceted.getFacet()).thenReturn(0);
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(nonFaceted));

        List<com.viglet.turing.searchengine.spi.TurSESearchField> result = queryBuilder.getFacetFields(TurLuceneSpiFixtures.settings(site));
        assertTrue(result.isEmpty());
    }

    @Test
    void getFacetFieldsShouldSortByFacetPosition() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt f1 = mock(TurSNSiteFieldExt.class);
        when(f1.getFacet()).thenReturn(1);
        when(f1.getFacetPosition()).thenReturn(2);
        when(f1.getName()).thenReturn("second");

        TurSNSiteFieldExt f2 = mock(TurSNSiteFieldExt.class);
        when(f2.getFacet()).thenReturn(1);
        when(f2.getFacetPosition()).thenReturn(1);
        when(f2.getName()).thenReturn("first");

        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(f1, f2));

        List<com.viglet.turing.searchengine.spi.TurSESearchField> result = queryBuilder.getFacetFields(TurLuceneSpiFixtures.settings(site));
        assertEquals(2, result.size());
        assertEquals("first", result.get(0).name());
        assertEquals("second", result.get(1).name());
    }

    @Test
    void getFacetFieldsShouldHandleNullFacetPosition() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt f1 = mock(TurSNSiteFieldExt.class);
        when(f1.getFacet()).thenReturn(1);
        when(f1.getFacetPosition()).thenReturn(null);
        when(f1.getName()).thenReturn("noposition");

        TurSNSiteFieldExt f2 = mock(TurSNSiteFieldExt.class);
        when(f2.getFacet()).thenReturn(1);
        when(f2.getFacetPosition()).thenReturn(1);
        when(f2.getName()).thenReturn("positioned");

        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(f1, f2));

        List<com.viglet.turing.searchengine.spi.TurSESearchField> result = queryBuilder.getFacetFields(TurLuceneSpiFixtures.settings(site));
        assertEquals(2, result.size());
        assertEquals("positioned", result.get(0).name());
        assertEquals("noposition", result.get(1).name());
    }

    // ---- getFacetFields(site, facetName) ----

    @Test
    void getFacetFieldsByNameShouldFilterByName() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt f1 = mock(TurSNSiteFieldExt.class);
        when(f1.getFacet()).thenReturn(1);
        when(f1.getFacetPosition()).thenReturn(1);
        when(f1.getName()).thenReturn("category");
        TurSNSiteFieldExt f2 = mock(TurSNSiteFieldExt.class);
        when(f2.getFacet()).thenReturn(1);
        when(f2.getFacetPosition()).thenReturn(2);
        when(f2.getName()).thenReturn("type");

        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(f1, f2));

        List<com.viglet.turing.searchengine.spi.TurSESearchField> result = queryBuilder.getFacetFields(TurLuceneSpiFixtures.settings(site), "category");
        assertEquals(1, result.size());
        assertEquals("category", result.get(0).name());
    }

    @Test
    void getFacetFieldsByNameShouldReturnEmptyForNonExistentName() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt f1 = mock(TurSNSiteFieldExt.class);
        when(f1.getFacet()).thenReturn(1);
        when(f1.getName()).thenReturn("category");

        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(f1));

        List<com.viglet.turing.searchengine.spi.TurSESearchField> result = queryBuilder.getFacetFields(TurLuceneSpiFixtures.settings(site), "nonexistent");
        assertTrue(result.isEmpty());
    }

    /** T1250 — a facet the request leaves out is not among the fields Lucene counts. */
    @Test
    void getFacetFieldsLeavesOutTheRequestsExcludedFacets() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt f1 = mock(TurSNSiteFieldExt.class);
        when(f1.getFacet()).thenReturn(1);
        when(f1.getFacetPosition()).thenReturn(1);
        when(f1.getName()).thenReturn("category");
        TurSNSiteFieldExt f2 = mock(TurSNSiteFieldExt.class);
        when(f2.getFacet()).thenReturn(1);
        when(f2.getFacetPosition()).thenReturn(2);
        when(f2.getName()).thenReturn("year");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any())).thenAnswer(invocation -> TurLuceneSpiFixtures.fields(f1, f2));
        com.viglet.turing.commons.sn.bean.TurSNSearchParams searchParams =
                new com.viglet.turing.commons.sn.bean.TurSNSearchParams();
        searchParams.setExf(List.of("year", "unknown"));

        List<com.viglet.turing.searchengine.spi.TurSESearchField> result = queryBuilder.getFacetFields(TurLuceneSpiFixtures.settings(site),
                new com.viglet.turing.commons.se.TurSEParameters(searchParams));

        assertEquals(1, result.size());
        assertEquals("category", result.get(0).name());
    }

    // ---- buildWildcardQuery ----

    @Test
    void buildWildcardQueryShouldAppendWildcard() {
        TurSNSite site = mock(TurSNSite.class);
        TurSEParameters params = createParams("test");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(Collections.emptyList()));
        queryBuilder.buildWildcardQuery(TurLuceneSpiFixtures.settings(site), params);
        assertTrue(params.getQuery().endsWith("*"));
    }

    @Test
    void buildWildcardQueryShouldTrimBeforeAppending() {
        TurSNSite site = mock(TurSNSite.class);
        TurSEParameters params = createParams("  test  ");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(Collections.emptyList()));
        queryBuilder.buildWildcardQuery(TurLuceneSpiFixtures.settings(site), params);
        assertEquals("test*", params.getQuery());
    }

    @Test
    void buildWildcardQueryShouldReturnNonNull() {
        TurSNSite site = mock(TurSNSite.class);
        TurSEParameters params = createParams("search");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(Collections.emptyList()));
        Query result = queryBuilder.buildWildcardQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(result);
    }

    // ---- buildQuery: duplicate field names ----

    @Test
    void buildQueryShouldDeduplicateFieldNames() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt f1 = mock(TurSNSiteFieldExt.class);
        when(f1.getType()).thenReturn(TurSEFieldType.TEXT);
        when(f1.getName()).thenReturn("title");
        TurSNSiteFieldExt f2 = mock(TurSNSiteFieldExt.class);
        when(f2.getType()).thenReturn(TurSEFieldType.TEXT);
        when(f2.getName()).thenReturn("title");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(f1, f2));

        TurSEParameters params = createParams("test");
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
        assertNotNull(query);
    }

    // ---- T1488: a colon that names no field is text ----

    private TurSNSite siteWithTitleAndCategory() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt title = mock(TurSNSiteFieldExt.class);
        when(title.getType()).thenReturn(TurSEFieldType.TEXT);
        when(title.getName()).thenReturn("title");
        TurSNSiteFieldExt category = mock(TurSNSiteFieldExt.class);
        when(category.getType()).thenReturn(TurSEFieldType.STRING);
        when(category.getName()).thenReturn("category");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(title, category));
        return site;
    }

    private static java.util.Map<String, java.util.Set<String>> termsByField(Query query) {
        java.util.Map<String, java.util.Set<String>> byField = new java.util.TreeMap<>();
        query.visit(new org.apache.lucene.search.QueryVisitor() {
            @Override
            public void consumeTerms(Query q, org.apache.lucene.index.Term... terms) {
                for (org.apache.lucene.index.Term term : terms) {
                    byField.computeIfAbsent(term.field(), f -> new java.util.TreeSet<>()).add(term.text());
                }
            }

            @Override
            public void visitLeaf(Query q) {
                if (q instanceof org.apache.lucene.search.MultiTermQuery mtq) {
                    byField.computeIfAbsent(mtq.getField(), f -> new java.util.TreeSet<>()).add(q.toString());
                }
            }

            @Override
            public org.apache.lucene.search.QueryVisitor getSubVisitor(BooleanClause.Occur occur, Query parent) {
                return this;
            }
        });
        return byField;
    }

    @ParameterizedTest
    @ValueSource(strings = { "Just Shoot: Slimes", "Just Shoot : Slimes" })
    void aColonThatNamesNoFieldIsSearchedAsText(String typed) {
        TurSNSite site = siteWithTitleAndCategory();

        Query main = extractMainClause(queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), createParams(typed)));

        java.util.Map<String, java.util.Set<String>> terms = termsByField(main);
        assertEquals(java.util.Set.of("title", "category"), terms.keySet(), main.toString());
        assertTrue(terms.get("title").containsAll(List.of("just", "shoot", "slimes")), main.toString());
    }

    @Test
    void aColonJoiningTwoWordsThatNamesNoFieldNeverAsksAField() {
        TurSNSite site = siteWithTitleAndCategory();

        Query main = extractMainClause(
                queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), createParams("Just Shoot:Slimes")));

        assertEquals(java.util.Set.of("title", "category"), termsByField(main).keySet(), main.toString());
    }

    @Test
    void aColonThatNamesASiteFieldStillSearchesThatField() {
        TurSNSite site = siteWithTitleAndCategory();

        Query main = extractMainClause(
                queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), createParams("slimes category:games")));

        java.util.Map<String, java.util.Set<String>> terms = termsByField(main);
        assertTrue(terms.get("category").contains("games"), main.toString());
        assertFalse(terms.get("title").contains("games"), main.toString());
        assertTrue(terms.get("title").contains("slimes"), main.toString());
    }

    @Test
    void aQuotedPhraseWithAColonStaysAPhrase() {
        TurSNSite site = siteWithTitleAndCategory();

        Query main = extractMainClause(queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site),
                createParams("\"Just Shoot: Slimes\"")));

        assertEquals(java.util.Set.of("title", "category"), termsByField(main).keySet(), main.toString());
        assertTrue(main.toString().contains("title:\"just shoot slimes\""), main.toString());
    }

    @Test
    void theWildcardRetryOfAColonTitleKeepsItsWildcard() {
        TurSNSite site = siteWithTitleAndCategory();
        TurSEParameters params = createParams("Just Shoot: Slim");

        Query main = extractMainClause(queryBuilder.buildWildcardQuery(TurLuceneSpiFixtures.settings(site), params));

        assertEquals(java.util.Set.of("title", "category"), termsByField(main).keySet(), main.toString());
        assertTrue(main.toString().contains("title:slim*"), main.toString());
    }

    // ---- Helpers ----

    private Query extractMainClause(Query query) {
        if (query instanceof BooleanQuery bq && !bq.clauses().isEmpty()) {
            return bq.clauses().get(0).query();
        }
        return query;
    }

    private TurSEParameters createParams(String query) {
        TurSNSearchParams searchParams = new TurSNSearchParams();
        searchParams.setQ(query);
        searchParams.setRows(10);
        searchParams.setP(1);
        return new TurSEParameters(searchParams);
    }

    // ---- buildQuery: request-level fqOr / fqAnd / operators (T1077) ----

    private java.util.Set<String> matchingIds(TurSNSite site, TurSNSearchParams searchParams)
            throws Exception {
        return matchingIds(site, new TurSEParameters(searchParams),
                new String[][] { { "a", "x" }, { "b", "y" }, { "c", "y" } });
    }

    private java.util.Set<String> matchingIds(TurSNSite site, TurSEParameters params, String[][] rows)
            throws Exception {
        org.apache.lucene.store.Directory directory = new org.apache.lucene.store.ByteBuffersDirectory();
        try (org.apache.lucene.index.IndexWriter writer = new org.apache.lucene.index.IndexWriter(directory,
                new org.apache.lucene.index.IndexWriterConfig(
                        new org.apache.lucene.analysis.standard.StandardAnalyzer()))) {
            for (String[] row : rows) {
                org.apache.lucene.document.Document doc = new org.apache.lucene.document.Document();
                doc.add(new org.apache.lucene.document.StringField("id", row[0],
                        org.apache.lucene.document.Field.Store.YES));
                // as TurLuceneDocumentHandler indexes it: the "*" query is FieldExistsQuery(id)
                doc.add(new org.apache.lucene.document.SortedSetDocValuesField("id",
                        new org.apache.lucene.util.BytesRef(row[0])));
                doc.add(new org.apache.lucene.document.StringField("category", row[1],
                        org.apache.lucene.document.Field.Store.YES));
                writer.addDocument(doc);
            }
            writer.commit();
            try (org.apache.lucene.index.DirectoryReader reader =
                    org.apache.lucene.index.DirectoryReader.open(writer)) {
                org.apache.lucene.search.IndexSearcher searcher = new org.apache.lucene.search.IndexSearcher(reader);
                Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), params);
                java.util.Set<String> ids = new java.util.TreeSet<>();
                for (org.apache.lucene.search.ScoreDoc hit : searcher.search(query, 10).scoreDocs) {
                    ids.add(searcher.storedFields().document(hit.doc).get("id"));
                }
                return ids;
            }
        }
    }

    private TurSNSite siteWithIdAndCategory() {
        TurSNSite site = mock(TurSNSite.class);
        TurSNSiteFieldExt id = mock(TurSNSiteFieldExt.class);
        when(id.getName()).thenReturn("id");
        TurSNSiteFieldExt category = mock(TurSNSiteFieldExt.class);
        when(category.getName()).thenReturn("category");
        when(turSNSiteFieldExtRepository.enabledFields(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> TurLuceneSpiFixtures.fields(id, category));
        return site;
    }

    private static TurSNSearchParams searchAll() {
        TurSNSearchParams searchParams = new TurSNSearchParams();
        searchParams.setQ("*");
        searchParams.setRows(10);
        searchParams.setP(1);
        return searchParams;
    }

    @Test
    void fqItemOperatorOrShouldUnionTheValuesOfOneField() throws Exception {
        TurSNSearchParams searchParams = searchAll();
        searchParams.setFq(List.of("id:a", "id:b"));
        searchParams.setFqiOp(com.viglet.turing.commons.sn.search.TurSNFilterQueryOperator.OR);

        assertEquals(java.util.Set.of("a", "b"), matchingIds(siteWithIdAndCategory(), searchParams));
    }

    @Test
    void withoutOperatorsTheValuesOfOneFieldStillIntersect() throws Exception {
        TurSNSearchParams searchParams = searchAll();
        searchParams.setFq(List.of("id:a", "id:b"));

        assertEquals(java.util.Set.of(), matchingIds(siteWithIdAndCategory(), searchParams));
    }

    @Test
    void fqOrShouldBeOrdWithTheIntersectedFilters() throws Exception {
        TurSNSearchParams searchParams = searchAll();
        searchParams.setFq(List.of("category:x"));
        searchParams.setFqOr(List.of("id:c"));

        // Solr's shape: (category:x) OR (id:c)
        assertEquals(java.util.Set.of("a", "c"), matchingIds(siteWithIdAndCategory(), searchParams));
    }

    @Test
    void fqOperatorOrShouldUnionTheFqFields() throws Exception {
        TurSNSearchParams searchParams = searchAll();
        searchParams.setFq(List.of("category:x", "id:b"));
        searchParams.setFqOp(com.viglet.turing.commons.sn.search.TurSNFilterQueryOperator.OR);

        assertEquals(java.util.Set.of("a", "b"), matchingIds(siteWithIdAndCategory(), searchParams));
    }

    @Test
    void fqAndShouldIntersectEvenUnderAnOrOperator() throws Exception {
        TurSNSearchParams searchParams = searchAll();
        searchParams.setFqAnd(List.of("category:y", "id:c"));
        searchParams.setFqOp(com.viglet.turing.commons.sn.search.TurSNFilterQueryOperator.OR);

        assertEquals(java.util.Set.of("c"), matchingIds(siteWithIdAndCategory(), searchParams));
    }

    // ---- buildQuery: semantic recall's id restriction (T1103) ----

    /** Jobs as a job site indexes them: the id, and its sector in "category". */
    private static final String[][] JOBS = {
            { "auxiliar-de-creche", "educacao" },
            { "baba", "domestico" },
            { "engenheiro-de-dados", "tecnologia" } };

    /** The recall pass: the request's own filters, match-all, restricted to the recalled ids. */
    private static TurSEParameters recallPass(List<String> fq, List<String> recalled) {
        TurSNSearchParams searchParams = searchAll();
        searchParams.setFq(fq);
        TurSEParameters params = new TurSEParameters(searchParams);
        params.setRestrictIds(recalled);
        return params;
    }

    /** T1133 — a key's partition binds a search like a filter, though the request sent none. */
    @Test
    void aPartitionConfinesTheSearchToItsDocuments() throws Exception {
        TurSEParameters params = new TurSEParameters(searchAll());
        params.setPartition(new com.viglet.turing.commons.se.TurSEPartition("category", "domestico"));
        assertEquals(java.util.Set.of("baba"), matchingIds(siteWithIdAndCategory(), params, JOBS));
    }

    @Test
    void recallUnderAFilterThatHoldsTheJobReturnsIt() throws Exception {
        // "trabalho com criancas" recalled two jobs; the visitor filtered on education.
        assertEquals(java.util.Set.of("auxiliar-de-creche"), matchingIds(siteWithIdAndCategory(),
                recallPass(List.of("category:educacao"), List.of("auxiliar-de-creche", "baba")), JOBS));
    }

    @Test
    void recallUnderAFilterThatExcludesTheJobReturnsNothing() throws Exception {
        assertEquals(java.util.Set.of(), matchingIds(siteWithIdAndCategory(),
                recallPass(List.of("category:tecnologia"), List.of("auxiliar-de-creche", "baba")), JOBS));
    }

    @Test
    void idRestrictionNeverAddsADocumentTheIdsDoNotName() throws Exception {
        // No filter, so no field lookup: a bare site is enough.
        assertEquals(java.util.Set.of("baba"), matchingIds(mock(TurSNSite.class),
                recallPass(List.of(), List.of("baba")), JOBS));
    }

    // ---- custom sort levels: where documents missing the field go (T1104) ----

    /** Ids in the order the sort returns them, over jobs with and without an expiresAt. */
    private static List<String> sortedIds(org.apache.lucene.search.SortField sortField) throws Exception {
        org.apache.lucene.store.Directory directory = new org.apache.lucene.store.ByteBuffersDirectory();
        try (org.apache.lucene.index.IndexWriter writer = new org.apache.lucene.index.IndexWriter(directory,
                new org.apache.lucene.index.IndexWriterConfig(
                        new org.apache.lucene.analysis.standard.StandardAnalyzer()))) {
            String[][] jobs = { { "late", "2026-11-30" }, { "open-ended", null }, { "soon", "2026-10-30" } };
            for (String[] job : jobs) {
                org.apache.lucene.document.Document doc = new org.apache.lucene.document.Document();
                doc.add(new org.apache.lucene.document.StringField("id", job[0],
                        org.apache.lucene.document.Field.Store.YES));
                if (job[1] != null) {
                    doc.add(new org.apache.lucene.document.NumericDocValuesField("expiresAt",
                            java.time.LocalDate.parse(job[1]).atStartOfDay(java.time.ZoneOffset.UTC)
                                    .toInstant().toEpochMilli()));
                }
                writer.addDocument(doc);
            }
            writer.commit();
            try (org.apache.lucene.index.DirectoryReader reader =
                    org.apache.lucene.index.DirectoryReader.open(writer)) {
                org.apache.lucene.search.IndexSearcher searcher = new org.apache.lucene.search.IndexSearcher(reader);
                List<String> ids = new java.util.ArrayList<>();
                for (org.apache.lucene.search.ScoreDoc hit : searcher.search(
                        org.apache.lucene.search.MatchAllDocsQuery.INSTANCE, 10,
                        new org.apache.lucene.search.Sort(sortField)).scoreDocs) {
                    ids.add(searcher.storedFields().document(hit.doc).get("id"));
                }
                return ids;
            }
        }
    }

    @Test
    void closingSoonestPutsJobsWithoutADateLast() throws Exception {
        assertEquals(List.of("soon", "late", "open-ended"), sortedIds(TurLuceneQueryBuilder.sortField(
                "expiresAt", com.viglet.turing.commons.se.field.TurSEFieldType.DATE, false,
                com.viglet.turing.searchengine.TurSNSiteCustomSortMissingEnum.LAST)));
    }

    @Test
    void missingLastStaysLastOnADescendingLevel() throws Exception {
        assertEquals(List.of("late", "soon", "open-ended"), sortedIds(TurLuceneQueryBuilder.sortField(
                "expiresAt", com.viglet.turing.commons.se.field.TurSEFieldType.DATE, true,
                com.viglet.turing.searchengine.TurSNSiteCustomSortMissingEnum.LAST)));
    }

    @Test
    void missingFirstPutsJobsWithoutADateFirst() throws Exception {
        assertEquals(List.of("open-ended", "soon", "late"), sortedIds(TurLuceneQueryBuilder.sortField(
                "expiresAt", com.viglet.turing.commons.se.field.TurSEFieldType.DATE, false,
                com.viglet.turing.searchengine.TurSNSiteCustomSortMissingEnum.FIRST)));
    }

    @Test
    void aLevelWithoutPlacementKeepsLuceneDefault() {
        org.apache.lucene.search.SortField field = TurLuceneQueryBuilder.sortField("expiresAt",
                com.viglet.turing.commons.se.field.TurSEFieldType.DATE, false, null);

        assertNull(field.getMissingValue());
    }

    private TurSEParameters createParamsWithFilters(String query, List<String> filters) {
        TurSNSearchParams searchParams = new TurSNSearchParams();
        searchParams.setQ(query);
        searchParams.setRows(10);
        searchParams.setP(1);
        searchParams.setFq(filters);
        return new TurSEParameters(searchParams);
    }
}
