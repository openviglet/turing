/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package com.viglet.turing.sn.field;

import java.util.Collection;
import java.util.Objects;

import com.viglet.turing.api.exception.TurValidationException;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.persistence.model.sn.TurSNSiteFacetRangeEnum;
import com.viglet.turing.persistence.model.sn.field.TurSNSiteField;
import com.viglet.turing.persistence.model.sn.field.TurSNSiteFieldExt;

/**
 * Console-side restrictions for {@code DATE_RANGE} fields. Solr's
 * {@code DateRangeField} has no docValues: a field facet would return internal
 * prefix-tree cells, a range facet does not apply, and it cannot be sorted on
 * directly (only through a function such as {@code query(...)}).
 *
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
public final class TurSNDateRangeFieldRules {

    private TurSNDateRangeFieldRules() {
        throw new IllegalStateException("Utility class");
    }

    /** Rejects facet settings on a DATE_RANGE field. */
    public static void validateFieldExt(TurSNSiteFieldExt fieldExt) {
        if (fieldExt == null) {
            return;
        }
        validateFacet(fieldExt.getType(), fieldExt.getFacet(), fieldExt.getFacetRange());
    }

    /**
     * Rejects enabling a facet or a facet range on a DATE_RANGE field — also used
     * for per-profile facet overrides, where {@code null} means "not overridden".
     */
    public static void validateFacet(TurSEFieldType type, Integer facet, TurSNSiteFacetRangeEnum facetRange) {
        if (isInvalidFacet(type, facet)) {
            throw badRequest("A DATE_RANGE field cannot be a facet.");
        }
        if (isInvalidFacetRange(type, facetRange)) {
            throw badRequest("A DATE_RANGE field cannot have a facet range.");
        }
    }

    /** Whether the facet flag is switched on for a DATE_RANGE field, which is not allowed. */
    public static boolean isInvalidFacet(TurSEFieldType type, Integer facet) {
        return type == TurSEFieldType.DATE_RANGE && facet != null && facet == 1;
    }

    /** Whether a facet range other than DISABLED is set on a DATE_RANGE field, which is not allowed. */
    public static boolean isInvalidFacetRange(TurSEFieldType type, TurSNSiteFacetRangeEnum facetRange) {
        return type == TurSEFieldType.DATE_RANGE && facetRange != null
                && facetRange != TurSNSiteFacetRangeEnum.DISABLED;
    }

    /**
     * Rejects changing an existing field's type to or from DATE_RANGE: the Solr
     * field would change class on an index that may already hold documents, which
     * only a clean reindex can fix.
     */
    public static void validateTypeChange(TurSEFieldType previousType, TurSEFieldType newType) {
        if (!Objects.equals(previousType, newType)
                && (previousType == TurSEFieldType.DATE_RANGE || newType == TurSEFieldType.DATE_RANGE)) {
            throw badRequest("The type of an existing field cannot be changed to or from DATE_RANGE. "
                    + "Create a new field instead.");
        }
    }

    /** Rejects a DATE_RANGE field as the site's default date field (used for date sorting). */
    public static void validateDefaultDateField(String defaultDateField, Collection<TurSNSiteField> siteFields) {
        if (defaultDateField == null || siteFields == null) {
            return;
        }
        boolean isDateRange = siteFields.stream()
                .anyMatch(field -> defaultDateField.equals(field.getName())
                        && field.getType() == TurSEFieldType.DATE_RANGE);
        if (isDateRange) {
            throw badRequest("A DATE_RANGE field cannot be the default date field.");
        }
    }

    /** Rejects a DATE_RANGE field as a field-based custom sort level. */
    public static void validateSortField(String fieldName, Collection<TurSNSiteFieldExt> siteFieldExts) {
        if (isInvalidSortField(fieldName, siteFieldExts)) {
            throw badRequest("Cannot sort directly on DATE_RANGE field '" + fieldName + "'.");
        }
    }

    /** Whether {@code fieldName} names a DATE_RANGE field, which cannot be a field-based sort level. */
    public static boolean isInvalidSortField(String fieldName, Collection<TurSNSiteFieldExt> siteFieldExts) {
        if (fieldName == null || siteFieldExts == null) {
            return false;
        }
        return siteFieldExts.stream()
                .anyMatch(fieldExt -> fieldName.equals(fieldExt.getName())
                        && fieldExt.getType() == TurSEFieldType.DATE_RANGE);
    }

    /** Rendered by the global handler as HTTP 400 with the message in {@code detail}. */
    private static TurValidationException badRequest(String message) {
        return new TurValidationException(message);
    }
}
