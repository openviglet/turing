package com.viglet.turing.sn.facet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacet;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacetItem;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacetOperatorEnum;

/**
 * T1481 — a custom facet's span generates one whole-years item per step up to the
 * current year, labelled by its pattern, after the declared items, which win.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNCustomFacetSpansTest {

    private static TurSNSiteCustomFacet decades(Integer from) {
        TurSNSiteCustomFacet facet = new TurSNSiteCustomFacet();
        facet.setName("decade");
        facet.setSpanYears(10);
        facet.setSpanFrom(from);
        facet.setSpanLabels(Map.of("pt_BR", "anos {start}"));
        return facet;
    }

    @Test
    void generatesOneDecadeItemPerStepUpToTheCurrentYear() {
        List<TurSNSiteCustomFacetItem> items = TurSNCustomFacetSpans.generate(decades(1930), TurSEFieldType.DATE,
                2026);

        assertEquals(List.of("1930s", "1940s", "1950s", "1960s", "1970s", "1980s", "1990s", "2000s", "2010s",
                "2020s"), items.stream().map(TurSNSiteCustomFacetItem::getLabel).toList());
        TurSNSiteCustomFacetItem fifties = items.get(2);
        assertEquals(Map.of("pt_BR", "anos 1950"), fifties.getLabels());
        assertEquals(TurSNSiteCustomFacetOperatorEnum.BETWEEN_INCLUSIVE, fifties.getOperator());
        assertEquals(Instant.parse("1950-01-01T00:00:00Z"), fifties.getRangeStartDate());
        assertEquals(Instant.parse("1959-12-31T23:59:59Z"), fifties.getRangeEndDate());
        assertEquals("publication_date:[1950-01-01T00:00:00Z TO 1959-12-31T23:59:59Z]",
                TurSNCustomFacetFilterQuery.of("publication_date", TurSEFieldType.DATE, fifties));
    }

    @Test
    void aNewDecadeGainsItsItemWhenTheYearReachesIt() {
        assertEquals("2020s", TurSNCustomFacetSpans.generate(decades(1930), TurSEFieldType.DATE, 2029)
                .getLast().getLabel());
        assertEquals("2030s", TurSNCustomFacetSpans.generate(decades(1930), TurSEFieldType.DATE, 2030)
                .getLast().getLabel());
    }

    @Test
    void theDefaultLabelFollowsTheStepAndAPatternNamesBothYears() {
        assertEquals("1950s", TurSNCustomFacetSpans.label(null, 10, 1950, 1959));
        assertEquals("2024", TurSNCustomFacetSpans.label(" ", 1, 2024, 2024));
        assertEquals("2000–2004", TurSNCustomFacetSpans.label(null, 5, 2000, 2004));
        assertEquals("From 1950 to 1959", TurSNCustomFacetSpans.label("From {start} to {end}", 10, 1950, 1959));
    }

    @Test
    void aDeclaredItemWinsOverTheGeneratedOneWithItsLabelAndTheRestFollowIt() {
        TurSNSiteCustomFacetItem declared = TurSNSiteCustomFacetItem.builder()
                .label("1950S").position(3).build();
        TurSNSiteCustomFacet facet = decades(1940);

        List<TurSNSiteCustomFacetItem> items = TurSNCustomFacetSpans.withGenerated(facet, List.of(declared),
                TurSEFieldType.DATE, 1975);

        assertEquals(List.of("1950S", "1940s", "1960s", "1970s"),
                items.stream().map(TurSNSiteCustomFacetItem::getLabel).toList());
        assertEquals(List.of(3, 4, 5, 6), items.stream().map(TurSNSiteCustomFacetItem::getPosition).toList());
    }

    @Test
    void noSpanOrAFieldThatIsNotADateGeneratesNothing() {
        List<TurSNSiteCustomFacetItem> declared = List.of(new TurSNSiteCustomFacetItem());
        assertSame(declared, TurSNCustomFacetSpans.withGenerated(new TurSNSiteCustomFacet(), declared,
                TurSEFieldType.DATE, 2026));
        assertTrue(TurSNCustomFacetSpans.generate(decades(1930), TurSEFieldType.INT, 2026).isEmpty());
        assertTrue(TurSNCustomFacetSpans.generate(decades(2030), TurSEFieldType.DATE, 2026).isEmpty());
    }

    @Test
    void aOneYearStepFromLongAgoStopsAtTheCap() {
        TurSNSiteCustomFacet years = new TurSNSiteCustomFacet();
        years.setSpanYears(1);
        years.setSpanFrom(1);

        assertEquals(TurSNCustomFacetSpans.MAX_ITEMS,
                TurSNCustomFacetSpans.generate(years, TurSEFieldType.DATE, 2026).size());
    }

    @Test
    void aSpanThatCannotGenerateIsRefused() {
        TurSNCustomFacetSpans.validate(null, null, TurSEFieldType.INT);
        TurSNCustomFacetSpans.validate(10, 1950, TurSEFieldType.DATE);
        assertThrows(IllegalArgumentException.class,
                () -> TurSNCustomFacetSpans.validate(10, null, TurSEFieldType.DATE));
        assertThrows(IllegalArgumentException.class,
                () -> TurSNCustomFacetSpans.validate(0, 1950, TurSEFieldType.DATE));
        assertThrows(IllegalArgumentException.class,
                () -> TurSNCustomFacetSpans.validate(10, 0, TurSEFieldType.DATE));
        assertThrows(IllegalArgumentException.class,
                () -> TurSNCustomFacetSpans.validate(10, 1950, TurSEFieldType.INT));
    }
}
