package com.viglet.turing.sn.web.job;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.junit.jupiter.api.Test;

import com.viglet.turing.client.sn.job.TurSNJobAction;
import com.viglet.turing.client.sn.job.TurSNJobItem;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.shared.utils.TurTikaFileAttributes;

/**
 * T1433 — a document sent with its file and no title is named by the file.
 */
class TurSNFileTitleTest {

    private static final String URL = "https://site.example.org/wp-content/uploads/2025/03/Style_Guide_2025.pdf";

    private static TurSNJobItem item(String title) {
        TurSNJobItem item = new TurSNJobItem();
        item.setTurSNJobAction(TurSNJobAction.CREATE);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put(TurSNFieldName.ID, "site:post:20");
        attributes.put(TurSNFieldName.URL, URL);
        if (title != null) {
            attributes.put(TurSNFieldName.TITLE, title);
        }
        item.setAttributes(attributes);
        return item;
    }

    private static TurTikaFileAttributes file(String metadataTitle, String content) {
        Metadata metadata = new Metadata();
        if (metadataTitle != null) {
            metadata.set(TikaCoreProperties.TITLE, metadataTitle);
        }
        return new TurTikaFileAttributes(null, content, metadata);
    }

    private static Object titleAfterFill(TurSNJobItem item, TurTikaFileAttributes file) {
        TurSNFileTitle.fillMissing(item, file);
        return item.getAttributes().get(TurSNFieldName.TITLE);
    }

    @Test
    void theFilesMetadataTitleComesFirst() {
        assertThat(titleAfterFill(item(null), file("Academic Writing Style Guide", "\n\nCHAPTER ONE\nbody")))
                .isEqualTo("Academic Writing Style Guide");
    }

    @Test
    void withoutOneTheFirstNonEmptyLineNamesIt() {
        assertThat(titleAfterFill(item(null), file("  ", "\n \n  ACADEMIC   WRITING STYLE GUIDE \nbody")))
                .isEqualTo("ACADEMIC WRITING STYLE GUIDE");
    }

    @Test
    void aLongFirstLineIsCutAtAWord() {
        String line = "word ".repeat(60).trim();

        Object title = titleAfterFill(item(null), file(null, line));

        assertThat(title.toString()).endsWith("word…").hasSizeLessThanOrEqualTo(TurSNFileTitle.MAX_LENGTH + 1);
    }

    @Test
    void aFileWithNoTitleAndNoTextIsNamedByItsAddress() {
        assertThat(titleAfterFill(item(null), file(null, ""))).isEqualTo("Style_Guide_2025");
    }

    @Test
    void aBlankTitleIsMissing() {
        assertThat(titleAfterFill(item(" "), file("Academic Writing Style Guide", ""))).isEqualTo("Academic Writing Style Guide");
    }

    @Test
    void aTitleTheSourceSentIsNeverTouched() {
        assertThat(titleAfterFill(item("Style guide"), file("Academic Writing Style Guide", "x"))).isEqualTo("Style guide");
    }

    @Test
    void aTitleThatOnlyRestatesTheFileNameIsReplaced() {
        // The upload's name, spaces where the stored file has underscores.
        assertThat(titleAfterFill(item("Style Guide 2025"), file("Academic Writing Style Guide", "")))
                .isEqualTo("Academic Writing Style Guide");
    }

    @Test
    void aRestatedFileNameStaysWhenTheFileHasNoTitleAndNoText() {
        assertThat(titleAfterFill(item("Style_Guide_2025"), file(null, " "))).isEqualTo("Style_Guide_2025");
    }

    @Test
    void theNumberACmsAddsToARepeatedNameIsNoPartOfIt() {
        assertThat(TurSNFileTitle.restatesFileName("Style_Guide_2025", "Style_Guide_2025-2")).isTrue();
    }

    @Test
    void aTitleTypedInAnotherCaseIsNoFileName() {
        assertThat(TurSNFileTitle.restatesFileName("Regulations", "regulations")).isFalse();
        assertThat(TurSNFileTitle.restatesFileName("Regulations 2025", "Style_Guide_2025")).isFalse();
    }

    @Test
    void aDeleteOrAnItemWithNoFileIsLeftAlone() {
        TurSNJobItem delete = item(null);
        delete.setTurSNJobAction(TurSNJobAction.DELETE);

        assertThat(titleAfterFill(delete, file("Academic Writing Style Guide", ""))).isNull();
        assertThat(titleAfterFill(item(null), null)).isNull();
    }
}
