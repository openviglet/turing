/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.sn;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.viglet.turing.commons.sn.bean.TurSNDuplicateCluster;
import com.viglet.turing.commons.sn.bean.TurSNDuplicateClusterMember;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.searchengine.result.TurSEResult;

/**
 * T1479 — folds the results of one page that carry the same value of a declared
 * key into one result: the same work indexed from two sources, a page on one
 * site and an item in a repository, both naming the same citable URL.
 *
 * <p>Identity here is declared, not inferred, so this is apart from T390's
 * vector clustering, but it answers in the same {@link TurSNDuplicateCluster}
 * contract: the head carries every member (itself first) with a {@code null}
 * similarity, and the other members leave the page. A client that already
 * renders a T390 cluster renders a fold with no change.
 *
 * <ul>
 *   <li>The key of a result is the first non-blank value among the site's key
 *       fields, in order ({@code work_id}, then {@code url}), so a document that
 *       names the work in its own field and one that only has it as its URL meet.</li>
 *   <li>The head is the member whose {@code source_apps} comes first in the
 *       site's source order; an unlisted source ranks after every listed one,
 *       and a tie keeps the better-ranked result. The head takes the position of
 *       the best-ranked member, so folding never moves a work down the page.</li>
 *   <li>A result with no key value is never folded.</li>
 * </ul>
 *
 * <p>{@link #fold} folds the page the engine returned: two copies on different
 * pages stay apart, and facet counts still count both. A document indexed while
 * the site names key fields also carries its key in {@link #FIELD}, so Solr and
 * Elasticsearch collapse the whole result set on it and {@link #foldGroup} picks
 * each group's head.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurSNKeyFold {

    /** The keyword field a document's fold key is indexed in, for the engines to collapse on. */
    public static final String FIELD = "fold_key";

    private TurSNKeyFold() {
    }

    /**
     * The value indexed in {@link #FIELD}: the document's key, or else its id, so
     * a document with no key is a group of its own and an engine that groups
     * missing values together never folds two of them.
     *
     * @param attributes the document's fields
     * @param keyFields  the site's key fields, in order
     * @return the value, or {@code null} when the document has neither
     */
    public static String indexKey(Map<String, Object> attributes, List<String> keyFields) {
        String key = keyOf(attributes, keyFields);
        return key != null ? key : attributes == null ? null : firstValue(attributes.get(TurSNFieldName.ID));
    }

    /**
     * Folds one group of results that share a key, as an engine collapsed them,
     * into its head: the member from the most preferred source, else the first.
     *
     * @param members     the group, best-ranked first
     * @param sourceOrder the preferred {@code source_apps} values, first wins
     * @return the head, carrying the group as its cluster; the only member as is
     */
    public static TurSEResult foldGroup(List<TurSEResult> members, List<String> sourceOrder) {
        return members.size() == 1 ? members.get(0) : head(members, sourceOrder);
    }

    /**
     * Splits a comma-separated site setting into its trimmed, non-blank items.
     *
     * @param setting the stored setting, or {@code null}
     * @return the items in order; empty when the setting is unset
     */
    public static List<String> parseList(String setting) {
        if (setting == null || setting.isBlank()) {
            return List.of();
        }
        return Arrays.stream(setting.split(",")).map(String::trim).filter(item -> !item.isEmpty())
                .distinct().toList();
    }

    /**
     * Folds the page by the key fields.
     *
     * @param results     the page, in rank order; the list is not modified, each
     *                    head is given its cluster
     * @param keyFields   the key fields, in order; empty leaves the page as is
     * @param sourceOrder the preferred {@code source_apps} values, first wins
     * @return the folded page, in rank order
     */
    public static List<TurSEResult> fold(List<TurSEResult> results, List<String> keyFields,
            List<String> sourceOrder) {
        if (results == null || results.size() < 2 || keyFields == null || keyFields.isEmpty()) {
            return results;
        }
        // Slots in first-seen order: a keyed work's slot is where its best-ranked member stood.
        Map<Object, List<TurSEResult>> slots = new LinkedHashMap<>();
        for (TurSEResult result : results) {
            String key = keyOf(result, keyFields);
            Object slot = key == null ? new Object() : key;
            slots.computeIfAbsent(slot, s -> new ArrayList<>()).add(result);
        }
        if (slots.size() == results.size()) {
            return results;
        }
        List<TurSEResult> folded = new ArrayList<>(slots.size());
        for (List<TurSEResult> members : slots.values()) {
            folded.add(members.size() == 1 ? members.get(0) : head(members, sourceOrder));
        }
        return folded;
    }

    /** The key value of a result: the first non-blank value among the key fields. */
    static String keyOf(TurSEResult result, List<String> keyFields) {
        return keyOf(result.getFields(), keyFields);
    }

    /**
     * The key value of a document's fields (a result's, or a retrieved chunk's
     * metadata): the first non-blank value among the key fields, in order.
     *
     * @param fields    the document's fields, or {@code null}
     * @param keyFields the site's key fields, in order
     * @return the key, or {@code null} when no key field has a value
     */
    public static String keyOf(Map<String, Object> fields, List<String> keyFields) {
        if (fields == null || keyFields == null) {
            return null;
        }
        for (String field : keyFields) {
            String value = firstValue(fields.get(field));
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static TurSEResult head(List<TurSEResult> members, List<String> sourceOrder) {
        TurSEResult head = members.get(0);
        int best = sourceRank(head, sourceOrder);
        for (TurSEResult member : members) {
            int rank = sourceRank(member, sourceOrder);
            if (rank < best) {
                head = member;
                best = rank;
            }
        }
        List<TurSNDuplicateClusterMember> clusterMembers = new ArrayList<>(members.size());
        clusterMembers.add(toMember(head));
        for (TurSEResult member : members) {
            if (member != head) {
                clusterMembers.add(toMember(member));
            }
        }
        head.setDuplicateCluster(new TurSNDuplicateCluster(clusterMembers.get(0).id(),
                clusterMembers.size(), true, clusterMembers));
        return head;
    }

    private static int sourceRank(TurSEResult result, List<String> sourceOrder) {
        return sourceRank(result.getFields(), sourceOrder);
    }

    /**
     * A document's place in the preferred source order, read from its
     * {@code source_apps}: lower is preferred, {@link Integer#MAX_VALUE} when no
     * source of it is listed.
     *
     * @param fields      the document's fields, or {@code null}
     * @param sourceOrder the preferred sources, first wins
     * @return the rank
     */
    public static int sourceRank(Map<String, Object> fields, List<String> sourceOrder) {
        if (sourceOrder == null || sourceOrder.isEmpty() || fields == null) {
            return Integer.MAX_VALUE;
        }
        Object sources = fields.get(TurSNFieldName.SOURCE_APPS);
        int best = Integer.MAX_VALUE;
        for (String source : values(sources)) {
            int index = sourceOrder.indexOf(source);
            if (index >= 0 && index < best) {
                best = index;
            }
        }
        return best;
    }

    private static TurSNDuplicateClusterMember toMember(TurSEResult result) {
        Map<String, Object> fields = result.getFields();
        return new TurSNDuplicateClusterMember(
                firstValue(fields.get(TurSNFieldName.ID)),
                firstValue(fields.get(TurSNFieldName.TITLE)),
                firstValue(fields.get(TurSNFieldName.TYPE)),
                firstValue(fields.get(TurSNFieldName.URL)),
                firstValue(fields.get(TurSNFieldName.SOURCE_APPS)),
                null);
    }

    private static List<String> values(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof Collection<?> many) {
            return many.stream().filter(v -> v != null).map(v -> v.toString().trim())
                    .filter(v -> !v.isEmpty()).toList();
        }
        String single = value.toString().trim();
        return single.isEmpty() ? List.of() : List.of(single);
    }

    private static String firstValue(Object value) {
        List<String> all = values(value);
        return all.isEmpty() ? null : all.get(0);
    }
}
