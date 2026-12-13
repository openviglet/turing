package com.viglet.turing.searchengine.facet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.searchengine.TurSNSiteFacetRangeEnum;
import com.viglet.turing.searchengine.spi.TurSESearchField;

/**
 * T1482 — the day, month and year buckets every engine names and filters a DATE
 * facet by, as Solr's range facet does.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSEDateRangeFacetsTest {

    private static TurSESearchField field(TurSEFieldType type, TurSNSiteFacetRangeEnum range) {
        return TurSESearchField.builder().name("publication_date").type(type).facet(1).facetRange(range).build();
    }

    @Test
    void appliesOnlyToADateFieldWithARange() {
        assertTrue(TurSEDateRangeFacets.applies(field(TurSEFieldType.DATE, TurSNSiteFacetRangeEnum.YEAR)));
        assertFalse(TurSEDateRangeFacets.applies(field(TurSEFieldType.DATE, TurSNSiteFacetRangeEnum.DISABLED)));
        assertFalse(TurSEDateRangeFacets.applies(field(TurSEFieldType.DATE, null)));
        assertFalse(TurSEDateRangeFacets.applies(field(TurSEFieldType.STRING, TurSNSiteFacetRangeEnum.YEAR)));
        assertFalse(TurSEDateRangeFacets.applies(null));
    }

    @Test
    void aPeriodStartsAtItsFirstInstantInUtc() {
        Instant at = Instant.parse("1959-07-14T22:30:00Z");
        assertEquals("1959-07-14T00:00:00Z",
                TurSEDateRangeFacets.label(TurSEDateRangeFacets.periodStart(at, TurSNSiteFacetRangeEnum.DAY)));
        assertEquals("1959-07-01T00:00:00Z",
                TurSEDateRangeFacets.label(TurSEDateRangeFacets.periodStart(at, TurSNSiteFacetRangeEnum.MONTH)));
        assertEquals("1959-01-01T00:00:00Z",
                TurSEDateRangeFacets.label(TurSEDateRangeFacets.periodStart(at, TurSNSiteFacetRangeEnum.YEAR)));
    }

    @Test
    void foldCountsEachPeriodOldestFirstAndLeavesOutWhatIsNoDate() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("1971-06-01T12:00:00Z", 1);
        counts.put("1950-01-01T00:00:00Z", 1);
        counts.put("1950-12-31T23:59:59Z", 2);
        counts.put("not a date", 5);

        Map<String, Integer> folded = TurSEDateRangeFacets.fold(counts, TurSNSiteFacetRangeEnum.YEAR);

        assertEquals(List.of("1950-01-01T00:00:00Z", "1971-01-01T00:00:00Z"), List.copyOf(folded.keySet()));
        assertEquals(3, folded.get("1950-01-01T00:00:00Z"));
        assertEquals(1, folded.get("1971-01-01T00:00:00Z"));
    }

    @Test
    void aSelectedBucketWidensToItsWholePeriod() {
        assertEquals("[1950-01-01T00:00:00Z TO 1951-01-01T00:00:00Z}",
                TurSEDateRangeFacets.widen("1950-01-01T00:00:00Z", TurSNSiteFacetRangeEnum.YEAR));
        assertEquals("[2024-02-01T00:00:00Z TO 2024-03-01T00:00:00Z}",
                TurSEDateRangeFacets.widen("\"2024-02-01T00:00:00Z\"", TurSNSiteFacetRangeEnum.MONTH));
        assertEquals("[2024-02-29T00:00:00Z TO 2024-03-01T00:00:00Z}",
                TurSEDateRangeFacets.widen("2024-02-29T00:00:00Z", TurSNSiteFacetRangeEnum.DAY));
    }

    @Test
    void aRangeDateMathOrAWordIsLeftAsItCame() {
        assertEquals("[1950-01-01T00:00:00Z TO *]",
                TurSEDateRangeFacets.widen("[1950-01-01T00:00:00Z TO *]", TurSNSiteFacetRangeEnum.YEAR));
        assertEquals("NOW-7DAYS", TurSEDateRangeFacets.widen("NOW-7DAYS", TurSNSiteFacetRangeEnum.DAY));
        assertEquals("fifties", TurSEDateRangeFacets.widen("fifties", TurSNSiteFacetRangeEnum.YEAR));
        assertEquals("1950-01-01T00:00:00Z",
                TurSEDateRangeFacets.widen("1950-01-01T00:00:00Z", TurSNSiteFacetRangeEnum.DISABLED));
    }
}
