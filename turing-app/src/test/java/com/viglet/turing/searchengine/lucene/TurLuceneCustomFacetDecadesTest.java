package com.viglet.turing.searchengine.lucene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.LongPoint;
import org.apache.lucene.document.SortedSetDocValuesField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.MatchAllDocsQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.apache.lucene.util.BytesRef;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.searchengine.facet.TurSEFacetResultAttr;
import com.viglet.turing.sn.api.TurSNSiteCustomFacets;
import com.viglet.turing.sn.api.TurSNSiteFieldExts;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacet;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;

/**
 * T1481 — a decade facet declared as a span, with no item typed, on the Lucene
 * engine: documents in three decades count under their three generated items,
 * the pt_BR label reads "anos 1950", and clicking one filters to that decade.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurLuceneCustomFacetDecadesTest {

    private final TurSNSiteFieldExts fieldRepository = mock(TurSNSiteFieldExts.class);
    private final TurSNSiteCustomFacets customFacetRepository = mock(TurSNSiteCustomFacets.class);
    private final com.viglet.turing.sn.facet.TurSNCustomFacetCatalog catalog =
            new com.viglet.turing.sn.facet.TurSNCustomFacetCatalog(fieldRepository, customFacetRepository);
    private final com.viglet.turing.searchengine.spi.TurSESiteSearchConfig siteSearchConfig =
            mock(com.viglet.turing.searchengine.spi.TurSESiteSearchConfig.class,
                    inv -> switch (inv.getMethod().getName()) {
                        case "customFacets" -> catalog.customFacets(this.site);
                        case "enabledFields" -> TurLuceneSpiFixtures.fields(
                                fieldRepository.findByTurSNSiteAndEnabled(this.site, 1));
                        default -> null;
                    });
    private final TurLuceneCustomFacets customFacets = new TurLuceneCustomFacets(siteSearchConfig);
    private final TurSNSite site = new TurSNSite();

    private Directory directory;
    private IndexWriter writer;
    private DirectoryReader reader;
    private IndexSearcher searcher;

    @BeforeEach
    void setUp() throws Exception {
        TurSNSiteFieldExt published = new TurSNSiteFieldExt();
        published.setId("f-published");
        published.setName("publication_date");
        published.setType(TurSEFieldType.DATE);
        when(fieldRepository.findByTurSNSiteAndEnabled(site, 1)).thenReturn(List.of(published));

        TurSNSiteCustomFacet decade = new TurSNSiteCustomFacet();
        decade.setId("cf-decade");
        decade.setName("decade");
        decade.setSpanYears(10);
        decade.setSpanFrom(1940);
        decade.setSpanLabels(Map.of("pt_BR", "anos {start}"));
        decade.setTurSNSiteFieldExt(published);
        when(customFacetRepository.findByFieldExtsWithDetails(anyList())).thenReturn(List.of(decade));

        directory = new ByteBuffersDirectory();
        writer = new IndexWriter(directory, new IndexWriterConfig(new TurLucenePerFieldAnalyzer()));
        add("war", "1945-05-08T00:00:00Z");
        add("early50s", "1950-01-01T00:00:00Z");
        add("late50s", "1959-12-31T23:59:59Z");
        add("seventies", "1971-06-01T12:00:00Z");
        writer.commit();
        reader = DirectoryReader.open(writer);
        searcher = new IndexSearcher(reader);
    }

    @AfterEach
    void tearDown() throws Exception {
        reader.close();
        writer.close();
        directory.close();
    }

    private void add(String id, String date) throws Exception {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new SortedSetDocValuesField("id", new BytesRef(id)));
        doc.add(new LongPoint("publication_date", Instant.parse(date).toEpochMilli()));
        writer.addDocument(doc);
    }

    @Test
    void eachDecadeCountsItsDocumentsUnderItsGeneratedItem() {
        Map<String, TurSEFacetResultAttr> items = customFacets
                .count(searcher, MatchAllDocsQuery.INSTANCE, site.getId(), Locale.of("pt", "BR"), null)
                .getFirst().getTurSEFacetResultAttr();

        assertEquals(1, items.get("1940s").getCount());
        assertEquals(2, items.get("1950s").getCount());
        assertEquals(1, items.get("1970s").getCount());
        assertEquals("anos 1950", items.get("1950s").getDisplayLabel());
        assertEquals(List.of("1940s", "1950s"), List.copyOf(items.keySet()).subList(0, 2));
    }

    @Test
    void clickingADecadeFiltersToItsWholeYears() throws Exception {
        TurLuceneQueryBuilder queryBuilder = new TurLuceneQueryBuilder(siteSearchConfig, null, null,
                customFacets);
        TurSNSearchParams params = new TurSNSearchParams();
        params.setQ("*");
        params.setRows(10);
        params.setP(1);
        params.setFq(List.of("decade:1950s"));
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(site), new TurSEParameters(params));

        Set<String> ids = new TreeSet<>();
        for (ScoreDoc hit : searcher.search(query, 10).scoreDocs) {
            ids.add(searcher.storedFields().document(hit.doc).get("id"));
        }
        assertEquals(Set.of("early50s", "late50s"), ids);
    }
}
