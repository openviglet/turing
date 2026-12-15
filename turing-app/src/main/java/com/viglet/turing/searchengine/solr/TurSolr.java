package com.viglet.turing.searchengine.solr;

import static com.viglet.turing.searchengine.solr.TurSolrConstants.EMPTY;
import static com.viglet.turing.searchengine.solr.TurSolrConstants.ID;
import static com.viglet.turing.searchengine.solr.TurSolrConstants.QUERY;
import static com.viglet.turing.searchengine.solr.TurSolrConstants.TUR_SPELL;
import static com.viglet.turing.searchengine.solr.TurSolrConstants.TUR_SUGGEST;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.solr.client.solrj.SolrServerException;
import org.apache.solr.client.solrj.request.QueryRequest;
import org.apache.solr.client.solrj.request.SolrQuery;
import org.apache.solr.client.solrj.request.SolrQuery.ORDER;
import org.apache.solr.client.solrj.response.GroupResponse;
import org.apache.solr.client.solrj.response.QueryResponse;
import org.apache.solr.client.solrj.response.SpellCheckResponse;
import org.apache.solr.common.SolrDocument;
import org.apache.solr.common.SolrDocumentList;
import org.apache.solr.common.SolrException;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.result.spellcheck.TurSESpellCheckResult;
import com.viglet.turing.commons.sn.search.TurSNSiteSearchContext;
import com.viglet.turing.commons.utils.TurCommonsUtils;
import com.viglet.turing.searchengine.spi.TurSESiteSearchConfig;
import com.viglet.turing.searchengine.spi.TurSESiteSettings;
import com.viglet.turing.searchengine.TurSEPaging;
import com.viglet.turing.searchengine.TurSpellCheckGuard;
import com.viglet.turing.searchengine.result.TurSEResult;
import com.viglet.turing.searchengine.result.TurSEResults;
import com.viglet.turing.observability.TurSearchPipelineObservation;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@Transactional
public class TurSolr {

    /**
     * Lucene query-syntax characters that must be escaped in a spellcheck term.
     * Whitespace and the double-quote (stripped separately) are intentionally excluded.
     */
    private static final Pattern SPELL_CHECK_SPECIAL_CHARS =
            Pattern.compile("[+\\-!(){}\\[\\]^~*?:\\\\/&|]");

    private final TurSESiteSearchConfig siteSearchConfig;
    private final boolean isCommitEnabled;
    private final TurSolrDocumentHandler turSolrDocumentHandler;
    private final TurSolrQueryBuilder turSolrQueryBuilder;
    private final TurSolrResultProcessor turSolrResultProcessor;
    /** T1262 — {@code turing.solr.commit.within}, in milliseconds, for writes made outside the handler. */
    private final int commitWithin;

    public TurSolr(@Value("${turing.solr.commit.enabled:false}") boolean isCommitEnabled,
            @Value("${turing.solr.commit.within:10000}") int commitWithin,
            TurSNTargetingRules turSNTargetingRules,
            TurSESiteSearchConfig siteSearchConfig,
            TurDecimalFieldNormalizer turDecimalFieldNormalizer,
            TurSearchPipelineObservation pipelineObservation) {
        this.isCommitEnabled = isCommitEnabled;
        this.commitWithin = commitWithin;
        this.siteSearchConfig = siteSearchConfig;
        this.turSolrDocumentHandler = new TurSolrDocumentHandler(commitWithin, siteSearchConfig,
                turDecimalFieldNormalizer);
        // T1310 — the builder and the processor read the site only through the site search SPI.
        this.turSolrQueryBuilder = new TurSolrQueryBuilder(siteSearchConfig, turSNTargetingRules);
        this.turSolrResultProcessor = new TurSolrResultProcessor(siteSearchConfig, pipelineObservation);
    }

    /** T1262 — how soon (ms) a write becomes visible: {@code turing.solr.commit.within}. */
    public int getCommitWithin() {
        return commitWithin;
    }

    public String dslQuery(TurSolrInstance turSolrInstance, String jsonQuery) {
        RestTemplate restTemplate = new RestTemplate();
        String solrUrl = "%s/query".formatted(turSolrInstance.getSolrUrl());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<String> requestEntity = new HttpEntity<>(jsonQuery, headers);
        ResponseEntity<String> response = restTemplate.postForEntity(solrUrl, requestEntity, String.class);
        JSONObject jsonObject = new JSONObject(response.getBody());
        return jsonObject.getJSONObject("response").toString();
    }

