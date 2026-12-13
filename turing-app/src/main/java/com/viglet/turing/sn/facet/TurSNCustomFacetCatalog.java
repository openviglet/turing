/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.viglet.turing.sn.facet;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.viglet.turing.searchengine.facet.TurSECustomFacetSpan;
import com.viglet.turing.searchengine.spi.TurSECustomFacet;
import com.viglet.turing.sn.api.TurSNSiteCustomFacets;
import com.viglet.turing.sn.api.TurSNSiteFieldExts;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacet;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacetItem;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;

/**
 * T1310 — a site's custom facets as the engines read them through the site search
 * SPI: each facet on an enabled field, by position then name, with its labelled
 * items by position then label and the range each stands for, built by
 * {@link TurSNCustomFacetFilterQuery} so one item cannot mean two ranges on two
 * engines. Moved out of the Lucene engine's {@code TurLuceneCustomFacets}, which
 * built the same definitions from sn's entities.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Component
public class TurSNCustomFacetCatalog {

    private final TurSNSiteFieldExts turSNSiteFieldExtRepository;
    private final TurSNSiteCustomFacets turSNSiteCustomFacetRepository;

    public TurSNCustomFacetCatalog(TurSNSiteFieldExts turSNSiteFieldExtRepository,
            TurSNSiteCustomFacets turSNSiteCustomFacetRepository) {
        this.turSNSiteFieldExtRepository = turSNSiteFieldExtRepository;
        this.turSNSiteCustomFacetRepository = turSNSiteCustomFacetRepository;
    }

    /** The site's custom facets on enabled fields, by position then name. */
    public List<TurSECustomFacet> customFacets(TurSNSite turSNSite) {
        List<TurSNSiteFieldExt> enabledFields = turSNSiteFieldExtRepository.findByTurSNSiteAndEnabled(turSNSite, 1);
        if (enabledFields == null || enabledFields.isEmpty()) {
            return List.of();
        }
        Map<String, TurSNSiteFieldExt> fieldById = enabledFields.stream()
                .filter(field -> field.getId() != null)
                .collect(Collectors.toMap(TurSNSiteFieldExt::getId, Function.identity(), (a, b) -> a));
        Map<String, TurSECustomFacet> byName = turSNSiteCustomFacetRepository.findByFieldExtsWithDetails(enabledFields)
                .stream()
                .filter(facet -> facet.getName() != null && facet.getTurSNSiteFieldExt() != null)
                .filter(facet -> fieldById.containsKey(facet.getTurSNSiteFieldExt().getId()))
                .sorted(Comparator.comparing(TurSNCustomFacetCatalog::position)
                        .thenComparing(TurSNSiteCustomFacet::getName, String::compareToIgnoreCase))
                .collect(Collectors.toMap(TurSNSiteCustomFacet::getName,
                        facet -> toCustomFacet(facet, fieldById.get(facet.getTurSNSiteFieldExt().getId())),
                        (a, b) -> a, java.util.LinkedHashMap::new));
        return List.copyOf(byName.values());
    }

    /**
     * T1310 — every custom facet on {@code enabledFields}, in the store's order,
     * with all of its items in the store's order: what Solr plans its facet and
     * filter queries from, matching each facet to its field among
     * {@code enabledFields} by id.
     */
    public List<TurSECustomFacet> fieldCustomFacets(List<TurSNSiteFieldExt> enabledFields) {
        if (enabledFields == null || enabledFields.isEmpty()) {
            return List.of();
        }
        return toFieldCustomFacets(turSNSiteCustomFacetRepository.findByFieldExtsWithDetails(enabledFields),
                enabledFields);
    }

    /**
     * T1310 — {@code facets} as {@link #fieldCustomFacets} answers them, each matched
     * to its field among {@code enabledFields} by id (else the field it names).
     */
    public static List<TurSECustomFacet> toFieldCustomFacets(List<TurSNSiteCustomFacet> facets,
            List<TurSNSiteFieldExt> enabledFields) {
        Map<String, TurSNSiteFieldExt> fieldById = enabledFields.stream()
                .filter(field -> field.getId() != null)
                .collect(Collectors.toMap(TurSNSiteFieldExt::getId, Function.identity(), (a, b) -> a));
        return facets.stream()
                .map(facet -> {
                    TurSNSiteFieldExt field = facet.getTurSNSiteFieldExt() == null ? null
                            : fieldById.getOrDefault(facet.getTurSNSiteFieldExt().getId(),
                                    facet.getTurSNSiteFieldExt());
                    List<TurSNSiteCustomFacetItem> items = facet.getItems() == null ? List.of()
                            : List.copyOf(facet.getItems());
                    // T1481 — and the items its span generates, which Solr plans like the rest.
                    return toCustomFacet(facet, field, field == null ? items
                            : TurSNCustomFacetSpans.withGenerated(facet, items, field.getType()));
                })
                .toList();
    }

    private static TurSECustomFacet toCustomFacet(TurSNSiteCustomFacet facet, TurSNSiteFieldExt field) {
        return toCustomFacet(facet, field, orderedItems(facet, field));
    }

    private static TurSECustomFacet toCustomFacet(TurSNSiteCustomFacet facet, TurSNSiteFieldExt field,
            List<TurSNSiteCustomFacetItem> facetItems) {
        List<TurSECustomFacet.Item> items = field == null ? List.of() : facetItems.stream()
                .map(item -> toItem(facet, field, item))
                .toList();
        return new TurSECustomFacet(facet.getName(), facet.getFacetPosition(), items,
                field == null ? null : field.getId(), facet.getEndField(), facet.getFacetType(),
                facet.getFacetItemType());
    }

    private static TurSECustomFacet.Item toItem(TurSNSiteCustomFacet facet, TurSNSiteFieldExt field,
            TurSNSiteCustomFacetItem item) {
        String fq = TurSNCustomFacetFilterQuery.of(field.getName(), field.getType(), item);
        String endField = facet.getEndField();
        TurSECustomFacetSpan span = endField == null || endField.isBlank() ? null
                : TurSNCustomFacetFilterQuery.span(field.getName(), endField, field.getType(), item);
        return new TurSECustomFacet.Item(item.getLabel(), item.getLabels(), field.getName(), field.getType(),
                fq.substring(fq.indexOf(':') + 1), span, item.getPosition());
    }

    private static int position(TurSNSiteCustomFacet facet) {
        Integer position = facet.getFacetPosition();
        return position != null && position > 0 ? position : Integer.MAX_VALUE;
    }

    /**
     * Items with a label, by position then label, as Solr lists them: the declared
     * ones and those the facet's span generates (T1481).
     */
    private static List<TurSNSiteCustomFacetItem> orderedItems(TurSNSiteCustomFacet facet,
            TurSNSiteFieldExt field) {
        List<TurSNSiteCustomFacetItem> declared = facet.getItems() == null ? List.of()
                : List.copyOf(facet.getItems());
        List<TurSNSiteCustomFacetItem> all = field == null ? declared
                : TurSNCustomFacetSpans.withGenerated(facet, declared, field.getType());
        return all.stream()
                .filter(item -> item.getLabel() != null && !item.getLabel().isBlank())
                .sorted(Comparator.comparing((TurSNSiteCustomFacetItem item) ->
                        item.getPosition() != null && item.getPosition() > 0 ? item.getPosition()
                                : Integer.MAX_VALUE)
                        .thenComparing(TurSNSiteCustomFacetItem::getLabel, String::compareToIgnoreCase))
                .toList();
    }
}
