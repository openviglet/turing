package com.viglet.turing.sn.web.job;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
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
    void aFileWithNoTitleAndNoTextIsNamedByItsAddressMadeReadable() {
        assertThat(titleAfterFill(item(null), file(null, ""))).isEqualTo("Style Guide 2025");
    }

    @Test
    void aFileNameMadeReadableDropsTheCopyNumber() {
        assertThat(TurSNFileTitle.readable("Manual_formatacao-TCC_2025-2")).isEqualTo("Manual formatacao TCC 2025");
    }

    @Test
    void aCoverTitleWrappedOverTwoAllCapsLinesIsJoined() {
        assertThat(titleAfterFill(item(null), file(null, "MANUAL DE\nFORMATTING ACADEMIC WORK\n\nChapter one")))
                .isEqualTo("MANUAL DE FORMATTING ACADEMIC WORK");
    }

    @Test
    void aMixedCaseFirstLineIsNotJoinedWithTheNext() {
        assertThat(titleAfterFill(item(null), file(null, "Formatting guide\nFor academic work")))
                .isEqualTo("Formatting guide");
    }

    @Test
    void aWrappedHeadingStopsAtABlankLineAndAtTheLengthCap() {
        String long1 = "A".repeat(70);
        String long2 = "B".repeat(70);
        String long3 = "C".repeat(70);

        assertThat(titleAfterFill(item(null), file(null, "COURSE PLAN\n\nINTRODUCTION"))).isEqualTo("COURSE PLAN");
        assertThat(titleAfterFill(item(null), file(null, long1 + "\n" + long2 + "\n" + long3)))
                .isEqualTo(long1 + " " + long2);
    }

    @Test
    void aLetterheadSharedByTheBatchIsSkipped() {
        TurSNJobItem plan = item(null);
        TurSNJobItem rules = item(null);
        TurSNJobItem guide = item(null);

        TurSNFileTitle.fillMissing(List.of(
                new TurSNFileTitle.Sent(plan, file(null, "EXAMPLE SCHOOL OF ARTS\n\nCourse plan: Drawing 1\nbody")),
                new TurSNFileTitle.Sent(rules, file(null, "EXAMPLE SCHOOL OF ARTS\nLibrary regulations\nbody")),
                new TurSNFileTitle.Sent(guide, file(null, "STUDENT GUIDE\nbody"))));

        assertThat(plan.getAttributes()).containsEntry(TurSNFieldName.TITLE, "Course plan: Drawing 1");
        assertThat(rules.getAttributes()).containsEntry(TurSNFieldName.TITLE, "Library regulations");
        assertThat(guide.getAttributes()).containsEntry(TurSNFieldName.TITLE, "STUDENT GUIDE");
    }

    @Test
    void aLetterheadIsNotJoinedIntoTheHeadingAfterIt() {
        TurSNJobItem first = item(null);
        TurSNJobItem second = item(null);

        TurSNFileTitle.fillMissing(List.of(
                new TurSNFileTitle.Sent(first, file(null, "EXAMPLE SCHOOL OF ARTS\nMANUAL DE\nFORMATTING\nbody")),
                new TurSNFileTitle.Sent(second, file(null, "EXAMPLE SCHOOL OF ARTS\nSTUDENT GUIDE\nbody"))));

        assertThat(first.getAttributes()).containsEntry(TurSNFieldName.TITLE, "MANUAL DE FORMATTING");
        assertThat(second.getAttributes()).containsEntry(TurSNFieldName.TITLE, "STUDENT GUIDE");
    }

    @Test
    void aBatchOfOneCannotTellALetterheadFromATitle() {
        assertThat(titleAfterFill(item(null), file(null, "Example School of Arts\nLibrary regulations")))
                .isEqualTo("Example School of Arts");
    }

    @Test
    void aFileWhoseLinesAreAllLetterheadsIsNamedByItsAddress() {
        TurSNJobItem first = item(null);
        TurSNJobItem second = item(null);

        TurSNFileTitle.fillMissing(List.of(
                new TurSNFileTitle.Sent(first, file(null, "Example School of Arts")),
                new TurSNFileTitle.Sent(second, file(null, "Example School of Arts\nLibrary regulations"))));

        assertThat(first.getAttributes()).containsEntry(TurSNFieldName.TITLE, "Style Guide 2025");
        assertThat(second.getAttributes()).containsEntry(TurSNFieldName.TITLE, "Library regulations");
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