    public long getDocumentTotal(TurSolrInstance turSolrInstance) {
        try {
            return executeSolrQuery(turSolrInstance, new SolrQuery().setQuery("*:*").setRows(0))
                    .map(queryResponse -> queryResponse.getResults().getNumFound()).orElse(0L);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return 0L;
        }
    }

    /**
     * T388 — counts documents that populate {@code fieldName} using Solr's
     * {@code field:[* TO *]} existence filter (matches any document with at
     * least one value for the field, across every field type). Returns
     * {@code -1} on error so coverage callers can treat it as "unknown".
     */
    public long getDocumentTotalWithField(TurSolrInstance turSolrInstance, String fieldName) {
        try {
            SolrQuery query = new SolrQuery().setQuery("*:*").setRows(0)
                    .addFilterQuery(fieldName + ":[* TO *]");
            return executeSolrQuery(turSolrInstance, query)
                    .map(queryResponse -> queryResponse.getResults().getNumFound()).orElse(0L);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return -1L;
        }
    }

    /**
     * T472 — counts documents whose {@code fieldName} value is strictly below
     * {@code threshold} using Solr's exclusive-upper range filter
     * ({@code field:[* TO threshold}}). Returns {@code -1} on error so coverage
     * callers can treat it as "unknown".
     */
    public long getDocumentTotalWithFieldBelow(TurSolrInstance turSolrInstance, String fieldName,
            int threshold) {
        try {
            SolrQuery query = new SolrQuery().setQuery("*:*").setRows(0)
                    .addFilterQuery(fieldName + ":[* TO " + threshold + "}");
            return executeSolrQuery(turSolrInstance, query)
                    .map(queryResponse -> queryResponse.getResults().getNumFound()).orElse(0L);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return -1L;
        }
    }

    /** T1310 — {@code siteId} is the site's id, or {@code null} when the write has no site. */
    public void indexing(TurSolrInstance turSolrInstance, String siteId,
            Map<String, Object> attributes) {
        turSolrDocumentHandler.indexing(turSolrInstance, siteId, attributes);
    }

    /** T1310 — {@code siteId} is the site's id, or {@code null} when the write has no site. */
    public int indexingBatch(TurSolrInstance turSolrInstance, String siteId,
            List<Map<String, Object>> documents) {
        return turSolrDocumentHandler.indexingBatch(turSolrInstance, siteId, documents);
    }

    public void deIndexing(TurSolrInstance turSolrInstance, String id) {
        turSolrDocumentHandler.deIndexing(turSolrInstance, id);
    }

    public void deIndexingByType(TurSolrInstance turSolrInstance, String type) {
        turSolrDocumentHandler.deIndexingByType(turSolrInstance, type);
    }

    /**
     * T1132 — the search's filters and partition on a query that is not a search.
     * T1310 — the site is named, and read through the site search SPI.
     */
    public void prepareConstraints(com.viglet.turing.commons.se.TurSEParameters constraints, SolrQuery query,
            String siteName) {
        turSolrQueryBuilder.prepareConstraints(constraints, query,
                siteSearchConfig.siteSettings(siteName).orElse(null));
    }

    /** T1112 — deletes the documents whose fields hold all of these values. */
    public void deIndexingByFields(TurSolrInstance turSolrInstance, Map<String, String> fields) {
        turSolrDocumentHandler.deleteDocumentsByFields(turSolrInstance, fields);
    }

    public SolrDocumentList solrResultAnd(TurSolrInstance turSolrInstance,
            Map<String, Object> attributes) {
        // T1451 — one filter per value (a collection asks for each of its values),
        // quoted and escaped, so no caller writes Solr syntax.
        String[] filters = attributes.entrySet().stream()
                .flatMap(entry -> com.viglet.turing.searchengine.TurSEFieldValues.each(entry.getValue()).stream()
                        .map(value -> entry.getKey() + ":\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                                + "\""))
                .toArray(String[]::new);
        if (filters.length == 0) {
            return new SolrDocumentList();
        }
        return executeSolrQuery(turSolrInstance,
                new SolrQuery().setQuery("*:*").setFilterQueries(filters))
                .map(QueryResponse::getResults)
                .orElse(new SolrDocumentList());
    }

