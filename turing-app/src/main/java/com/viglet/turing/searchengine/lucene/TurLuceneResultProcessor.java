/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed to the Apache Software Foundation (ASF) under one or more contributor license
 * agreements. See the NOTICE file distributed with this work for additional information regarding
 * copyright ownership. The ASF licenses this file to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance with the License. You may obtain a
 * copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package com.viglet.turing.searchengine.lucene;

import com.viglet.turing.searchengine.TurSEFlags;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.lucene.document.Document;
import org.apache.lucene.facet.FacetsCollector;
import org.apache.lucene.facet.FacetsCollectorManager;
import org.apache.lucene.index.IndexableField;
import org.apache.lucene.index.SortedSetDocValues;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.search.uhighlight.CustomSeparatorBreakIterator;
import org.apache.lucene.search.uhighlight.Passage;
import org.apache.lucene.search.uhighlight.PassageFormatter;
import org.apache.lucene.search.uhighlight.UnifiedHighlighter;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.searchengine.spi.TurSESiteSettings;
import com.viglet.turing.searchengine.spi.TurSESearchField;
import com.viglet.turing.searchengine.facet.TurSEFacetResult;
import com.viglet.turing.searchengine.facet.TurSEFacetResultAttr;
import com.viglet.turing.searchengine.facet.TurSEDateRangeFacets;
import com.viglet.turing.searchengine.result.TurSEHighlightedValues;
import com.viglet.turing.searchengine.result.TurSEResult;
import com.viglet.turing.searchengine.result.TurSEResults;

import lombok.extern.slf4j.Slf4j;

/**
 * Converts Lucene {@link TopDocs} and facet data into {@link TurSEResults}.
 * Mirrors {@code TurSolrResultProcessor} for the Lucene engine.
 *
 * @author Alexandre Oliveira
 * @since 2026.1
 */
@Slf4j
public class TurLuceneResultProcessor {

    private static final int MAX_FACET_VALUES = 100;
    private static final Set<TurSEFieldType> HL_FIELD_TYPES = Collections
            .unmodifiableSet(EnumSet.of(TurSEFieldType.TEXT, TurSEFieldType.STRING));
    /**
     * What the unified highlighter joins a field's values with ({@code MULTIVAL_SEP_CHAR},
     * protected there), so a break at it is a break between two values.
     */
    static final char VALUE_SEPARATOR = '\u0000';
    /** How much of a multivalued field the per-value pass reads: a long document's every page. */
    private static final int PER_VALUE_MAX_LENGTH = 1_000_000;

    // -------------------------------------------------------------------------
    // Main entry point
    // -------------------------------------------------------------------------

