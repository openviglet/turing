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

package com.viglet.turing.exchange.sn;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.viglet.turing.persistence.model.sn.TurSNSiteFacetRangeEnum;
import com.viglet.turing.persistence.model.sn.field.TurSNSiteFieldExt;
import com.viglet.turing.persistence.model.sn.sort.TurSNSiteCustomSort;
import com.viglet.turing.persistence.model.sn.sort.TurSNSiteCustomSortItem;
import com.viglet.turing.sn.field.TurSNDateRangeFieldRules;

/**
 * Brings the fields and custom sorts of an imported site in line with the
 * {@code DATE_RANGE} restrictions the console enforces (see
 * {@link TurSNDateRangeFieldRules}). An export edited by hand, or coming from
 * another installation, can carry states the console would refuse. The import
 * corrects them and reports each correction instead of rejecting the whole site.
 * <p>
 * {@code EXPRESSION} sort levels are left as they come: they are validated
 * against the search engine only when saved from the console, because the cores
 * may not exist yet during an import.
 *
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
final class TurSNSiteImportDateRangeCorrector {

    /**
     * @param customSorts the custom sorts that must be imported; a sort left without
     *                    levels by the correction is not included
     * @param warnings    one message per correction applied
     */
    record Result(List<TurSNSiteCustomSort> customSorts, List<String> warnings) {
    }

    private TurSNSiteImportDateRangeCorrector() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * Corrects the facet settings of {@code fieldExts} in place and filters the
     * levels of {@code customSorts}.
     */
    static Result correct(String siteName, Collection<TurSNSiteFieldExt> fieldExts,
            Collection<TurSNSiteCustomSort> customSorts) {
        List<String> warnings = new ArrayList<>();
        if (fieldExts != null) {
            fieldExts.forEach(fieldExt -> correctFacet(siteName, fieldExt, warnings));
        }
        List<TurSNSiteCustomSort> importable = new ArrayList<>();
        if (customSorts != null) {
            for (TurSNSiteCustomSort customSort : customSorts) {
                if (correctCustomSort(siteName, customSort, fieldExts, warnings)) {
                    importable.add(customSort);
                }
            }
        }
        return new Result(importable, warnings);
    }

    private static void correctFacet(String siteName, TurSNSiteFieldExt fieldExt, List<String> warnings) {
        if (fieldExt == null) {
            return;
        }
        if (TurSNDateRangeFieldRules.isInvalidFacet(fieldExt.getType(), fieldExt.getFacet())) {
            fieldExt.setFacet(0);
            warnings.add("Site '%s': DATE_RANGE field '%s' was imported with its facet disabled "
                    .formatted(siteName, fieldExt.getName())
                    + "because a DATE_RANGE field cannot be a facet.");
        }
        if (TurSNDateRangeFieldRules.isInvalidFacetRange(fieldExt.getType(), fieldExt.getFacetRange())) {
            fieldExt.setFacetRange(TurSNSiteFacetRangeEnum.DISABLED);
            warnings.add("Site '%s': DATE_RANGE field '%s' was imported with its facet range disabled "
                    .formatted(siteName, fieldExt.getName())
                    + "because a DATE_RANGE field cannot have a facet range.");
        }
    }

    /** @return whether the custom sort must still be imported */
    private static boolean correctCustomSort(String siteName, TurSNSiteCustomSort customSort,
            Collection<TurSNSiteFieldExt> fieldExts, List<String> warnings) {
        Set<TurSNSiteCustomSortItem> items = customSort.getItems();
        if (items == null || items.isEmpty()) {
            return true;
        }
        Set<TurSNSiteCustomSortItem> kept = new HashSet<>();
        for (TurSNSiteCustomSortItem item : items) {
            if (!item.isExpression()
                    && TurSNDateRangeFieldRules.isInvalidSortField(item.getFieldName(), fieldExts)) {
                warnings.add("Site '%s': level on DATE_RANGE field '%s' of custom sort '%s' was discarded "
                        .formatted(siteName, item.getFieldName(), customSort.getName())
                        + "because a DATE_RANGE field cannot be sorted on directly.");
            } else {
                kept.add(item);
            }
        }
        if (kept.size() == items.size()) {
            return true;
        }
        if (kept.isEmpty()) {
            warnings.add("Site '%s': custom sort '%s' was not imported because all of its levels sort on "
                    .formatted(siteName, customSort.getName())
                    + "DATE_RANGE fields.");
            return false;
        }
        customSort.setItems(kept);
        return true;
    }
}