    public SpellCheckResponse autoComplete(TurSolrInstance turSolrInstance, String term) {
        return executeSolrQuery(turSolrInstance,
                new SolrQuery().setParam("qt", TUR_SUGGEST).setQuery(term))
                .map(QueryResponse::getSpellCheckResponse).orElse(null);
    }

    public TurSESpellCheckResult spellCheckTerm(TurSolrInstance turSolrInstance, String term) {
        return executeSolrQuery(turSolrInstance, new SolrQuery().setParam("qt", TUR_SPELL)
                .setQuery(escapeSpellCheckTerm(term))).map(
                        queryResponse -> Optional.ofNullable(queryResponse.getSpellCheckResponse())
                                .map(spellCheckResponse -> {
                                    String correctedText = spellCheckResponse.getCollatedResult();
                                    if (StringUtils.isNotEmpty(correctedText)) {
                                        return TurSpellCheckGuard.guard(escapeSpellCheckTerm(term),
                                                correctedText);
                                    }
                                    return new TurSESpellCheckResult();
                                }).orElse(new TurSESpellCheckResult()))
                .orElse(new TurSESpellCheckResult());
    }

    /**
     * Sanitizes a term before sending it to the {@code /tur_spell} handler. That
     * handler uses the default {@code lucene} query parser (no {@code defType}), so an
     * unescaped {@code :} in the term (e.g. {@code "remuneração: Planejamento"}) is
     * parsed as a {@code field:value} clause and Solr fails with "undefined field".
     * Quotes are stripped and the remaining Lucene syntax characters are escaped, while
     * whitespace is preserved so the spellchecker still analyzes each word.
     */
    private static String escapeSpellCheckTerm(String term) {
        if (StringUtils.isEmpty(term)) {
            return term;
        }
        return SPELL_CHECK_SPECIAL_CHARS.matcher(term.replace("\"", EMPTY)).replaceAll("\\\\$0");
    }

    /** T1310 — the site is named, and read through the site search SPI. */
    public TurSEResult findById(TurSolrInstance turSolrInstance, String siteName, String id,
            TurSNSiteSearchContext context) {
        return siteSearchConfig.siteSettings(siteName)
                .map(turSNSite -> findById(turSolrInstance, turSNSite, id, context))
                .orElse(TurSEResult.builder().build());
    }

    private TurSEResult findById(TurSolrInstance turSolrInstance, TurSESiteSettings turSNSite, String id,
            TurSNSiteSearchContext context) {
        SolrQuery query = new SolrQuery().setQuery(ID + ": \"" + id + "\"");
        // T1209 — a partitioned search reads only its partition's documents by id too.
        if (context != null && context.getTurSEParameters() != null) {
            TurSolrQueryBuilder.preparePartition(context.getTurSEParameters().getPartition(), query);
        }
        return executeSolrQuery(turSolrInstance, query)
                .map(queryResponse -> queryResponse.getResults().stream().findFirst()
                        .map(solrDocument -> turSolrResultProcessor.createTurSEResult(
                                turSolrResultProcessor.getFieldExtMap(turSNSite),
                                turSolrResultProcessor.getRequiredFields(turSNSite), solrDocument,
                                turSolrResultProcessor.getHL(turSNSite,
                                        turSolrQueryBuilder.prepareQueryHL(turSNSite, query, context),
                                        queryResponse, solrDocument)))
                        .orElse(TurSEResult.builder().build()))
                .orElse(TurSEResult.builder().build());
    }

    private TurSESpellCheckResult prepareQueryAutoCorrection(
            TurSNSiteSearchContext turSNSiteSearchContext, TurSESiteSettings turSNSite,
            TurSolrInstance turSolrInstance) {
        TurSESpellCheckResult turSESpellCheckResult = spellCheckTerm(turSolrInstance,
                turSNSiteSearchContext.getTurSEParameters().getQuery());
        if (TurSpellCheckGuard.isAutoCorrectionEnabled(turSNSiteSearchContext, turSNSite.spellCheck(), turSNSite.spellCheckFixes())) {
            turSESpellCheckResult.setUsingCorrected(true);
            if (TurSpellCheckGuard.hasCorrectedText(turSESpellCheckResult)) {
                turSNSiteSearchContext.setUri(
                        TurCommonsUtils.addOrReplaceParameter(turSNSiteSearchContext.getUri(),
                                QUERY, turSESpellCheckResult.getCorrectedText(), true));
            }
        } else {
            turSESpellCheckResult.setUsingCorrected(false);
        }
        return turSESpellCheckResult;
    }

