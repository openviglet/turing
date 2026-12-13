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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.sn.bean.TurSNDuplicateCluster;
import com.viglet.turing.commons.sn.bean.TurSNDuplicateClusterMember;
import com.viglet.turing.searchengine.result.TurSEResult;

/**
 * T1479 — folding a page by a declared key.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNKeyFoldTest {

    private static final String HANDLE = "https://repo.example.org/handle/1/147";
    private static final List<String> KEYS = List.of("work_id", "url");

    private static TurSEResult result(String id, String source, String url, String workId) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("id", id);
        fields.put("title", "Title " + id);
        fields.put("source_apps", source);
        if (url != null) {
            fields.put("url", url);
        }
        if (workId != null) {
            fields.put("work_id", workId);
        }
        return TurSEResult.builder().fields(fields).build();
    }

    private static List<String> ids(List<TurSEResult> results) {
        return results.stream().map(r -> (String) r.getFields().get("id")).toList();
    }

    @Test
    void aPageAndARepositoryItemNamingOneWorkFoldIntoThePreferredSource() {
        TurSEResult page = result("page-1", "projects", "https://projects.example.org/report", HANDLE);
        TurSEResult other = result("other", "projects", "https://projects.example.org/other", null);
        TurSEResult item = result("item-147", "repository", HANDLE, null);

        List<TurSEResult> folded = TurSNKeyFold.fold(List.of(page, other, item), KEYS,
                List.of("repository", "projects"));

        // The repository item heads the work, in the page's place (first), not its own (third).
        assertThat(ids(folded)).containsExactly("item-147", "other");
        TurSNDuplicateCluster cluster = folded.get(0).getDuplicateCluster();
        assertThat(cluster.canonicalId()).isEqualTo("item-147");
        assertThat(cluster.size()).isEqualTo(2);
        assertThat(cluster.duplicate()).isTrue();
        assertThat(cluster.members()).extracting(TurSNDuplicateClusterMember::id)
                .containsExactly("item-147", "page-1");
        assertThat(cluster.members()).extracting(TurSNDuplicateClusterMember::source)
                .containsExactly("repository", "projects");
        assertThat(cluster.members()).extracting(TurSNDuplicateClusterMember::similarity)
                .containsOnlyNulls();
        assertThat(folded.get(1).getDuplicateCluster()).isNull();
    }

    @Test
    void withoutASourceOrderTheBetterRankedResultHeads() {
        TurSEResult page = result("page-1", "projects", "https://projects.example.org/report", HANDLE);
        TurSEResult item = result("item-147", "repository", HANDLE, null);

        List<TurSEResult> folded = TurSNKeyFold.fold(List.of(page, item), KEYS, List.of());

        assertThat(ids(folded)).containsExactly("page-1");
        assertThat(folded.get(0).getDuplicateCluster().members())
                .extracting(TurSNDuplicateClusterMember::id).containsExactly("page-1", "item-147");
    }

    @Test
    void anUnlistedSourceRanksAfterEveryListedOne() {
        TurSEResult unlisted = result("a", "elsewhere", "https://elsewhere.example.org/a", HANDLE);
        TurSEResult listed = result("b", "projects", "https://projects.example.org/b", HANDLE);

        List<TurSEResult> folded = TurSNKeyFold.fold(List.of(unlisted, listed), KEYS,
                List.of("repository", "projects"));

        assertThat(ids(folded)).containsExactly("b");
    }

    @Test
    void resultsWithoutAKeyValueAreNeverFolded() {
        TurSEResult a = result("a", "projects", null, null);
        TurSEResult b = result("b", "projects", null, null);
        TurSEResult blank = result("c", "projects", "  ", "");

        List<TurSEResult> page = List.of(a, b, blank);
        List<TurSEResult> folded = TurSNKeyFold.fold(page, KEYS, List.of());

        assertThat(folded).isSameAs(page);
        assertThat(folded).allMatch(r -> r.getDuplicateCluster() == null);
    }

    @Test
    void theFirstNonBlankKeyFieldWinsSoAnOwnFieldOutranksTheUrl() {
        // Two pages of one work with different URLs meet on work_id; a third whose URL
        // equals the handle meets them too, since it has no work_id of its own.
        TurSEResult first = result("first", "projects", "https://projects.example.org/1", HANDLE);
        TurSEResult second = result("second", "news", "https://news.example.org/2", HANDLE);
        TurSEResult unrelated = result("unrelated", "news", HANDLE + "-not", "other-work");

        List<TurSEResult> folded = TurSNKeyFold.fold(List.of(first, second, unrelated), KEYS, List.of());

        assertThat(ids(folded)).containsExactly("first", "unrelated");
        assertThat(folded.get(0).getDuplicateCluster().size()).isEqualTo(2);
    }

    @Test
    void aMultiValuedKeyFieldFoldsOnItsFirstValue() {
        TurSEResult a = result("a", "projects", null, null);
        a.getFields().put("work_id", List.of(HANDLE, "second"));
        TurSEResult b = result("b", "repository", HANDLE, null);

        assertThat(ids(TurSNKeyFold.fold(List.of(a, b), KEYS, List.of()))).containsExactly("a");
    }

    @Test
    void noKeyFieldsLeavesThePageAsIs() {
        List<TurSEResult> page = List.of(result("a", "p", HANDLE, null), result("b", "p", HANDLE, null));

        assertThat(TurSNKeyFold.fold(page, List.of(), List.of())).isSameAs(page);
    }

    @Test
    void theSettingIsSplitTrimmedAndDeduplicated() {
        assertThat(TurSNKeyFold.parseList(" work_id , url,,work_id ")).containsExactly("work_id", "url");
        assertThat(TurSNKeyFold.parseList(null)).isEmpty();
        assertThat(TurSNKeyFold.parseList("  ")).isEmpty();
    }

    @Test
    void theIndexedKeyIsTheKeyElseTheDocumentsOwnId() {
        assertThat(TurSNKeyFold.indexKey(result("page-1", "projects", "https://p/1", HANDLE).getFields(), KEYS))
                .isEqualTo(HANDLE);
        assertThat(TurSNKeyFold.indexKey(Map.of("id", "lonely", "title", "x"), KEYS)).isEqualTo("lonely");
        assertThat(TurSNKeyFold.indexKey(Map.of("title", "x"), KEYS)).isNull();
        assertThat(TurSNKeyFold.indexKey(null, KEYS)).isNull();
    }

    @Test
    void aGroupTheEngineCollapsedIsHeadedByThePreferredSource() {
        TurSEResult page = result("page-1", "projects", "https://p/1", HANDLE);
        TurSEResult item = result("item-147", "repository", HANDLE, null);

        TurSEResult head = TurSNKeyFold.foldGroup(List.of(page, item), List.of("repository"));

        assertThat(head).isSameAs(item);
        assertThat(head.getDuplicateCluster().members()).extracting(TurSNDuplicateClusterMember::id)
                .containsExactly("item-147", "page-1");
        TurSEResult alone = result("alone", "projects", null, null);
        assertThat(TurSNKeyFold.foldGroup(List.of(alone), List.of("repository"))).isSameAs(alone);
        assertThat(alone.getDuplicateCluster()).isNull();
    }
}
