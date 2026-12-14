package com.viglet.turing.searchengine.lucene;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.List;

import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.facet.FacetsConfig;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.MatchAllDocsQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.searchengine.result.TurSEHighlightedValues;
import com.viglet.turing.searchengine.result.TurSEResults;
import com.viglet.turing.searchengine.spi.TurSESearchField;
import com.viglet.turing.searchengine.spi.TurSESiteSettings;

/**
 * T1483 — a field the document stores once per page comes back highlighted page by page:
 * only the pages that matched, each whole so it keeps its leading label, in stored order.
 * T1486 — a field the site declares multivalued does so for a one-page document too, as a list.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurLuceneMultiValuedHighlightTest {

    private static final String PAGE_1 = "p. 1: A ata da reunião do conselho.";
    private static final String PAGE_2 = "p. 2: Os presentes aprovaram o orçamento do ano.";
    private static final String PAGE_3 = "p. 3: Foram citados os notificantes da obra.";

    private final TurLuceneResultProcessor processor = new TurLuceneResultProcessor();

    @Test
    void aHitOnOnePageReturnsThatPageWholeAndMarked() throws Exception {
        Object pages = search(new TermQuery(new Term("text_pages", "notificantes")), PAGE_1, PAGE_2, PAGE_3);

        assertThat(pages).isEqualTo(List.of("p. 3: Foram citados os <mark>notificantes</mark> da obra."));
    }

    @Test
    void hitsOnSeveralPagesKeepTheirStoredOrder() throws Exception {
        Object pages = search(new TermQuery(new Term("text_pages", "ata")),
                "p. 1: A ata foi lida.", PAGE_2, "p. 3: A ata foi aprovada.");

        assertThat(pages).isEqualTo(List.of("p. 1: A <mark>ata</mark> foi lida.",
                "p. 3: A <mark>ata</mark> foi aprovada."));
    }

    @Test
    void aWordOnEveryPageReturnsNoMoreThanTheCap() throws Exception {
        String[] values = new String[TurSEHighlightedValues.MAX_VALUES + 2];
        for (int i = 0; i < values.length; i++) {
            values[i] = "p. " + (i + 1) + ": a obra seguiu.";
        }
        Object pages = search(new TermQuery(new Term("text_pages", "obra")), values);

        assertThat(pages).asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST)
                .hasSize(TurSEHighlightedValues.MAX_VALUES)
                .allSatisfy(page -> assertThat((String) page).contains("<mark>obra</mark>"));
    }

    @Test
    void noMatchReturnsEveryStoredPageWhole() throws Exception {
        Object pages = search(MatchAllDocsQuery.INSTANCE, PAGE_1, PAGE_2, PAGE_3);

        assertThat(pages).isEqualTo(List.of(PAGE_1, PAGE_2, PAGE_3));
    }

    @Test
    void aMatchOnALatePageOfALongDocumentIsFound() throws Exception {
        String[] values = new String[60];
        for (int i = 0; i < values.length; i++) {
            values[i] = "p. " + (i + 1) + ": " + "texto corrido da página sem nada a destacar. ".repeat(10);
        }
        values[57] = "p. 58: aqui aparecem os notificantes.";
        Object pages = search(new TermQuery(new Term("text_pages", "notificantes")), values);

        assertThat(pages).isEqualTo(List.of("p. 58: aqui aparecem os <mark>notificantes</mark>."));
    }

    @Test
    void aFieldStoredOnceStillReturnsOneString() throws Exception {
        Object page = search(new TermQuery(new Term("text_pages", "notificantes")), PAGE_3);

        assertThat(page).isInstanceOf(String.class);
        assertThat((String) page).contains("<mark>notificantes</mark>");
    }

    @Test
    void aOnePageDocumentOfADeclaredMultivaluedFieldReturnsItsPageWholeInAList() throws Exception {
        String longPage = "p. 1: " + "texto corrido da página sem nada a destacar. ".repeat(20)
                + "aqui aparecem os notificantes. " + "mais texto depois do trecho. ".repeat(20);
        Object pages = searchDeclared(new TermQuery(new Term("text_pages", "notificantes")), longPage);

        assertThat(pages).isEqualTo(List.of(longPage.replace("notificantes", "<mark>notificantes</mark>")));
    }

    @Test
    void aOnePageDocumentOfADeclaredMultivaluedFieldWithoutAMatchIsStillAList() throws Exception {
        Object pages = searchDeclared(MatchAllDocsQuery.INSTANCE, PAGE_1);

        assertThat(pages).isEqualTo(List.of(PAGE_1));
    }

    @Test
    void aOnePageMatchPastTheFirstTenThousandCharactersIsFound() throws Exception {
        String longPage = "p. 1: " + "texto corrido da página sem nada a destacar. ".repeat(300)
                + "aqui aparecem os notificantes.";
        Object pages = searchDeclared(new TermQuery(new Term("text_pages", "notificantes")), longPage);

        assertThat(pages).isEqualTo(List.of(longPage.replace("notificantes", "<mark>notificantes</mark>")));
    }

    @Test
    void aOnePageDocumentDeclaredOnlyBySiteFieldsIsAListToo() throws Exception {
        Object pages = search(MatchAllDocsQuery.INSTANCE, java.util.Set.of("text_pages"),
                TurSESearchField.builder().name("other").type(TurSEFieldType.TEXT).hl(1).build(), PAGE_1);

        assertThat(pages).isEqualTo(List.of(PAGE_1));
    }

    private Object searchDeclared(Query query, String... pages) throws Exception {
        return search(query, java.util.Set.of(), TurSESearchField.builder().name("text_pages")
                .type(TurSEFieldType.TEXT).hl(1).multiValued(true).build(), pages);
    }

    private Object search(Query query, String... pages) throws Exception {
        return search(query, java.util.Set.of(), TurSESearchField.builder().name("text_pages")
                .type(TurSEFieldType.TEXT).hl(1).build(), pages);
    }

    private Object search(Query query, java.util.Set<String> multiValued, TurSESearchField field,
            String... pages) throws Exception {
        ByteBuffersDirectory directory = new ByteBuffersDirectory();
        IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(new StandardAnalyzer()));
        Document doc = new Document();
        doc.add(new StringField("id", "doc-1", Field.Store.YES));
        for (String page : pages) {
            doc.add(new TextField("text_pages", page, Field.Store.YES));
        }
        writer.addDocument(doc);
        writer.commit();
        TurLuceneInstance instance = new TurLuceneInstance(writer, directory, Path.of("test-index"),
                new FacetsConfig());
        TurSESiteSettings site = TurSESiteSettings.builder().rowsPerPage(10).hl(1)
                .hlPre("<mark>").hlPost("</mark>").build();
        TurSEParameters params = mock(TurSEParameters.class);
        when(params.getCurrentPage()).thenReturn(1);
        when(params.getRows()).thenReturn(-1);
        try {
            TurSEResults results = processor.getResults(
                    new TurLuceneSearch(instance, site, query, params, multiValued),
                    List.of(), List.of(field), null, 0L);
            return results.getResults().getFirst().getFields().get("text_pages");
        } finally {
            instance.close();
        }
    }
}