    /** T1185 — how long a core's answer about a field (T1479: any field) is trusted. */
    private static final long TITLE_PHRASE_FIELD_TTL_MS = 10 * 60 * 1000L;
    private final Map<String, long[]> fieldByCore = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * T1185 — whether the core holds the synonym-free {@code title_phrase} the
     * phrase boost runs on. A core created before the configsets carried it has
     * none until it is recreated, and edismax refuses a {@code pf} on an undefined
     * field, so the answer is read from the core's schema and kept for ten
     * minutes; a failed read reads as absent.
     */
    boolean hasTitlePhraseField(TurSolrInstance turSolrInstance) {
        return hasField(turSolrInstance, TurSolrQueryBuilder.TITLE_PHRASE_FIELD);
    }

    /**
     * T1479 — whether the core's schema defines {@code fieldName}, read as
     * {@link #hasTitlePhraseField} reads its field and kept as long: a collapse on
     * an undefined field fails the whole search.
     */
    boolean hasField(TurSolrInstance turSolrInstance, String fieldName) {
        if (turSolrInstance == null || turSolrInstance.getSolrClient() == null) {
            return false;
        }
        String key = turSolrInstance.getSolrUrl() + "/" + turSolrInstance.getCore() + "#" + fieldName;
        long now = System.currentTimeMillis();
        long[] cached = fieldByCore.get(key);
        if (cached != null && now - cached[1] < TITLE_PHRASE_FIELD_TTL_MS) {
            return cached[0] == 1;
        }
        boolean present;
        try {
            present = new org.apache.solr.client.solrj.request.schema.SchemaRequest.Field(fieldName)
                    .process(turSolrInstance.getSolrClient(), turSolrInstance.getCore())
                    .getField() != null;
        } catch (Exception e) {
            present = false;
        }
        fieldByCore.put(key, new long[] { present ? 1 : 0, now });
        return present;
    }

    /** T1479 — collapses the query on the search's collapse field when the core defines it. */
    private void prepareCollapse(TurSolrInstance turSolrInstance, TurSEParameters turSEParameters,
            SolrQuery query, boolean expand) {
        String field = turSEParameters.getCollapseField();
        if (field != null && !TurSEPaging.hasGroup(turSEParameters) && hasField(turSolrInstance, field)) {
            TurSolrQueryBuilder.prepareCollapse(query, field, expand);
        }
    }

    public Optional<TurSEResults> retrieveSolrFromSN(TurSolrInstance turSolrInstance,
            TurSNSiteSearchContext context) {
        return siteSearchConfig.siteSettings(context.getSiteName()).map(turSNSite -> {
            TurSESpellCheckResult turSESpellCheckResult = prepareQueryAutoCorrection(context, turSNSite,
                    turSolrInstance);
            TurSEParameters turSEParameters = context.getTurSEParameters();
            SolrQuery query = turSolrQueryBuilder.prepareSolrQuery(context, turSNSite, turSEParameters,
                    turSESpellCheckResult);
            if (hasTitlePhraseField(turSolrInstance)) {
                TurSolrQueryBuilder.prepareTitlePhraseBoost(query, turSNSite, query.getQuery(),
                        siteSearchConfig.fieldTypes(turSNSite.id()).keySet());
            }
            prepareCollapse(turSolrInstance, turSEParameters, query, true);

            TurSolrQueryContext queryContext = TurSolrQueryContext.builder()
                    .query(query)
                    .turSEParameters(turSEParameters)
                    .mltFields(turSolrQueryBuilder.prepareQueryMLT(turSNSite, query))
                    .facetFields(turSolrQueryBuilder.prepareQueryFacet(turSNSite, query,
                            turSEParameters.getTurSNFilterParams(), turSEParameters))
                    .hlFields(turSolrQueryBuilder.prepareQueryHL(turSNSite, query, context))
                    .spellCheckResult(turSESpellCheckResult)
                    .queryToRenderFacet(false)
                    .locale(context.getLocale())
                    .build();

            return executeSolrQueryFromSN(turSolrInstance, turSNSite, queryContext);
        }).orElse(Optional.empty());
    }

