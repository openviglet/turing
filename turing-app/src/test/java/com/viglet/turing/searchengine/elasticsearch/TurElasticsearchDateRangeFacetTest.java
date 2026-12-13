package com.viglet.turing.searchengine.elasticsearch;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.sn.bean.TurSNFilterParams;
import com.viglet.turing.searchengine.TurSNSiteFacetRangeEnum;
import com.viglet.turing.searchengine.spi.TurSESearchField;

import co.elastic.clients.elasticsearch._types.aggregations.Aggregation;
import co.elastic.clients.elasticsearch._types.aggregations.CalendarInterval;

/**
 * T1482 — a DATE field faceted by day, month or year on the Elasticsearch engine
 * is counted by a {@code date_histogram} on that calendar unit in UTC, and a
 * selected bucket filters its whole period, as on Solr and Lucene.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurElasticsearchDateRangeFacetTest {

    private static TurSESearchField published(TurSNSiteFacetRangeEnum range) {
        return TurSESearchField.builder().name("publishedAt").type(TurSEFieldType.DATE).facet(1)
                .facetRange(range).build();
    }

    @Test
    void aYearFacetIsADateHistogramByCalendarYear() {
        Aggregation aggregation = TurElasticsearch.facetAggregation(published(TurSNSiteFacetRangeEnum.YEAR));

        assertThat(aggregation.isDateHistogram()).isTrue();
        assertThat(aggregation.dateHistogram().field()).isEqualTo("publishedAt");
        assertThat(aggregation.dateHistogram().calendarInterval()).isEqualTo(CalendarInterval.Year);
        assertThat(aggregation.dateHistogram().minDocCount()).isEqualTo(1);
        assertThat(aggregation.dateHistogram().timeZone()).isEqualTo("UTC");
        assertThat(TurElasticsearch.facetAggregation(published(TurSNSiteFacetRangeEnum.MONTH))
                .dateHistogram().calendarInterval()).isEqualTo(CalendarInterval.Month);
    }

    @Test
    void aDateFacetWithoutARangeKeepsItsTerms() {
        assertThat(TurElasticsearch.facetAggregation(published(TurSNSiteFacetRangeEnum.DISABLED)).isTerms())
                .isTrue();
        assertThat(TurElasticsearch.facetAggregation(published(null)).isTerms()).isTrue();
    }

    @Test
    void selectingAYearFiltersTheWholeYear() {
        var range = TurElasticsearchFilterQueries.build(null,
                TurSNFilterParams.builder().defaultValues(List.of("publishedAt:1950-01-01T00:00:00Z")).build(),
                Map.of("publishedAt", published(TurSNSiteFacetRangeEnum.YEAR)), (facet, label) -> Optional.empty(),
                Instant.parse("2026-12-13T00:00:00Z")).orElseThrow().bool().filter().getFirst().range().untyped();

        assertThat(range.field()).isEqualTo("publishedAt");
        assertThat(range.gte().to(String.class)).isEqualTo("1950-01-01T00:00:00Z");
        assertThat(range.lt().to(String.class)).isEqualTo("1951-01-01T00:00:00Z");
    }
}
