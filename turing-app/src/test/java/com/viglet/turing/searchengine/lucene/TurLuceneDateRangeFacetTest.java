package com.viglet.turing.searchengine.lucene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.LongPoint;
import org.apache.lucene.document.SortedSetDocValuesField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.facet.FacetsConfig;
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
import com.viglet.turing.searchengine.TurSNSiteFacetRangeEnum;
import com.viglet.turing.searchengine.facet.TurSEFacetResult;
import com.viglet.turing.searchengine.facet.TurSEFacetResultAttr;
import com.viglet.turing.searchengine.result.TurSEResults;
import com.viglet.turing.searchengine.spi.TurSESearchField;
import com.viglet.turing.searchengine.spi.TurSESiteSearchConfig;
import com.viglet.turing.searchengine.spi.TurSESiteSettings;
import com.viglet.turing.sn.persistence.model.TurSNSite;

/**
 * T1482 — a DATE field faceted by year on the Lucene engine counts its documents
 * per year, named by the year's first instant as Solr names its range buckets, and
 * selecting a year keeps every document of that year, not only those at its first
 * instant.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurLuceneDateRangeFacetTest {

    private static final String FIELD = "publication_date";

    private final TurSESearchField published = TurSESearchField.builder().name(FIELD).type(TurSEFieldType.DATE)
            .facet(1).facetRange(TurSNSiteFacetRangeEnum.YEAR).build();
    private final TurSESiteSearchConfig siteSearchConfig = mock(TurSESiteSearchConfig.class,
            inv -> "enabledFields".equals(inv.getMethod().getName()) ? List.of(published) : null);

    private Directory directory;
    private IndexWriter writer;
    private TurLuceneInstance instance;

    @BeforeEach
    void setUp() throws Exception {
        directory = new ByteBuffersDirectory();
        writer = new IndexWriter(directory, new IndexWriterConfig(new TurLucenePerFieldAnalyzer()));
        add("war", "1945-05-08T00:00:00Z");
        add("early50", "1950-01-01T00:00:00Z");
        add("late50", "1950-12-31T23:59:59Z");
        add("seventies", "1971-06-01T12:00:00Z");
        writer.commit();
        instance = new TurLuceneInstance(writer, directory, Path.of("test-index"), new FacetsConfig());
    }

    @AfterEach
    void tearDown() throws Exception {
        instance.close();
        directory.close();
    }

    private void add(String id, String date) throws Exception {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new SortedSetDocValuesField("id", new BytesRef(id)));
        doc.add(new LongPoint(FIELD, Instant.parse(date).toEpochMilli()));
        doc.add(new SortedSetDocValuesField(FIELD + TurLuceneConstants.SORTED_SET_FACET_SUFFIX,
                new BytesRef(date)));
        writer.addDocument(doc);
    }

    @Test
    void eachYearCountsItsDocumentsOldestFirst() {
        TurSESiteSettings site = TurSESiteSettings.builder().rowsPerPage(10).build();
        TurSEParameters params = mock(TurSEParameters.class);
        TurSEResults results = new TurLuceneResultProcessor().getResults(
                new TurLuceneSearch(instance, site, MatchAllDocsQuery.INSTANCE, params), List.of(published),
                List.of(), null, 0L);

        TurSEFacetResult facet = results.getFacetResults().getFirst();
        Map<String, TurSEFacetResultAttr> buckets = facet.getTurSEFacetResultAttr();
        assertEquals(List.of("1945-01-01T00:00:00Z", "1950-01-01T00:00:00Z", "1971-01-01T00:00:00Z"),
                List.copyOf(buckets.keySet()));
        assertEquals(2, buckets.get("1950-01-01T00:00:00Z").getCount());
    }

    @Test
    void selectingAYearKeepsEveryDocumentOfThatYear() throws Exception {
        TurLuceneQueryBuilder queryBuilder = new TurLuceneQueryBuilder(siteSearchConfig, null, null, null);
        TurSNSearchParams params = new TurSNSearchParams();
        params.setQ("*");
        params.setRows(10);
        params.setP(1);
        params.setFq(List.of(FIELD + ":1950-01-01T00:00:00Z"));
        Query query = queryBuilder.buildQuery(TurLuceneSpiFixtures.settings(new TurSNSite()),
                new TurSEParameters(params));

        IndexSearcher searcher = instance.getSearcher();
        Set<String> ids = new TreeSet<>();
        for (ScoreDoc hit : searcher.search(query, 10).scoreDocs) {
            ids.add(searcher.storedFields().document(hit.doc).get("id"));
        }
        assertEquals(Set.of("early50", "late50"), ids);
    }
}
