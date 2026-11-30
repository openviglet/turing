package com.viglet.turing.sn.field;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.persistence.model.sn.TurSNSiteFacetRangeEnum;
import com.viglet.turing.persistence.model.sn.field.TurSNSiteField;
import com.viglet.turing.persistence.model.sn.field.TurSNSiteFieldExt;

/**
 * Unit tests for {@link TurSNDateRangeFieldRules}.
 *
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
class TurSNDateRangeFieldRulesTest {

    private static TurSNSiteFieldExt fieldExt(TurSEFieldType type, int facet, TurSNSiteFacetRangeEnum range) {
        TurSNSiteFieldExt fieldExt = new TurSNSiteFieldExt();
        fieldExt.setName("periodo");
        fieldExt.setType(type);
        fieldExt.setFacet(facet);
        fieldExt.setFacetRange(range);
        return fieldExt;
    }

    @Test
    void dateRangeWithoutFacetIsAccepted() {
        assertThatCode(() -> TurSNDateRangeFieldRules.validateFieldExt(
                fieldExt(TurSEFieldType.DATE_RANGE, 0, TurSNSiteFacetRangeEnum.DISABLED)))
                .doesNotThrowAnyException();
        assertThatCode(() -> TurSNDateRangeFieldRules.validateFieldExt(
                fieldExt(TurSEFieldType.DATE_RANGE, 0, null)))
                .doesNotThrowAnyException();
    }

    @Test
    void dateRangeFacetIsRejected() {
        assertThatThrownBy(() -> TurSNDateRangeFieldRules.validateFieldExt(
                fieldExt(TurSEFieldType.DATE_RANGE, 1, TurSNSiteFacetRangeEnum.DISABLED)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("cannot be a facet");
        assertThatThrownBy(() -> TurSNDateRangeFieldRules.validateFieldExt(
                fieldExt(TurSEFieldType.DATE_RANGE, 0, TurSNSiteFacetRangeEnum.MONTH)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("facet range");
    }

    @Test
    void profileOverrideOnlyRejectsEnablingFacetOnDateRange() {
        // null = "not overridden" in a per-profile facet override
        assertThatCode(() -> TurSNDateRangeFieldRules.validateFacet(TurSEFieldType.DATE_RANGE, null, null))
                .doesNotThrowAnyException();
        assertThatCode(() -> TurSNDateRangeFieldRules.validateFacet(TurSEFieldType.DATE_RANGE, 0, null))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> TurSNDateRangeFieldRules.validateFacet(TurSEFieldType.DATE_RANGE, 1, null))
                .isInstanceOf(ResponseStatusException.class);
        assertThatCode(() -> TurSNDateRangeFieldRules.validateFacet(TurSEFieldType.STRING, 1, null))
                .doesNotThrowAnyException();
    }

    @Test
    void otherTypesKeepFacetSettings() {
        assertThatCode(() -> TurSNDateRangeFieldRules.validateFieldExt(
                fieldExt(TurSEFieldType.DATE, 1, TurSNSiteFacetRangeEnum.MONTH)))
                .doesNotThrowAnyException();
    }

    @Test
    void typeChangeToOrFromDateRangeIsRejected() {
        assertThatThrownBy(() -> TurSNDateRangeFieldRules.validateTypeChange(
                TurSEFieldType.DATE, TurSEFieldType.DATE_RANGE))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> TurSNDateRangeFieldRules.validateTypeChange(
                TurSEFieldType.DATE_RANGE, TurSEFieldType.STRING))
                .isInstanceOf(ResponseStatusException.class);
        assertThatCode(() -> TurSNDateRangeFieldRules.validateTypeChange(
                TurSEFieldType.DATE_RANGE, TurSEFieldType.DATE_RANGE))
                .doesNotThrowAnyException();
        assertThatCode(() -> TurSNDateRangeFieldRules.validateTypeChange(
                TurSEFieldType.STRING, TurSEFieldType.TEXT))
                .doesNotThrowAnyException();
    }

    @Test
    void dateRangeCannotBeDefaultDateField() {
        List<TurSNSiteField> fields = List.of(
                TurSNSiteField.builder().name("periodo").type(TurSEFieldType.DATE_RANGE).build(),
                TurSNSiteField.builder().name("publication_date").type(TurSEFieldType.DATE).build());

        assertThatThrownBy(() -> TurSNDateRangeFieldRules.validateDefaultDateField("periodo", fields))
                .isInstanceOf(ResponseStatusException.class);
        assertThatCode(() -> TurSNDateRangeFieldRules.validateDefaultDateField("publication_date", fields))
                .doesNotThrowAnyException();
        assertThatCode(() -> TurSNDateRangeFieldRules.validateDefaultDateField(null, fields))
                .doesNotThrowAnyException();
        assertThatCode(() -> TurSNDateRangeFieldRules.validateDefaultDateField("periodo", null))
                .doesNotThrowAnyException();
    }

    @Test
    void dateRangeCannotBeSortField() {
        List<TurSNSiteFieldExt> fieldExts = List.of(
                fieldExt(TurSEFieldType.DATE_RANGE, 0, null));

        assertThatThrownBy(() -> TurSNDateRangeFieldRules.validateSortField("periodo", fieldExts))
                .isInstanceOf(ResponseStatusException.class);
        assertThatCode(() -> TurSNDateRangeFieldRules.validateSortField("title", fieldExts))
                .doesNotThrowAnyException();
    }
}
