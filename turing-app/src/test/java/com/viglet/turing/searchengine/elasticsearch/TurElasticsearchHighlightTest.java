package com.viglet.turing.searchengine.elasticsearch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.searchengine.spi.TurSESearchField;
import com.viglet.turing.searchengine.spi.TurSESiteSettings;

/**
 * T1485 — the Elasticsearch SN search highlights the site's highlighted text fields and puts
 * the highlight in place of the stored value, as Solr and Lucene do.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurElasticsearchHighlightTest {

    private static final TurSESiteSettings SITE = TurSESiteSettings.builder().hl(1).build();

    private static TurSESearchField field(String name, TurSEFieldType type, int hl) {
        return TurSESearchField.builder().name(name).type(type).hl(hl).build();
    }

    @Test
    void onlyHighlightedTextFieldsThatAreNoIdentifierAreAskedFor() {
        List<TurSESearchField> enabled = List.of(
                field("text", TurSEFieldType.TEXT, 1),
                field("category", TurSEFieldType.STRING, 1),
                field("title", TurSEFieldType.TEXT, 0),
                field("price", TurSEFieldType.INT, 1),
                field("id", TurSEFieldType.STRING, 1),
                field("url", TurSEFieldType.STRING, 1));

        assertThat(TurElasticsearchHighlight.fields(SITE, enabled, true))
                .extracting(TurSESearchField::name).containsExactly("text", "category");
    }

    @Test
    void aSiteOrACallerThatTurnsHighlightingOffGetsNone() {
        List<TurSESearchField> enabled = List.of(field("text", TurSEFieldType.TEXT, 1));

        assertThat(TurElasticsearchHighlight.fields(SITE, enabled, false)).isEmpty();
        assertThat(TurElasticsearchHighlight.fields(TurSESiteSettings.builder().hl(0).build(), enabled, true))
                .isEmpty();
    }

    @Test
    void theHighlightReplacesTheStoredValueAndAPageListKeepsItsMatchedPages() {
        List<TurSESearchField> fields = List.of(field("title", TurSEFieldType.TEXT, 1),
                field("text_pages", TurSEFieldType.TEXT, 1));
        Map<String, Object> source = Map.of("id", "1", "title", "A report",
                "text_pages", List.of("p. 1: a ata", "p. 3: os notificantes"));

        Map<String, Object> merged = TurElasticsearchHighlight.merge(source,
                Map.of("title", List.of("A <em>report</em>"),
                        "text_pages", List.of("p. 3: os <em>notificantes</em>")),
                fields);

        assertThat(merged).containsEntry("id", "1")
                .containsEntry("title", "A <em>report</em>")
                .containsEntry("text_pages", List.of("p. 3: os <em>notificantes</em>"));
        assertThat(TurElasticsearchHighlight.merge(source, Map.of(), fields)).isSameAs(source);
    }

    @Test
    void aOnePageDocumentOfADeclaredMultivaluedFieldKeepsAList() {
        List<TurSESearchField> fields = List.of(TurSESearchField.builder().name("text_pages")
                .type(TurSEFieldType.TEXT).hl(1).multiValued(true).build());
        Map<String, Object> source = Map.of("id", "1", "text_pages", List.of("p. 1: os notificantes"));

        Map<String, Object> merged = TurElasticsearchHighlight.merge(source,
                Map.of("text_pages", List.of("p. 1: os <em>notificantes</em>")), fields);

        assertThat(merged).containsEntry("text_pages", List.of("p. 1: os <em>notificantes</em>"));
    }
}