    /**
     * Executes a search against the Lucene index and returns a fully
     * populated {@link TurSEResults}, including facet counts and highlighting.
     *
     * <p>
     * Uses {@link FacetsCollector} to collect matched documents across all
     * index segments; facet values are then counted directly from per-field
     * {@link SortedSetDocValues} without relying on FacetsConfig internals.
     */
    public TurSEResults getResults(TurLuceneSearch search, List<TurSESearchField> facetFields,
            List<TurSESearchField> hlFields, org.apache.lucene.search.Sort sort,
            long startTime) {
        TurLuceneInstance instance = search.instance();
        TurSESiteSettings site = search.site();
        Query query = search.query();
        TurSEParameters params = search.params();
        TurSEResults results = TurSEResults.builder().build();
        populateResultsParameters(params, results);

        try {
            IndexSearcher searcher = instance.getSearcher();
            // Resolve the effective page size first (mirrors TurSolrQueryBuilder#setRows):
            // when the request omits "rows" it arrives negative/null, so fall back to the
            // site's rowsPerPage. The offset MUST be computed from this same value —
            // otherwise (page-1)*rawRows collapses to 0 and every page shows page 1.
            int rows = effectiveRows(params, site);
            int start = firstRow(params, rows);
            results.setLimit(rows);
            // Collect enough hits to support pagination — must be >= 1
            int hitsNeeded = Math.max(1, start + rows);

            TopDocs topDocs;
            FacetsCollector fc = null;

            if (!facetFields.isEmpty()) {
                // Two passes: hits first, then facets across all matching docs.
                topDocs = sort != null
                        ? searcher.search(query, hitsNeeded, sort)
                        : searcher.search(query, hitsNeeded);
                fc = searcher.search(query, new FacetsCollectorManager());
            } else {
                topDocs = sort != null
                        ? searcher.search(query, hitsNeeded, sort)
                        : searcher.search(query, hitsNeeded);
            }

            long numFound = topDocs.totalHits.value();
            results.setNumFound(numFound);
            results.setStart(start);
            results.setPageCount((int) Math.ceil(numFound / (double) rows));

            // T1486 — the fields the site declares multivalued, a highlighted one included.
            Set<String> multiValued = multiValuedFields(search.multiValuedFields(), hlFields);
            // Prepare highlighting
            Map<String, Map<String, List<String>>> hlByDoc = buildHighlighting(
                    searcher, highlightAnalyzer(instance), query, topDocs, site, hlFields);

            // Map hits to TurSEResult (apply pagination offset)
            List<TurSEResult> resultList = new ArrayList<>();
            for (int i = start; i < Math.min(topDocs.scoreDocs.length, hitsNeeded); i++) {
                ScoreDoc sd = topDocs.scoreDocs[i];
                Document doc = searcher.storedFields().document(sd.doc);
                String docId = doc.get(TurLuceneConstants.ID);
                Map<String, List<String>> docHL = docId != null ? hlByDoc.getOrDefault(docId, Map.of()) : Map.of();
                resultList.add(createTurSEResult(doc, sd.score, docHL, hlFields, multiValued));
            }
            results.setResults(resultList);

            // Compute facets directly from per-field SortedSetDocValues
            if (fc != null && !facetFields.isEmpty()) {
                results.setFacetResults(computeFacets(fc, facetFields));
            }

        } catch (IOException e) {
            log.error("Error executing Lucene search for site '{}'", site.name(), e);
        }

        results.setElapsedTime(System.currentTimeMillis() - startTime);
        return results;
    }

    // -------------------------------------------------------------------------
    // Highlighting
    // -------------------------------------------------------------------------

    /**
     * T1242 — the analyzer the core was written with (per field, for its locale),
     * or folding alone when the instance has no writer to ask.
     */
    static org.apache.lucene.analysis.Analyzer highlightAnalyzer(TurLuceneInstance instance) {
        org.apache.lucene.analysis.Analyzer analyzer = instance == null || instance.getWriter() == null
                ? null
                : instance.getWriter().getAnalyzer();
        return analyzer != null ? analyzer : new TurLuceneFoldingAnalyzer();
    }

    private Map<String, Map<String, List<String>>> buildHighlighting(IndexSearcher searcher,
            org.apache.lucene.analysis.Analyzer analyzer, Query query, TopDocs topDocs, TurSESiteSettings site,
            List<TurSESearchField> hlFields) {
        if (!isHL(site, hlFields) || topDocs.scoreDocs.length == 0) {
            return Map.of();
        }

        Map<String, Map<String, List<String>>> hlByDoc = new LinkedHashMap<>();
        String preTags = site.hlPre() != null ? site.hlPre() : "<em>";
        String postTags = site.hlPost() != null ? site.hlPost() : "</em>";

        HlTagPair tags = new HlTagPair(preTags, postTags);
        try {
            // No match → no snippet, so the stored value is returned whole (as Solr does).
            // The default "summary" fallback would replace it with its first sentence,
            // silently dropping the rest of the text on a q=* search.
            // T1080 — the index analyzer, so an unaccented query term ("saude")
            // highlights the stored, accented spelling ("Saúde"). T1242 — the core's
            // own, built for its locale: it marks a stem, never a stop word.
            UnifiedHighlighter highlighter = new UnifiedHighlighter.Builder(searcher,
                    analyzer)
                    .withMaxNoHighlightPassages(0)
                    .build();
            // T1483 — a field stored more than once is highlighted value by value: one
            // passage per value, each whole, so a page keeps the label it starts with.
            UnifiedHighlighter perValue = new UnifiedHighlighter.Builder(searcher, analyzer)
                    .withMaxNoHighlightPassages(0)
                    .withBreakIterator(() -> new CustomSeparatorBreakIterator(VALUE_SEPARATOR))
                    .withFormatter(new WholeValueFormatter(preTags, postTags))
                    .withMaxLength(PER_VALUE_MAX_LENGTH)
                    .build();

            for (TurSESearchField hlField : hlFields) {
                if (hlField.type() == null || !HL_FIELD_TYPES.contains(hlField.type())) {
                    continue;
                }
                highlightField(new Highlighters(highlighter, perValue), hlField, query, topDocs,
                        searcher, hlByDoc, tags);
            }
        } catch (Exception e) {
            log.warn("Error building highlighting: {}", e.getMessage());
        }

        return hlByDoc;
    }

