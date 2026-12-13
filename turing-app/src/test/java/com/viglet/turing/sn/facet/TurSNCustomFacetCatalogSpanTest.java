package com.viglet.turing.sn.facet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.searchengine.spi.TurSECustomFacet;
import com.viglet.turing.sn.api.TurSNSiteCustomFacets;
import com.viglet.turing.sn.api.TurSNSiteFieldExts;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacet;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacetItem;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;

/**
 * T1481 — what every engine reads of a span facet: the catalog's custom facets
 * (Lucene, Elasticsearch) and its field custom facets (Solr) both carry the
 * declared items and the generated decades, each with its whole-years filter.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNCustomFacetCatalogSpanTest {

    private final TurSNSiteFieldExts fieldRepository = mock(TurSNSiteFieldExts.class);
    private final TurSNSiteCustomFacets customFacetRepository = mock(TurSNSiteCustomFacets.class);
    private final TurSNCustomFacetCatalog catalog = new TurSNCustomFacetCatalog(fieldRepository,
            customFacetRepository);
    private final TurSNSite site = new TurSNSite();
    private TurSNSiteFieldExt published;

    @BeforeEach
    void setUp() {
        published = new TurSNSiteFieldExt();
        published.setId("f-published");
        published.setName("publication_date");
        published.setType(TurSEFieldType.DATE);
        when(fieldRepository.findByTurSNSiteAndEnabled(site, 1)).thenReturn(List.of(published));

        TurSNSiteCustomFacet decade = new TurSNSiteCustomFacet();
        decade.setId("cf-decade");
        decade.setName("decade");
        decade.setSpanYears(10);
        decade.setSpanFrom(1990);
        decade.setTurSNSiteFieldExt(published);
        decade.getItems().add(TurSNSiteCustomFacetItem.builder().label("Older").position(1)
                .rangeEndDate(Instant.parse("1989-12-31T23:59:59Z"))
                .operator(com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacetOperatorEnum
                        .LESS_THAN_OR_EQUAL)
                .build());
        when(customFacetRepository.findByFieldExtsWithDetails(anyList())).thenReturn(List.of(decade));
    }

    private List<String> expectedLabels() {
        List<String> labels = new java.util.ArrayList<>(List.of("Older"));
        for (int start = 1990; start <= Year.now(ZoneOffset.UTC).getValue(); start += 10) {
            labels.add(start + "s");
        }
        return labels;
    }

    @Test
    void theEnginesThatCountThroughTheSiteConfigReadTheGeneratedDecades() {
        TurSECustomFacet facet = catalog.customFacets(site).getFirst();

        assertEquals(expectedLabels(), facet.items().stream().map(TurSECustomFacet.Item::label).toList());
        assertEquals("publication_date:[1990-01-01T00:00:00Z TO 1999-12-31T23:59:59Z]",
                facet.items().get(1).filterQuery());
    }

    @Test
    void solrPlansItsFacetQueriesFromTheSameItems() {
        TurSECustomFacet facet = catalog.fieldCustomFacets(List.of(published)).getFirst();

        assertEquals(expectedLabels().size(), facet.items().size());
        assertTrue(facet.items().stream().anyMatch(item -> "2000s".equals(item.label())
                && "publication_date:[2000-01-01T00:00:00Z TO 2009-12-31T23:59:59Z]".equals(item.filterQuery())));
    }
}