    public Optional<TurSEResults> retrieveFacetSolrFromSN(TurSolrInstance turSolrInstance,
            TurSNSiteSearchContext context, String facetName) {
        return siteSearchConfig.siteSettings(context.getSiteName()).map(turSNSite -> {
            TurSEParameters turSEParameters = context.getTurSEParameters();
            SolrQuery query = turSolrQueryBuilder.prepareSolrQuery(context, turSNSite, turSEParameters,
                    new TurSESpellCheckResult());
            prepareCollapse(turSolrInstance, turSEParameters, query, false);

            TurSolrQueryContext queryContext = TurSolrQueryContext.builder()
                    .query(query)
                    .turSEParameters(turSEParameters)
                    .mltFields(Collections.emptyList())
                    .facetFields(turSolrQueryBuilder.prepareQueryFacetWithOneFacet(turSNSite, query,
                            turSEParameters.getTurSNFilterParams(), facetName))
                    .hlFields(Collections.emptyList())
                    .spellCheckResult(new TurSESpellCheckResult())
                    .queryToRenderFacet(true)
                    .locale(context.getLocale())
                    .build();

            return executeSolrQueryFromSN(turSolrInstance, turSNSite, queryContext);
        }).orElse(Optional.empty());
    }

    private Optional<TurSEResults> executeSolrQueryFromSN(TurSolrInstance turSolrInstance,
            TurSESiteSettings turSNSite, TurSolrQueryContext queryContext) {
        SolrQuery query = queryContext.getQuery();
        boolean isQueryToRenderFacet = queryContext.isQueryToRenderFacet();

        if (!isQueryToRenderFacet && enabledWildcardAlways(turSNSite)
                && isNotQueryExpression(query)) {
            addAWildcardInQuery(query);
        }

        return executeSolrQuery(turSolrInstance, query)
                .map(queryResponse -> turSolrResultProcessor.getResults(turSolrInstance, turSNSite,
                        query, queryContext, getQueryResponseModified(turSolrInstance, turSNSite, query,
                                queryResponse, isQueryToRenderFacet),
                        turSolrQueryBuilder));
    }

    private static QueryResponse getQueryResponseModified(TurSolrInstance turSolrInstance,
            TurSESiteSettings turSNSite, SolrQuery query, QueryResponse queryResponse,
            boolean isQueryToRenderFacet) {
        return whenNoResultsUseWildcard(turSNSite, query, queryResponse, isQueryToRenderFacet)
                ? executeSolrQuery(turSolrInstance, query).orElse(queryResponse)
                : queryResponse;
    }

    public static Optional<QueryResponse> executeSolrQuery(TurSolrInstance turSolrInstance, SolrQuery query) {
        String core = turSolrInstance.getCore();
        try {
            QueryResponse response = turSolrInstance.getSolrClient().query(core, query);
            return Optional.ofNullable(response);
        } catch (SolrServerException | IOException e) {
            logSolrException(query, e, false);
        } catch (SolrException e) {
            // RemoteSolrException (server-side rejection, e.g. undefined field) is unchecked
            // and would otherwise escape the resilience wrapper as an unhandled exception.
            logSolrException(query, e, true);
        }
        return Optional.empty();
    }

    private static void logSolrException(SolrQuery query, Exception e, boolean isRemote) {
        QueryRequest req = new QueryRequest(query);
        String msg = e.getMessage();
        if (isRemote && msg != null && msg.contains("undefined field")) {
            log.warn("Undefined field in Solr query [{}?{}]: {}", req.getPath(), query.toQueryString(), msg);
        } else {
            log.error("Error executing Solr query [{}?{}]: {}", req.getPath(), query.toQueryString(), msg, e);
        }
    }

    public static void addAWildcardInQuery(SolrQuery query) {
        query.setQuery(query.getQuery().trim() + "*");
    }

    private static boolean whenNoResultsUseWildcard(TurSESiteSettings turSNSite, SolrQuery query,
            QueryResponse queryResponse, boolean isQueryToRenderFacet) {
        if (!isQueryToRenderFacet && !enabledWildcardAlways(turSNSite)
                && enabledWildcardNoResults(turSNSite) && isNotQueryExpression(query)
                && noResultGroups(queryResponse) && noResults(queryResponse)) {
            addAWildcardInQuery(query);
            return true;
        } else {
            return false;
        }
    }

