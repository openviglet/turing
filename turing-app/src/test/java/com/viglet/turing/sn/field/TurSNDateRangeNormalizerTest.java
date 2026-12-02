package com.viglet.turing.sn.field;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Unit tests for {@link TurSNDateRangeNormalizer}.
 *
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
class TurSNDateRangeNormalizerTest {

    @Test
    void objectWithBothBoundsBecomesSolrRange() {
        assertThat(TurSNDateRangeNormalizer.normalize("periodo",
                Map.of("start", "2026-03-01", "end", "2026-06-30")))
                .containsExactly("[2026-03-01 TO 2026-06-30]");
    }

    @Test
    void missingNullOrStarBoundIsOpen() {
        Map<String, Object> nullEnd = new HashMap<>();
        nullEnd.put("start", "2026-03-01");
        nullEnd.put("end", null);

        assertThat(TurSNDateRangeNormalizer.normalizeSingle(Map.of("start", "2026-03-01")))
                .contains("[2026-03-01 TO *]");
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(nullEnd)).contains("[2026-03-01 TO *]");
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(Map.of("start", "*", "end", "2026-06-30")))
                .contains("[* TO 2026-06-30]");
    }

    @Test
    void objectWithoutAnyBoundIsInvalid() {
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(Map.of())).isEmpty();
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(Map.of("start", "*", "end", ""))).isEmpty();
    }

    @Test
    void jsonObjectIsSupported() {
        JSONObject json = new JSONObject().put("start", "2026-03-01").put("end", JSONObject.NULL);
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(json)).contains("[2026-03-01 TO *]");
    }

    @Test
    void listAndJsonArrayYieldOneRangePerValidItem() {
        List<Object> offers = List.of(
                Map.of("start", "2026-01-01", "end", "2026-02-28"),
                "[2026-06-01 TO 2026-07-31]",
                "garbage");
        assertThat(TurSNDateRangeNormalizer.normalize("periodo", offers))
                .containsExactly("[2026-01-01 TO 2026-02-28]", "[2026-06-01 TO 2026-07-31]");

        JSONArray array = new JSONArray()
                .put(new JSONObject().put("start", "2026-01-01").put("end", "2026-02-28"))
                .put("2026-11");
        assertThat(TurSNDateRangeNormalizer.normalize("periodo", array))
                .containsExactly("[2026-01-01 TO 2026-02-28]", "2026-11");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "[2026-03-01 TO 2026-06-30]|[2026-03-01 TO 2026-06-30]",
            "  [ 2026-03-01   TO   *  ]  |[2026-03-01 TO *]",
            "[2026-03 TO 2026-03-15T10:30:00Z]|[2026-03 TO 2026-03-15T10:30:00Z]",
            "2026-11|2026-11",
            "2026|2026",
            "2026-11-29T14:00:00.5Z|2026-11-29T14:00:00.5Z"
    })
    void validStringsArePassedThroughCanonicalized(String input, String expected) {
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(input)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "   ", "not-a-date", "2026-13-01", "2026-02-30", "[2026-03-01 TO]",
            "[NOW TO NOW]", "[2026-03-01 TO NOW/DAY]", "2026/03/01", "{2026-03-01 TO 2026-06-30}"
    })
    void invalidStringsAreRejected(String input) {
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(input)).isEmpty();
    }

    @Test
    void startAfterEndIsRejected() {
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(
                Map.of("start", "2026-12-31", "end", "2026-01-01"))).isEmpty();
        assertThat(TurSNDateRangeNormalizer.normalizeSingle("[2026-12-31 TO 2026-01-01]")).isEmpty();
    }

    @Test
    void truncatedEndCoversItsWholePeriod() {
        // "2026-03" ends on 2026-03-31, so a start inside March is still valid.
        assertThat(TurSNDateRangeNormalizer.normalizeSingle("[2026-03-20 TO 2026-03]"))
                .contains("[2026-03-20 TO 2026-03]");
        assertThat(TurSNDateRangeNormalizer.normalizeSingle("[2026-04-01 TO 2026-03]")).isEmpty();
        // Same instant on both sides is a valid one-point range.
        assertThat(TurSNDateRangeNormalizer.normalizeSingle("[2026-03-01 TO 2026-03-01]"))
                .contains("[2026-03-01 TO 2026-03-01]");
    }

    @Test
    void javaDateTypesAreConverted() {
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(Map.of(
                "start", LocalDate.of(2026, 3, 1),
                "end", Instant.parse("2026-06-30T12:00:00.123456Z"))))
                .contains("[2026-03-01 TO 2026-06-30T12:00:00.123Z]");
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(Date.from(Instant.parse("2026-03-01T00:00:00Z"))))
                .contains("2026-03-01T00:00:00Z");
    }

    @Test
    void offsetDateTimesAreConvertedToUtc() {
        // A course ending at the end of the local (Brasília) day.
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(Map.of(
                "start", "2026-03-01T00:00:00-03:00",
                "end", "2026-11-29T23:59:59-03:00")))
                .contains("[2026-03-01T03:00:00Z TO 2026-11-30T02:59:59Z]");
        assertThat(TurSNDateRangeNormalizer.normalizeSingle("[2026-03-01T08:00+05:30 TO *]"))
                .contains("[2026-03-01T02:30:00Z TO *]");
        assertThat(TurSNDateRangeNormalizer.normalizeSingle("2026-11-29T10:15:30.123456-03:00"))
                .contains("2026-11-29T13:15:30.123Z");
    }

    @Test
    void offsetsAreUsedWhenComparingBounds() {
        // 22:00 at -03:00 is 01:00Z on the next day, i.e. after a 00:30Z end.
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(
                "[2026-11-29T22:00:00-03:00 TO 2026-11-30T00:30:00Z]")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "2026-11-29-03:00", "2026-11-29T23-03:00", "2026-11-29T23:59:59-3:00",
            "2026-11-29T25:00:00-03:00", "2026-11-29T23:59:59-03"
    })
    void malformedOffsetDateTimesAreRejected(String input) {
        assertThat(TurSNDateRangeNormalizer.normalizeSingle(input)).isEmpty();
    }

    @Test
    void nullAndUnsupportedValuesYieldNothing() {
        assertThat(TurSNDateRangeNormalizer.normalize("periodo", null)).isEmpty();
        assertThat(TurSNDateRangeNormalizer.normalize("periodo", 42)).isEmpty();
    }
}