    /** Configured pre/post highlight tags. */
    private record HlTagPair(String preTags, String postTags) {
    }

    /** The best-passage highlighter, and the one that highlights a field value by value. */
    private record Highlighters(UnifiedHighlighter passage, UnifiedHighlighter perValue) {
    }

    /**
     * Highlights one field across the hit docs, writing the rewritten snippets
     * (default {@code <b>} tags swapped for the configured pair) under each
     * doc id in {@code hlByDoc}: one passage for a field the doc stores once,
     * the matched values whole for one it stores several times (T1483) or the
     * site declares multivalued, one value stored or many (T1486).
     * Per-field failures are logged and skipped.
     */
    private void highlightField(Highlighters highlighters, TurSESearchField field, Query query,
            TopDocs topDocs, IndexSearcher searcher, Map<String, Map<String, List<String>>> hlByDoc,
            HlTagPair tags) {
        String fieldName = field.name();
        try {
            String[] snippets = highlighters.passage().highlight(fieldName, query, topDocs, 1);
            if (snippets == null) return;
            String[][] values = new String[1][];
            for (int i = 0; i < snippets.length && i < topDocs.scoreDocs.length; i++) {
                Document doc = searcher.storedFields().document(topDocs.scoreDocs[i].doc);
                String docId = doc.get(TurLuceneConstants.ID);
                // A multivalued doc asks the per-value pass even without a passage: that one
                // reads past the passage pass's 10,000 characters, to a long document's last page.
                List<String> highlighted;
                if (field.multiValued() || doc.getFields(fieldName).length > 1) {
                    highlighted = splitValues(perValue(highlighters, fieldName, query, topDocs, values)[i]);
                } else if (snippets[i] == null || snippets[i].isEmpty()) {
                    highlighted = List.of();
                } else {
                    // Replace default <b>/</b> tags with configured HL tags
                    highlighted = List.of(snippets[i].replace("<b>", tags.preTags()).replace("</b>", tags.postTags()));
                }
                if (docId != null && !highlighted.isEmpty()) {
                    hlByDoc.computeIfAbsent(docId, k -> new LinkedHashMap<>())
                            .put(fieldName, highlighted);
                }
            }
        } catch (Exception e) {
            log.debug("Could not highlight field '{}': {}", fieldName, e.getMessage());
        }
    }

    /** The value-by-value highlight of the field, run once per field and only when needed. */
    private static String[] perValue(Highlighters highlighters, String fieldName, Query query,
            TopDocs topDocs, String[][] cache) throws IOException {
        if (cache[0] == null) {
            cache[0] = highlighters.perValue().highlight(fieldName, query, topDocs,
                    TurSEHighlightedValues.MAX_VALUES);
        }
        return cache[0];
    }