    public static boolean enabledWildcardNoResults(TurSESiteSettings turSNSite) {
        return turSNSite.wildcardNoResults() != null && turSNSite.wildcardNoResults() == 1;
    }

    private static boolean enabledWildcardAlways(TurSESiteSettings turSNSite) {
        return turSNSite.wildcardAlways() != null && turSNSite.wildcardAlways() == 1;
    }

    public static boolean isNotQueryExpression(SolrQuery query) {
        return !query.getQuery().endsWith("*") || !query.getQuery().endsWith("\"")
                || !query.getQuery().endsWith("]") || !query.getQuery().endsWith(")");
    }

    /**
     * "No results" means the query matched nothing at all ({@code numFound == 0}), not that the
     * requested page came back empty. A page past the end of the pagination is empty too, and
     * retrying it with a wildcard would return unrelated documents and keep an infinite scroll
     * going forever.
     */
    static boolean noResults(QueryResponse queryResponse) {
        return queryResponse.getResults() == null || queryResponse.getResults().getNumFound() == 0;
    }

    /** Same rule as {@link #noResults} for grouped responses: decided by the total matches. */
    static boolean noResultGroups(QueryResponse queryResponse) {
        GroupResponse groupResponse = queryResponse.getGroupResponse();
        return groupResponse == null || groupResponse.getValues().isEmpty()
                || groupResponse.getValues().size() == 1
                        && groupResponse.getValues().getFirst().getMatches() == 0;
    }

    private static void filterQueryRequest(TurSEParameters turSEParameters, SolrQuery query) {
        Optional.ofNullable(turSEParameters.getTurSNFilterParams().getDefaultValues())
                .ifPresent(filterQueries -> {
                    String[] filterQueryArr = new String[filterQueries.size()];
                    query.setFilterQueries(filterQueries.toArray(filterQueryArr));
                });
    }

    public TurSEResults retrieveSolr(TurSolrInstance turSolrInstance,
            TurSEParameters turSEParameters, String defaultSortField) {
        SolrQuery query = new SolrQuery().setQuery(turSEParameters.getQuery())
                .setRows(turSEParameters.getRows())
                .setStart(firstRowPositionFromCurrentPage(turSEParameters));
        Optional.ofNullable(turSEParameters.getSort()).ifPresent(sort -> {
            if (sort.equalsIgnoreCase(TurSolrConstants.NEWEST)) {
                query.setSort(defaultSortField, ORDER.desc);
            } else if (sort.equalsIgnoreCase(TurSolrConstants.OLDEST)) {
                query.setSort(defaultSortField, ORDER.asc);
            }
        });
        filterQueryRequest(turSEParameters, query);
        return executeSolrQuery(turSolrInstance, query).map(queryResponse -> {
            TurSEResults turSEResults = TurSEResults.builder()
                    .spellCheck(spellCheckTerm(turSolrInstance, turSEParameters.getQuery()))
                    .results(queryResponse.getResults().stream()
                            .map(TurSolr::createTurSEResultFromDocument).toList())
                    .build();
            turSolrResultProcessor.turSEResultsParameters(turSEParameters, query, turSEResults, queryResponse);
            return turSEResults;
        }).orElse(TurSEResults.builder().build());
    }

    public static int firstRowPositionFromCurrentPage(TurSEParameters turSEParameters) {
        // Clamp to 0: a client-supplied page <= 0 would otherwise yield a negative Solr
        // 'start', which Solr rejects with "'start' parameter cannot be negative".
        return Math.max(0, (turSEParameters.getCurrentPage() - 1) * turSEParameters.getRows());
    }

    public static TurSEResult createTurSEResultFromDocument(SolrDocument document) {
        Map<String, Object> fields = new HashMap<>();
        for (String attribute : document.getFieldNames()) {
            fields.put(attribute, document.getFieldValue(attribute));
        }
        return TurSEResult.builder().fields(fields).build();
    }

    public boolean commit(TurSolrInstance turSolrInstance) {
        if (!isCommitEnabled) {
            return true;
        }
        try {
            turSolrInstance.getUpdateClient().commit(turSolrInstance.getCore());
        } catch (SolrServerException | IOException e) {
            log.error(e.getMessage());
        }
        return true;
    }
}