    private static List<String> splitValues(String joined) {
        if (joined == null || joined.isEmpty()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (String value : joined.split(String.valueOf(VALUE_SEPARATOR))) {
            if (!value.isEmpty()) {
                values.add(value);
            }
        }
        return values;
    }

    /**
     * T1483 — formats each passage of a value-by-value highlight as its whole value, matches
     * wrapped in the site's tags, the values joined by {@link #VALUE_SEPARATOR} in stored order.
     */
    static final class WholeValueFormatter extends PassageFormatter {
        private final String preTag;
        private final String postTag;

        WholeValueFormatter(String preTag, String postTag) {
            this.preTag = preTag;
            this.postTag = postTag;
        }

        @Override
        public Object format(Passage[] passages, String content) {
            StringBuilder joined = new StringBuilder();
            for (Passage passage : passages) {
                StringBuilder value = new StringBuilder();
                int pos = passage.getStartOffset();
                for (int i = 0; i < passage.getNumMatches(); i++) {
                    int start = passage.getMatchStarts()[i];
                    int end = passage.getMatchEnds()[i];
                    if (start > pos) {
                        value.append(content, pos, start);
                    }
                    if (end > pos) {
                        value.append(preTag).append(content, Math.max(pos, start), end).append(postTag);
                        pos = end;
                    }
                }
                value.append(content, pos, Math.max(pos, passage.getEndOffset()));
                if (!joined.isEmpty()) {
                    joined.append(VALUE_SEPARATOR);
                }
                joined.append(value.toString().replace(String.valueOf(VALUE_SEPARATOR), ""));
            }
            return joined.toString();
        }
    }

    static boolean isHL(TurSESiteSettings site, List<TurSESearchField> hlFields) {
        return TurSEFlags.isTrue(site.hl()) && hlFields != null && !hlFields.isEmpty();
    }

    // -------------------------------------------------------------------------
    // Document → TurSEResult
    // -------------------------------------------------------------------------

    TurSEResult createTurSEResult(Document doc, float score,
            Map<String, List<String>> docHL, List<TurSESearchField> hlFields) {
        return createTurSEResult(doc, score, docHL, hlFields, multiValuedFields(Set.of(), hlFields));
    }

    /**
     * The document as a result, each field the site declares multivalued as a list even when the
     * document stores it once (T1486), as Solr answers it.
     */
    TurSEResult createTurSEResult(Document doc, float score,
            Map<String, List<String>> docHL, List<TurSESearchField> hlFields, Set<String> multiValued) {
        Map<String, Object> fields = new LinkedHashMap<>();
        Map<String, TurSEFieldType> hlFieldTypes = buildHlFieldTypes(hlFields);

        for (IndexableField f : doc.getFields()) {
            String name = f.name();
            // Skip Lucene-internal facet storage fields
            if (name.startsWith("$"))
                continue;

            mergeFieldValue(fields, name, extractStoredValue(f));
        }
        multiValued.forEach(name -> {
            Object value = fields.get(name);
            if (value != null && !(value instanceof List<?>)) {
                List<Object> list = new ArrayList<>();
                list.add(value);
                fields.put(name, list);
            }
        });
        // Apply highlighting once the field holds all its stored values (T1483)
        docHL.forEach((name, highlights) -> {
            if (fields.containsKey(name) && isHLAttribute(hlFieldTypes, name)) {
                fields.put(name, TurSEHighlightedValues.merge(fields.get(name), highlights,
                        multiValued.contains(name)));
            }
        });
        fields.put(TurLuceneConstants.SCORE, score);
        return TurSEResult.builder().fields(fields).build();
    }

    /** The declared-multivalued names, with each highlighted field that declares itself so. */
    private static Set<String> multiValuedFields(Set<String> declared, List<TurSESearchField> hlFields) {
        Set<String> names = new java.util.HashSet<>(declared);
        if (hlFields != null) {
            hlFields.stream().filter(TurSESearchField::multiValued).map(TurSESearchField::name)
                    .filter(java.util.Objects::nonNull).forEach(names::add);
        }
        return names;
    }

    private static Map<String, TurSEFieldType> buildHlFieldTypes(List<TurSESearchField> hlFields) {
        Map<String, TurSEFieldType> hlFieldTypes = new LinkedHashMap<>();
        if (hlFields != null) {
            for (TurSESearchField f : hlFields) {
                if (f.type() != null) {
                    hlFieldTypes.put(f.name(), f.type());
                }
            }
        }
        return hlFieldTypes;
    }

    /**
     * Merges {@code newVal} into {@code fields} under {@code name}, promoting
     * to a mutable list when the field already holds one or more values.
     */
    private static void mergeFieldValue(Map<String, Object> fields, String name, Object newVal) {
        Object existing = fields.get(name);
        if (existing == null) {
            fields.put(name, newVal);
        } else if (existing instanceof List<?> list) {
            List<Object> mutable = new ArrayList<>(list);
            mutable.add(newVal);
            fields.put(name, mutable);
        } else {
            fields.put(name, new ArrayList<>(List.of(existing, newVal)));
        }
    }

    private static boolean isHLAttribute(Map<String, TurSEFieldType> hlFieldTypes, String attribute) {
        TurSEFieldType type = hlFieldTypes.get(attribute);
        return type != null && HL_FIELD_TYPES.contains(type);
    }

    private Object extractStoredValue(IndexableField f) {
        Number num = f.numericValue();
        if (num != null)
            return num;
        String str = f.stringValue();
        return str != null ? str : "";
    }

    // -------------------------------------------------------------------------
    // Facet computation
    // -------------------------------------------------------------------------

    /**
     * Counts facet values directly from per-field {@link SortedSetDocValues} across
     * all segments that had matching documents. This avoids the
     * {@code FacetsConfig}
     * / {@code $facets} internal field entirely, making it robust across index
     * updates and Lucene version differences.
     */
    private List<TurSEFacetResult> computeFacets(FacetsCollector fc,
            List<TurSESearchField> facetFields) {
        List<TurSEFacetResult> out = new ArrayList<>();
        List<FacetsCollector.MatchingDocs> matchingDocsList = fc.getMatchingDocs();
        log.debug("[Lucene] computeFacets: {} facet fields, {} matching segments",
                facetFields.size(), matchingDocsList.size());

        for (TurSESearchField fieldExt : facetFields) {
            TurSEFacetResult turFacet = processFacetField(fieldExt, matchingDocsList);
            if (turFacet != null) {
                out.add(turFacet);
            }
        }

        return out;
    }

    /**
     * Processes a single facet field by counting values across all matching
     * segments.
     *
     * @param fieldExt         the facet field definition
     * @param matchingDocsList list of matching docs from all segments
     * @return a {@link TurSEFacetResult} or null if no facet values found
     */
    private TurSEFacetResult processFacetField(TurSESearchField fieldExt,
            List<FacetsCollector.MatchingDocs> matchingDocsList) {
        String fieldName = fieldExt.name();
        // Numeric types (INT, LONG, FLOAT, DOUBLE, DATE) store SortedSetDocValues under a
        // _sf-suffixed field to avoid conflict with their NumericDocValuesField.
        TurSEFieldType type = fieldExt.type();
        String docValuesFieldName = usesNumericDocValues(type)
                ? fieldName + TurLuceneConstants.SORTED_SET_FACET_SUFFIX
                : fieldName;
        Map<String, Integer> counts = countFacetValues(fieldName, docValuesFieldName, matchingDocsList);

        log.debug("[Lucene] facet '{}': {} distinct values", fieldName, counts.size());
        if (counts.isEmpty()) {
            return null;
        }

        TurSEFacetResult turFacet = new TurSEFacetResult();
        turFacet.setFacet(fieldName);
        turFacet.setFacetPosition(
                fieldExt.facetPosition() != null ? fieldExt.facetPosition() : 0);

        if (TurSEDateRangeFacets.applies(fieldExt)) {
            // T1482 — a day, month or year facet counts periods, oldest first, as Solr's range facet.
            TurSEDateRangeFacets.fold(counts, fieldExt.facetRange()).entrySet().stream()
                    .limit(MAX_FACET_VALUES)
                    .forEach(e -> turFacet.add(e.getKey(),
                            new TurSEFacetResultAttr(e.getKey(), e.getValue())));
            return turFacet;
        }

        counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(MAX_FACET_VALUES)
                .forEach(e -> turFacet.add(e.getKey(),
                        new TurSEFacetResultAttr(e.getKey(), e.getValue())));

        return turFacet;
    }

    /**
     * Counts facet values for a given field across all matching document segments.
     *
     * @param fieldName          the facet field name
     * @param docValuesFieldName the actual field name for SortedSetDocValues
     * @param matchingDocsList   list of matching docs from all segments
     * @return a map of facet values to their counts
     */
    private Map<String, Integer> countFacetValues(String fieldName, String docValuesFieldName,
            List<FacetsCollector.MatchingDocs> matchingDocsList) {
        Map<String, Integer> counts = new LinkedHashMap<>();

        for (FacetsCollector.MatchingDocs matchingDocs : matchingDocsList) {
            processSegmentFacets(fieldName, docValuesFieldName, matchingDocs, counts);
        }

        return counts;
    }

    /**
     * Processes facet values for a single segment, handling null checks and errors.
     *
     * @param fieldName          the facet field name
     * @param docValuesFieldName the actual field name for SortedSetDocValues
     * @param matchingDocs       the matching docs for a segment
     * @param counts             the map accumulating counts
     */
    private void processSegmentFacets(String fieldName, String docValuesFieldName,
            FacetsCollector.MatchingDocs matchingDocs, Map<String, Integer> counts) {
        try {
            SortedSetDocValues docValues = matchingDocs.context().reader()
                    .getSortedSetDocValues(docValuesFieldName);
            if (docValues == null) {
                log.debug("[Lucene] field '{}' has no SortedSetDocValues in segment", fieldName);
                return;
            }

            DocIdSetIterator disi = matchingDocs.bits().iterator();
            if (disi == null) {
                return;
            }

            countValuesInSegment(docValues, disi, counts);
        } catch (IOException e) {
            log.warn("Error reading facets for field '{}' in segment: {}", fieldName,
                    e.getMessage());
        }
    }

    /**
     * Counts facet values for a single segment.
     *
     * @param docValues the SortedSetDocValues for the field
     * @param disi      the document ID set iterator for matching docs
     * @param counts    the map accumulating counts
     * @throws IOException if an error occurs reading doc values
     */
    private void countValuesInSegment(SortedSetDocValues docValues, DocIdSetIterator disi,
            Map<String, Integer> counts) throws IOException {
        int docId;
        while ((docId = disi.nextDoc()) != DocIdSetIterator.NO_MORE_DOCS) {
            if (docValues.advanceExact(docId)) {
                int count = docValues.docValueCount();
                for (int i = 0; i < count; i++) {
                    String label = docValues.lookupOrd(docValues.nextOrd()).utf8ToString();
                    counts.merge(label, 1, (existing, one) -> existing + one);
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Pagination helpers
    // -------------------------------------------------------------------------

    private static boolean usesNumericDocValues(TurSEFieldType type) {
        return type == TurSEFieldType.INT || type == TurSEFieldType.LONG
                || type == TurSEFieldType.FLOAT || type == TurSEFieldType.DOUBLE
                || type == TurSEFieldType.CURRENCY || type == TurSEFieldType.DATE;
    }

    private void populateResultsParameters(TurSEParameters params, TurSEResults results) {
        // limit is set in getResults() from the effective rows (see effectiveRows)
        results.setCurrentPage(params.getCurrentPage());
        results.setSort(params.getSort());
        results.setQueryString(params.getQuery());
    }

    /**
     * Resolves the effective page size. When the request omits {@code rows} it
     * arrives null/negative, so fall back to the site's {@code rowsPerPage}
     * (mirrors {@code TurSolrQueryBuilder#setRows}).
     */
    private int effectiveRows(TurSEParameters params, TurSESiteSettings site) {
        Integer rows = params.getRows();
        if (rows != null && rows > 0) {
            return rows;
        }
        Integer rowsPerPage = site.rowsPerPage();
        return (rowsPerPage != null && rowsPerPage > 0) ? rowsPerPage : 10;
    }

    private int firstRow(TurSEParameters params, int rows) {
        Integer page = params.getCurrentPage();
        int currentPage = (page != null && page > 0) ? page : 1;
        return Math.max(0, (currentPage - 1) * rows);
    }
}
