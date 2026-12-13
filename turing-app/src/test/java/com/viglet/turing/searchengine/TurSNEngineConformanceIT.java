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
package com.viglet.turing.searchengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.apache.http.HttpHost;
import org.apache.http.HttpRequestInterceptor;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.Sort;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.elasticsearch.client.RestClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.sn.TurSNConfig;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.commons.sn.search.TurSNFilterQueryOperator;
import com.viglet.turing.commons.sn.search.TurSNSiteSearchContext;
import com.viglet.turing.searchengine.elasticsearch.TurElasticsearch;
import com.viglet.turing.searchengine.elasticsearch.TurElasticsearchInstance;
import com.viglet.turing.searchengine.elasticsearch.TurElasticsearchUtils;
import com.viglet.turing.searchengine.lucene.TurLuceneCustomFacets;
import com.viglet.turing.searchengine.lucene.TurLuceneDocumentHandler;
import com.viglet.turing.searchengine.lucene.TurLuceneInstance;
import com.viglet.turing.searchengine.lucene.TurLuceneQueryBuilder;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.sn.api.TurSNSites;
import com.viglet.turing.searchengine.spi.TurSESiteSearchConfig;
import com.viglet.turing.sn.api.TurSNSiteFieldExts;
import com.viglet.turing.searchengine.spi.TurSECustomSortItem;
import com.viglet.turing.searchengine.spi.TurSEIndexField;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;

/**
 * T1107 / §CXX — one Semantic Navigation request, two engines, the same documents.
 *
 * <p>The same small job catalog is indexed into Lucene, a live Elasticsearch and a
 * live Solr (the latest, 10, user-managed), each through its own production path:
 * Lucene through {@link TurLuceneDocumentHandler}; Elasticsearch into an index
 * created by {@link TurElasticsearchUtils#createIndex} (the mapping under test) and
 * filled by {@link TurElasticsearch#indexing}; Solr into a core created from the
 * configset the Turing Solr image ships, its fields declared by the provisioning
 * call, filled and searched through a real {@code TurSolr}. Every row of the table
 * is then asked of all three engines and must return the same ids: facet filters
 * in each shape
 * ({@code fq}, {@code fqAnd}, {@code fqOr}, {@code fqItemOperator}, ranges, ISO
 * dates, a custom facet selection) and every kind of sort ({@code newest},
 * {@code field:dir}, custom sorts with missing placement first and last).
 *
 * <p>The free text stays {@code *}: how text is matched is each engine's own.
 * Building the Solr row found T1109 (no core loaded from any Turing configset),
 * T1110 (core creation refused by Solr 10) and T1111 (exclusive-start ranges
 * returning nothing).
 *
 * @author Alexandre Oliveira
 * @since 2026.3.5
 */
@Testcontainers(disabledWithoutDocker = true)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TurSNEngineConformanceIT {

    private static final String INDEX = "turing_conformance_it";

    private static final GenericContainer<?> ES = new GenericContainer<>(DockerImageName
            .parse("docker.elastic.co/elasticsearch/elasticsearch:9.1.0"))
                    .withExposedPorts(9200)
                    .withEnv("discovery.type", "single-node")
                    .withEnv("xpack.security.enabled", "false")
                    .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m")
                    .waitingFor(Wait.forHttp("/_cluster/health")
                            .forStatusCode(200)
                            .withStartupTimeout(java.time.Duration.ofMinutes(4)));

    /** id, sector, salary, publishedAt, expiresAt (null = the job never closes), title. */
    private static final Object[][] JOBS = {
            { "creche", "educacao", 2000, "2026-10-20T00:00:00Z", "2026-11-30T00:00:00Z",
                    "Two days in the hills: the kit list" },
            { "baba", "domestico", 1800, "2026-10-01T00:00:00Z", null, "Trail kit for beginners" },
            { "monitor", "educacao", 1500, "2026-09-01T00:00:00Z", "2026-10-30T00:00:00Z", "Summer camp monitor" },
            { "enfermeira", "saude", 4000, "2026-10-22T00:00:00Z", "2026-11-15T00:00:00Z", "Night shift nurse" },
            { "dados", "tecnologia", 9000, "2026-08-01T00:00:00Z", null, "Data engineer" } };

    /** T1479 — the fold key field, and the work the two kit guides are copies of. */
    private static final String FOLD_KEY = com.viglet.turing.sn.TurSNKeyFold.FIELD;
    private static final String KIT_WORK = "https://repo.example.org/handle/kit";

    private static final Map<String, TurSEFieldType> FIELD_TYPES = new LinkedHashMap<>();

    static {
        FIELD_TYPES.put(TurSNFieldName.ID, TurSEFieldType.STRING);
        FIELD_TYPES.put("sector", TurSEFieldType.STRING);
        FIELD_TYPES.put("salary", TurSEFieldType.INT);
        FIELD_TYPES.put("publishedAt", TurSEFieldType.DATE);
        FIELD_TYPES.put("expiresAt", TurSEFieldType.DATE);
        FIELD_TYPES.put("title", TurSEFieldType.TEXT);
        FIELD_TYPES.put(FOLD_KEY, TurSEFieldType.STRING);
    }


    private static final String SOLR_CORE = "turing_conformance";

    private GenericContainer<?> solrContainer;
    private com.viglet.turing.searchengine.solr.TurSolr solr;
    private com.viglet.turing.searchengine.solr.TurSolrInstance solrInstance;
    private TurSNSite site;
    private TurElasticsearch elasticsearch;
    private TurElasticsearchInstance esInstance;
    private TurLuceneQueryBuilder luceneQueryBuilder;
    private List<TurSNSiteFieldExt> catalogFields;
    private TurSESiteSearchConfig catalogSortRepository;
    private IndexSearcher luceneSearcher;
    private DirectoryReader luceneReader;
    private TurLuceneCustomFacets catalogCustomFacets;

    private static ElasticsearchClient client(String url) {
        URI uri = URI.create(url);
        RestClient restClient = RestClient
                .builder(new HttpHost(uri.getHost(), uri.getPort(), uri.getScheme()))
                .setHttpClientConfigCallback(builder -> {
                    builder.addInterceptorLast((HttpRequestInterceptor) (request, context) -> {
                        request.removeHeaders("Content-Type");
                        request.removeHeaders("Accept");
                        request.setHeader("Content-Type", "application/json");
                        request.setHeader("Accept", "application/json");
                    });
                    return builder;
                })
                .build();
        return new ElasticsearchClient(new RestClientTransport(restClient, new JacksonJsonpMapper()));
    }

    private static Map<String, Object> attributes(Object[] job) {
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put(TurSNFieldName.ID, job[0]);
        attrs.put("sector", job[1]);
        attrs.put("salary", job[2]);
        attrs.put("publishedAt", job[3]);
        if (job[4] != null) {
            attrs.put("expiresAt", job[4]);
        }
        attrs.put("title", job[5]);
        // T1479 — the two kit guides are one work; every other job is a work of its own.
        attrs.put(FOLD_KEY, "creche".equals(job[0]) || "baba".equals(job[0]) ? KIT_WORK : job[0]);
        return attrs;
    }

    private static List<TurSECustomSortItem> customSort(TurSNSiteCustomSortMissingEnum missing) {
        return List.of(new TurSECustomSortItem("expiresAt", TurSNSiteCustomSortOrderEnum.ASC, missing));
    }

    @BeforeAll
    void indexTheCatalogIntoBothEngines() throws Exception {
        site = new TurSNSite();
        site.setId("site-jobs");
        site.setName("jobs");
        site.setDefaultDateField("publishedAt");

        List<TurSNSiteFieldExt> fields = FIELD_TYPES.entrySet().stream().map(e -> {
            TurSNSiteFieldExt ext = new TurSNSiteFieldExt();
            ext.setId("field-" + e.getKey());
            ext.setName(e.getKey());
            ext.setType(e.getValue());
            return ext;
        }).toList();
        catalogFields = fields;
        TurSNSiteFieldExts fieldRepository = mock(TurSNSiteFieldExts.class);
        when(fieldRepository.findByTurSNSiteAndEnabled(any(), anyInt())).thenReturn(fields);
        when(fieldRepository.findAll()).thenReturn(fields);
        when(fieldRepository.findByTurSNSiteAndFacetAndEnabledOrderByFacetPosition(any(), anyInt(), anyInt()))
                .thenReturn(List.of());
        TurSESiteSearchConfig sortRepository = mock(TurSESiteSearchConfig.class);
        when(sortRepository.customSort(any(), anyString())).thenReturn(Optional.empty());
        when(sortRepository.customSort(any(), eq("closingSoonest")))
                .thenReturn(Optional.of(customSort(TurSNSiteCustomSortMissingEnum.LAST)));
        when(sortRepository.customSort(any(), eq("openEndedFirst")))
                .thenReturn(Optional.of(customSort(TurSNSiteCustomSortMissingEnum.FIRST)));
        // A custom facet "posted" whose item "Recent" stands for publishedAt since Oct 15.
        TurLuceneCustomFacets customFacets = mock(TurLuceneCustomFacets.class);
        catalogCustomFacets = customFacets;
        when(customFacets.resolveFilter(any(), anyString(), anyString())).thenReturn(Optional.empty());
        when(customFacets.resolveFilter(any(), eq("posted"), eq("Recent"))).thenReturn(Optional.of(
                new TurLuceneCustomFacets.ItemFilter("publishedAt", TurSEFieldType.DATE,
                        "[2026-10-15T00:00:00Z TO *]")));

        // Lucene, through the production document handler.
        Map<String, TurSEIndexField> fieldMap = new LinkedHashMap<>();
        FIELD_TYPES.forEach((name, type) -> fieldMap.put(name, new TurSEIndexField(name, type, false)));
        when(sortRepository.indexFields(any())).thenReturn(fieldMap);
        // The engine reads the same fields through the search SPI (T1310).
        when(sortRepository.enabledFields(any()))
                .thenAnswer(invocation -> com.viglet.turing.searchengine.lucene.TurLuceneSpiFixtures.fields(fields));
        when(sortRepository.fieldTypes(any())).thenReturn(new LinkedHashMap<>(FIELD_TYPES));
        ByteBuffersDirectory directory = new ByteBuffersDirectory();
        IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(new StandardAnalyzer()));
        TurLuceneInstance luceneInstance = mock(TurLuceneInstance.class);
        when(luceneInstance.getWriter()).thenReturn(writer);
        TurLuceneDocumentHandler handler = new TurLuceneDocumentHandler(sortRepository, null);
        for (Object[] job : JOBS) {
            handler.indexing(luceneInstance, site.getId(), attributes(job));
        }
        writer.commit();
        luceneReader = DirectoryReader.open(writer);
        luceneSearcher = new IndexSearcher(luceneReader);
        luceneQueryBuilder = new TurLuceneQueryBuilder(sortRepository, null, null, customFacets);

        // Elasticsearch, through Turing's own mapping and indexing calls.
        ES.start();
        String url = "http://" + ES.getHost() + ":" + ES.getMappedPort(9200);
        TurElasticsearchUtils.createIndex(url, INDEX, FIELD_TYPES);
        ElasticsearchClient client = client(url);
        esInstance = new TurElasticsearchInstance(client, URI.create(url).toURL(), INDEX);
        TurSNSites siteRepository = mock(TurSNSites.class);
        when(siteRepository.findByNameIgnoreCase("jobs")).thenReturn(Optional.of(site));
        catalogSortRepository = sortRepository;
        // The engine reads the site through the search SPI (T1310), live so a test may flip its flags.
        when(sortRepository.siteSettings("jobs")).thenAnswer(invocation -> Optional.of(
                com.viglet.turing.searchengine.lucene.TurLuceneSpiFixtures.settings(site)));
        elasticsearch = new TurElasticsearch(sortRepository, customFacets);
        for (Object[] job : JOBS) {
            elasticsearch.indexing(esInstance, site.getName(), attributes(job));
        }
        client.indices().refresh(r -> r.index(INDEX));

        startSolr(fields, fieldRepository, sortRepository, siteRepository);
    }

    /**
     * Solr, from the configset Turing provisions cores with: the {@code en} configset
     * the Turing Solr image ships, the core created by {@code TurSolrUtils.createCore}, each field
     * declared by {@code TurSolrUtils.addOrUpdateField} (provisioning's own call), and
     * documents indexed and searched through a real {@code TurSolr}, whose query
     * builder, document handler and result processor are the production ones.
     */
    private void startSolr(List<TurSNSiteFieldExt> fields, TurSNSiteFieldExts fieldRepository,
            TurSESiteSearchConfig sortRepository,
            TurSNSites siteRepository) throws Exception {
        // The configset the Turing Solr image ships (containers/solr/Dockerfile copies it to
        // /var/solr/data/configsets), on the latest Solr in user-managed mode: the solr:10
        // image starts in SolrCloud mode unless told otherwise.
        java.nio.file.Path configSet = java.nio.file.Path.of("..", "containers", "solr", "config", "solr",
                "configsets", "en").toAbsolutePath().normalize();
        solrContainer = new GenericContainer<>(DockerImageName.parse("solr:10.0.0"))
                .withExposedPorts(8983)
                .withCommand("solr-foreground", "--user-managed")
                .withCopyToContainer(org.testcontainers.utility.MountableFile.forHostPath(configSet, 0777),
                        "/tmp/configsets/en")
                .waitingFor(Wait.forHttp("/solr/admin/info/system").forStatusCode(200));
        solrContainer.start();
        // Installed as the solr user after start: copied before, /var/solr/data is created as
        // root and Solr cannot write the new core's properties.
        var install = solrContainer.execInContainer("bash", "-c",
                "mkdir -p /var/solr/data/configsets && cp -r /tmp/configsets/en /var/solr/data/configsets/en");
        assertThat(install.getExitCode()).as(install.getStderr()).isZero();
        String host = "http://" + solrContainer.getHost() + ":" + solrContainer.getMappedPort(8983);
        assertThat(com.viglet.turing.searchengine.solr.TurSolrUtils.createCore(host, SOLR_CORE, "en")).as("Solr core").isTrue();
        com.viglet.turing.searchengine.persistence.model.TurSEInstance seInstance =
                new com.viglet.turing.searchengine.persistence.model.TurSEInstance();
        seInstance.setEndpointUrl(host);
        FIELD_TYPES.forEach((name, type) -> {
            if (!TurSNFieldName.ID.equals(name)) {
                com.viglet.turing.searchengine.solr.TurSolrUtils.addOrUpdateField(
                        com.viglet.turing.searchengine.solr.TurSolrFieldAction.ADD, seInstance, SOLR_CORE, name, type, true,
                        false);
            }
        });

        // "posted" -> "Recent": the same custom facet the other engines resolve, as Solr stores it.
        TurSNSiteFieldExt publishedAt = fields.stream().filter(f -> "publishedAt".equals(f.getName()))
                .findFirst().orElseThrow();
        com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacet posted =
                com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacet.builder()
                        .name("posted").turSNSiteFieldExt(publishedAt).build();
        posted.setItems(new HashSet<>(Set.of(
                com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacetItem.builder()
                        .label("Recent").position(1)
                        .rangeStartDate(java.time.Instant.parse("2026-10-15T00:00:00Z")).build())));
        var customFacetRepository = mock(
                com.viglet.turing.sn.api.TurSNSiteCustomFacets.class);
        when(customFacetRepository.findByFieldExtsWithDetails(any())).thenReturn(List.of(posted));
        var decimalNormalizer = mock(com.viglet.turing.searchengine.solr.TurDecimalFieldNormalizer.class);
        // T1310 — Solr reads the fields and the custom facet through the search SPI, mapped
        // from the stored rows by sn's own catalog.
        var enabledFacets = new com.viglet.turing.sn.facet.TurSNEnabledFacets(fieldRepository,
                customFacetRepository, mock(com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshotService.class));
        when(sortRepository.facetPlanFields(any())).thenAnswer(invocation ->
                com.viglet.turing.searchengine.lucene.TurLuceneSpiFixtures.fields(enabledFacets.enabledFields(site)));
        when(sortRepository.facetPlanFacets(any())).thenAnswer(invocation ->
                com.viglet.turing.searchengine.lucene.TurLuceneSpiFixtures.fields(enabledFacets.enabledFacets(site)));
        when(sortRepository.fieldCustomFacets(any())).thenAnswer(invocation ->
                new com.viglet.turing.sn.facet.TurSNCustomFacetCatalog(fieldRepository, customFacetRepository)
                        .fieldCustomFacets(fields));
        solr = new com.viglet.turing.searchengine.solr.TurSolr(false, 0,
                mock(com.viglet.turing.searchengine.solr.TurSNTargetingRules.class),
                sortRepository, decimalNormalizer,
                new com.viglet.turing.observability.TurSearchPipelineObservation(null));
        var solrClient = new org.apache.solr.client.solrj.impl.HttpJdkSolrClient.Builder(host + "/solr").build();
        solrInstance = new com.viglet.turing.searchengine.solr.TurSolrInstance(solrClient, new java.net.URL(host + "/solr"),
                SOLR_CORE);
        for (Object[] job : JOBS) {
            solr.indexing(solrInstance, site.getId(), attributes(job));
        }
        solrClient.commit(SOLR_CORE);
    }

    @AfterAll
    void stop() throws Exception {
        luceneReader.close();
        ES.stop();
        if (solrContainer != null) {
            solrContainer.stop();
        }
    }

    /** T1176 — the request's parameters, with the relaxed retry's match when asked. */
    private static TurSEParameters seParameters(TurSNSearchParams params, boolean relaxed) {
        TurSEParameters seParams = new TurSEParameters(params);
        seParams.setRelaxedMatch(relaxed);
        return seParams;
    }

    private List<String> solr(TurSNSearchParams params) {
        return solr(params, false);
    }

    private List<String> solr(TurSNSearchParams params, boolean relaxed) {
        TurSNSiteSearchContext context = new TurSNSiteSearchContext("jobs", new TurSNConfig(),
                seParameters(params, relaxed), java.util.Locale.US, URI.create("http://localhost/search"));
        return solr.retrieveSolrFromSN(solrInstance, context)
                .orElseThrow(() -> new AssertionError("Solr answered nothing"))
                .getResults().stream()
                .map(result -> String.valueOf(result.getFields().get(TurSNFieldName.ID)))
                .toList();
    }

    private static TurSNSearchParams request(Consumer<TurSNSearchParams> shape) {
        TurSNSearchParams params = new TurSNSearchParams();
        params.setQ("*");
        params.setRows(10);
        params.setP(1);
        shape.accept(params);
        return params;
    }

    private List<String> lucene(TurSNSearchParams params) throws Exception {
        return lucene(params, false);
    }

    private List<String> lucene(TurSNSearchParams params, boolean relaxed) throws Exception {
        TurSEParameters seParams = seParameters(params, relaxed);
        Sort sort = luceneQueryBuilder.buildSort(com.viglet.turing.searchengine.lucene.TurLuceneSpiFixtures.settings(site), seParams);
        var query = luceneQueryBuilder.buildQuery(com.viglet.turing.searchengine.lucene.TurLuceneSpiFixtures.settings(site), seParams);
        ScoreDoc[] hits = sort == null ? luceneSearcher.search(query, 10).scoreDocs
                : luceneSearcher.search(query, 10, sort).scoreDocs;
        List<String> ids = new ArrayList<>();
        for (ScoreDoc hit : hits) {
            ids.add(luceneSearcher.storedFields().document(hit.doc).get(TurSNFieldName.ID));
        }
        return ids;
    }

    private List<String> elasticsearch(TurSNSearchParams params) {
        return elasticsearch(params, false);
    }

    private List<String> elasticsearch(TurSNSearchParams params, boolean relaxed) {
        TurSNSiteSearchContext context = new TurSNSiteSearchContext("jobs", new TurSNConfig(),
                seParameters(params, relaxed), java.util.Locale.US, URI.create("http://localhost/search"));
        return elasticsearch.retrieveElasticsearchFromSN(esInstance, context)
                .orElseThrow(() -> new AssertionError("Elasticsearch answered nothing"))
                .getResults().stream()
                .map(result -> result.getFields().get(TurSNFieldName.ID).toString())
                .toList();
    }

    private com.viglet.turing.searchengine.result.TurSEResults collapsed(boolean onSolr, String field) {
        TurSEParameters seParams = seParameters(request(p -> { }), false);
        seParams.setCollapseField(field);
        TurSNSiteSearchContext context = new TurSNSiteSearchContext("jobs", new TurSNConfig(), seParams,
                java.util.Locale.US, URI.create("http://localhost/search"));
        return (onSolr ? solr.retrieveSolrFromSN(solrInstance, context)
                : elasticsearch.retrieveElasticsearchFromSN(esInstance, context))
                .orElseThrow(() -> new AssertionError("the engine answered nothing"));
    }

    /**
     * T1479 — Solr and Elasticsearch collapse the whole result set on the fold
     * key: one result per work, counted once, the other copy returned with it.
     */
    @ParameterizedTest(name = "solr={0}")
    @org.junit.jupiter.params.provider.ValueSource(booleans = { true, false })
    void solrAndElasticsearchCollapseOneWorkIntoOneResult(boolean onSolr) {
        var results = collapsed(onSolr, FOLD_KEY);

        assertThat(results.getNumFound()).isEqualTo(4);
        assertThat(results.getResults()).hasSize(4);
        var kit = results.getResults().stream()
                .filter(result -> KIT_WORK.equals(String.valueOf(result.getFields().get(FOLD_KEY))))
                .toList();
        assertThat(kit).hasSize(1);
        Set<String> copies = new HashSet<>();
        copies.add(String.valueOf(kit.get(0).getFields().get(TurSNFieldName.ID)));
        kit.get(0).getCollapsedMembers()
                .forEach(member -> copies.add(String.valueOf(member.getFields().get(TurSNFieldName.ID))));
        assertThat(copies).containsExactlyInAnyOrder("creche", "baba");
        assertThat(results.getResults()).filteredOn(result -> result != kit.get(0))
                .allMatch(result -> result.getCollapsedMembers() == null);
    }

    /**
     * T1479 — a collapse field the index does not have, as before the first
     * document is indexed with a fold key, leaves the search as it was: Solr
     * checks the core's schema, and Elasticsearch searches again without it.
     */
    @ParameterizedTest(name = "solr={0}")
    @org.junit.jupiter.params.provider.ValueSource(booleans = { true, false })
    void aFieldTheIndexDoesNotHaveCollapsesNothing(boolean onSolr) {
        var results = collapsed(onSolr, "no_such_field");

        assertThat(results.getNumFound()).isEqualTo(5);
        assertThat(results.getResults()).hasSize(5);
    }

    /**
     * T1232 — Elasticsearch counts a custom facet, in the facet list and in its
     * drill-down, as many documents as a click on each item returns on Lucene.
     */
    @org.junit.jupiter.api.Test
    void elasticsearchCountsACustomFacetAsItsItemsFilter() throws Exception {
        when(catalogCustomFacets.facets(any(), any())).thenReturn(List.of(new TurLuceneCustomFacets.Facet("posted",
                1, List.of(new TurLuceneCustomFacets.Item("Recent", "Recent", new TurLuceneCustomFacets.ItemFilter(
                        "publishedAt", TurSEFieldType.DATE, "[2026-10-15T00:00:00Z TO *]")),
                        new TurLuceneCustomFacets.Item("Earlier", "Earlier", new TurLuceneCustomFacets.ItemFilter(
                                "publishedAt", TurSEFieldType.DATE, "[* TO 2026-10-15T00:00:00Z}"))))));
        when(catalogCustomFacets.resolveFilter(any(), eq("posted"), eq("Earlier"))).thenReturn(Optional.of(
                new TurLuceneCustomFacets.ItemFilter("publishedAt", TurSEFieldType.DATE,
                        "[* TO 2026-10-15T00:00:00Z}")));
        Integer facet = site.getFacet();
        site.setFacet(1);
        try {
            TurSNSiteSearchContext context = new TurSNSiteSearchContext("jobs", new TurSNConfig(),
                    seParameters(request(p -> { }), false), java.util.Locale.US, URI.create("http://localhost/search"));
            var listed = elasticsearch.retrieveElasticsearchFromSN(esInstance, context).orElseThrow()
                    .getFacetResults().stream().filter(result -> "posted".equals(result.getFacet()))
                    .findFirst().orElseThrow(() -> new AssertionError("no posted facet"));
            var drilled = elasticsearch.retrieveFacetElasticsearchFromSN(esInstance, context, "posted")
                    .orElseThrow().getFacetResults().getFirst();
            for (String label : List.of("Recent", "Earlier")) {
                int expected = lucene(request(p -> p.setFq(List.of("posted:" + label)))).size();
                assertThat(listed.getTurSEFacetResultAttr().get(label).getCount()).as(label).isEqualTo(expected);
                assertThat(drilled.getTurSEFacetResultAttr().get(label).getCount()).as(label).isEqualTo(expected);
            }
        } finally {
            site.setFacet(facet);
        }
    }

    /**
     * T1250 — a request that leaves the {@code sector} facet out gets no sector
     * facet from Elasticsearch, and its filter on sector still applies.
     */
    @org.junit.jupiter.api.Test
    void elasticsearchLeavesOutAFacetTheRequestExcludes() throws Exception {
        TurSNSiteFieldExt sector = catalogFields.stream().filter(f -> "sector".equals(f.getName()))
                .findFirst().orElseThrow();
        Integer siteFacet = site.getFacet();
        Integer sectorFacet = sector.getFacet();
        site.setFacet(1);
        sector.setFacet(1);
        when(catalogSortRepository.facetFields(any())).thenReturn(List.of(
                new com.viglet.turing.searchengine.spi.TurSEFacetField(sector.getName(), sector.getFacetPosition(),
                        sector.getFacetItemType())));
        try {
            java.util.function.Function<TurSNSearchParams, List<String>> facetsOf = params -> elasticsearch
                    .retrieveElasticsearchFromSN(esInstance, new TurSNSiteSearchContext("jobs", new TurSNConfig(),
                            seParameters(params, false), java.util.Locale.US, URI.create("http://localhost/search")))
                    .orElseThrow().getFacetResults().stream().map(result -> result.getFacet()).toList();

            assertThat(facetsOf.apply(request(p -> { }))).contains("sector");
            TurSNSearchParams excluding = request(p -> {
                p.setExf(List.of("sector"));
                p.setFq(List.of("sector:educacao"));
            });
            assertThat(facetsOf.apply(excluding)).doesNotContain("sector");
            assertThat(new HashSet<>(elasticsearch(excluding))).isEqualTo(Set.of("creche", "monitor"));
        } finally {
            site.setFacet(siteFacet);
            sector.setFacet(sectorFacet);
            when(catalogSortRepository.facetFields(any())).thenReturn(List.of());
        }
    }

    static Stream<Arguments> filters() {
        return Stream.of(
                Arguments.of("one value", request(p -> p.setFq(List.of("sector:educacao"))),
                        Set.of("creche", "monitor")),
                Arguments.of("two values of one field intersect", request(p -> p.setFq(List.of(
                        "sector:educacao", "sector:saude"))), Set.of()),
                Arguments.of("fqItemOperator OR unions them", request(p -> {
                    p.setFq(List.of("sector:educacao", "sector:saude"));
                    p.setFqiOp(TurSNFilterQueryOperator.OR);
                }), Set.of("creche", "monitor", "enfermeira")),
                Arguments.of("fqOr is OR'd with the rest", request(p -> {
                    p.setFq(List.of("sector:educacao"));
                    p.setFqOr(List.of("salary:9000"));
                }), Set.of("creche", "monitor", "dados")),
                Arguments.of("fqAnd intersects with an open range", request(p -> {
                    p.setFqAnd(List.of("sector:educacao"));
                    p.setFq(List.of("salary:[1600 TO *]"));
                }), Set.of("creche")),
                Arguments.of("an exclusive numeric bound", request(p -> p.setFq(List.of(
                        "salary:{1800 TO 4000]"))), Set.of("creche", "enfermeira")),
                Arguments.of("an ISO date range", request(p -> p.setFq(List.of(
                        "publishedAt:[2026-10-01T00:00:00Z TO *]"))), Set.of("creche", "baba", "enfermeira")),
                Arguments.of("a custom facet selection", request(p -> p.setFq(List.of("posted:Recent"))),
                        Set.of("creche", "enfermeira")),
                // T1233 — an exclusion narrows, alone or beside a selection, whatever the operators.
                Arguments.of("an exclusion beside a selection", request(p -> p.setFq(List.of(
                        "sector:educacao", "-salary:2000"))), Set.of("monitor")),
                Arguments.of("an exclusion alone", request(p -> p.setFq(List.of("-sector:educacao"))),
                        Set.of("baba", "enfermeira", "dados")),
                Arguments.of("an exclusion is never OR'd in", request(p -> {
                    p.setFq(List.of("sector:educacao", "-salary:2000"));
                    p.setFqOp(TurSNFilterQueryOperator.OR);
                    p.setFqiOp(TurSNFilterQueryOperator.OR);
                }), Set.of("monitor")),
                Arguments.of("an exclusion in fqOr still narrows", request(p -> {
                    p.setFq(List.of("sector:educacao"));
                    p.setFqOr(List.of("-salary:2000"));
                }), Set.of("monitor")),
                Arguments.of("a quoted exclusion", request(p -> p.setFq(List.of(
                        "sector:educacao", "-sector:\"educacao\""))), Set.of()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("filters")
    void bothEnginesFilterToTheSameDocuments(String name, TurSNSearchParams params, Set<String> expected)
            throws Exception {
        assertThat(new HashSet<>(lucene(params))).as("Lucene").isEqualTo(expected);
        assertThat(new HashSet<>(elasticsearch(params))).as("Elasticsearch").isEqualTo(expected);
        assertThat(new HashSet<>(solr(params))).as("Solr").isEqualTo(expected);
    }

    static Stream<Arguments> sorts() {
        return Stream.of(
                Arguments.of("newest", List.of("enfermeira", "creche", "baba", "monitor", "dados")),
                Arguments.of("salary:desc", List.of("dados", "enfermeira", "creche", "baba", "monitor")));
    }

    @ParameterizedTest(name = "sort={0}")
    @MethodSource("sorts")
    void bothEnginesSortTheSameWay(String sort, List<String> expected) throws Exception {
        TurSNSearchParams params = request(p -> p.setSort(sort));

        assertThat(lucene(params)).as("Lucene").containsExactlyElementsOf(expected);
        assertThat(elasticsearch(params)).as("Elasticsearch").containsExactlyElementsOf(expected);
        assertThat(solr(params)).as("Solr").containsExactlyElementsOf(expected);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("missingPlacements")
    void bothEnginesPlaceJobsWithoutAnExpiryWhereTheCustomSortSays(String sort, boolean missingLast)
            throws Exception {
        List<String> dated = List.of("monitor", "enfermeira", "creche");
        Set<String> openEnded = Set.of("baba", "dados");
        TurSNSearchParams params = request(p -> p.setSort(sort));

        for (List<String> ids : List.of(lucene(params), elasticsearch(params), solr(params))) {
            List<String> datedPart = missingLast ? ids.subList(0, 3) : ids.subList(2, 5);
            List<String> openPart = missingLast ? ids.subList(3, 5) : ids.subList(0, 2);
            assertThat(datedPart).containsExactlyElementsOf(dated);
            assertThat(new HashSet<>(openPart)).isEqualTo(openEnded);
        }
    }

    /**
     * T1176 — the relaxed retry's words, as {@code TurSNQueryRelaxer} leaves a
     * question: every word required, nothing holds all four; relaxed, a title
     * with at least two of them matches, on every engine alike.
     */
    @org.junit.jupiter.api.Test
    void everyEngineMatchesHalfTheWordsOfARelaxedQuery() throws Exception {
        TurSNSearchParams strict = request(p -> p.setQ("kit two days hills trail"));
        assertThat(lucene(strict)).as("Lucene, every word").isEmpty();
        assertThat(elasticsearch(strict)).as("Elasticsearch, every word").isEmpty();
        assertThat(solr(strict)).as("Solr, every word").isEmpty();

        Set<String> expected = Set.of("creche", "baba");
        assertThat(new HashSet<>(lucene(strict, true))).as("Lucene, relaxed").isEqualTo(expected);
        assertThat(new HashSet<>(elasticsearch(strict, true))).as("Elasticsearch, relaxed").isEqualTo(expected);
        assertThat(new HashSet<>(solr(strict, true))).as("Solr, relaxed").isEqualTo(expected);
    }

    /**
     * T1447 — every engine looks a document up by id (what a spotlight pins): the
     * indexed document, its fields whole, and nothing from outside the search's
     * partition (T1209).
     */
    @org.junit.jupiter.api.Test
    void everyEngineFindsADocumentByIdInsideThePartition() throws Exception {
        TurLuceneInstance luceneInstance = mock(TurLuceneInstance.class);
        when(luceneInstance.getSearcher()).thenReturn(luceneSearcher);
        var luceneProcess = mock(com.viglet.turing.searchengine.lucene.TurLuceneInstanceProcess.class);
        when(luceneProcess.initLuceneInstance(anyString(), any(java.util.Locale.class)))
                .thenReturn(Optional.of(luceneInstance));
        var lucenePlugin = new com.viglet.turing.searchengine.lucene.TurLuceneSearchEnginePlugin(null,
                luceneProcess, luceneQueryBuilder, catalogSortRepository, null, null);
        var esProcess = mock(com.viglet.turing.searchengine.elasticsearch.TurElasticsearchInstanceProcess.class);
        when(esProcess.initElasticsearchInstance(anyString(), any(java.util.Locale.class)))
                .thenReturn(Optional.of(esInstance));
        var esPlugin = new com.viglet.turing.searchengine.elasticsearch.TurElasticsearchSearchEnginePlugin(
                elasticsearch, esProcess, catalogSortRepository);
        var se = new com.viglet.turing.searchengine.spi.TurSESite(site.getId(), site.getName(), null, null, null);

        for (var partition : java.util.Arrays.asList(null,
                new com.viglet.turing.commons.se.TurSEPartition("sector", "tecnologia"))) {
            TurSEParameters params = seParameters(request(p -> { }), false);
            params.setPartition(partition);
            TurSNSiteSearchContext context = new TurSNSiteSearchContext("jobs", new TurSNConfig(), params,
                    java.util.Locale.US, URI.create("http://localhost/search"));
            assertThat(lucenePlugin.findById(context, se, "dados").orElseThrow().getFields())
                    .as("Lucene").containsEntry("title", "Data engineer");
            assertThat(esPlugin.findById(context, se, "dados").orElseThrow().getFields())
                    .as("Elasticsearch").containsEntry("title", "Data engineer");
            assertThat(String.valueOf(solr.findById(solrInstance, "jobs", "dados", context).getFields().get("title")))
                    .as("Solr").contains("Data engineer");
        }

        TurSEParameters other = seParameters(request(p -> { }), false);
        other.setPartition(new com.viglet.turing.commons.se.TurSEPartition("sector", "educacao"));
        TurSNSiteSearchContext outside = new TurSNSiteSearchContext("jobs", new TurSNConfig(), other,
                java.util.Locale.US, URI.create("http://localhost/search"));
        assertThat(lucenePlugin.findById(outside, se, "dados")).as("Lucene, another partition").isEmpty();
        assertThat(esPlugin.findById(outside, se, "dados")).as("Elasticsearch, another partition").isEmpty();
        assertThat(solr.findById(solrInstance, "jobs", "dados", outside).getFields())
                .as("Solr, another partition").isNullOrEmpty();
        assertThat(lucenePlugin.findById(outside, se, "missing")).as("Lucene, unknown id").isEmpty();
        assertThat(esPlugin.findById(outside, se, "missing")).as("Elasticsearch, unknown id").isEmpty();
    }

    /**
     * T1451 — every engine looks documents up by field values, what a merge
     * provider joins on: each value exact, every field required, and a list asking
     * the field to hold each of its values.
     */
    @org.junit.jupiter.api.Test
    void everyEngineFindsDocumentsByFieldValues() throws Exception {
        TurLuceneInstance luceneInstance = mock(TurLuceneInstance.class);
        when(luceneInstance.getSearcher()).thenReturn(luceneSearcher);
        var luceneProcess = mock(com.viglet.turing.searchengine.lucene.TurLuceneInstanceProcess.class);
        when(luceneProcess.initLuceneInstance(anyString(), any(java.util.Locale.class)))
                .thenReturn(Optional.of(luceneInstance));
        var lucenePlugin = new com.viglet.turing.searchengine.lucene.TurLuceneSearchEnginePlugin(null,
                luceneProcess, luceneQueryBuilder, catalogSortRepository, null, null);
        var esProcess = mock(com.viglet.turing.searchengine.elasticsearch.TurElasticsearchInstanceProcess.class);
        when(esProcess.initElasticsearchInstance(anyString(), any(java.util.Locale.class)))
                .thenReturn(Optional.of(esInstance));
        var esPlugin = new com.viglet.turing.searchengine.elasticsearch.TurElasticsearchSearchEnginePlugin(
                elasticsearch, esProcess, catalogSortRepository);
        var se = new com.viglet.turing.searchengine.spi.TurSESite(site.getId(), site.getName(), null, null, null);
        java.util.function.Function<Map<String, Object>, List<Set<String>>> idsOnEveryEngine = values -> List.of(
                idsOf(lucenePlugin.findByFieldValues(se, java.util.Locale.US, values)),
                idsOf(esPlugin.findByFieldValues(se, java.util.Locale.US, values)),
                idsOf(solr.solrResultAnd(solrInstance, values).stream()
                        .map(doc -> com.viglet.turing.searchengine.solr.TurSolrUtils.createTurSEResultFromDocument(doc)
                                .getFields())
                        .toList()));

        assertThat(idsOnEveryEngine.apply(Map.of("sector", "tecnologia", TurSNFieldName.ID, "dados")))
                .as("both fields").containsOnly(Set.of("dados"));
        assertThat(idsOnEveryEngine.apply(Map.of("sector", "educacao")))
                .as("one field").containsOnly(Set.of("creche", "monitor"));
        assertThat(idsOnEveryEngine.apply(Map.of("sector", List.of("tecnologia", "saude"))))
                .as("a list asks for every value").containsOnly(Set.of());
        assertThat(idsOnEveryEngine.apply(Map.of("sector", List.of("tecnologia", "tecnologia"))))
                .as("a list of one value").containsOnly(Set.of("dados"));
        assertThat(idsOnEveryEngine.apply(Map.of("sector", "(\"tecnologia\" AND \"saude\")")))
                .as("engine syntax is a value, not a query").containsOnly(Set.of());
    }

    private static Set<String> idsOf(List<Map<String, Object>> documents) {
        Set<String> ids = new HashSet<>();
        documents.forEach(doc -> ids.add(String.valueOf(
                doc.get(TurSNFieldName.ID) instanceof List<?> many ? many.getFirst() : doc.get(TurSNFieldName.ID))));
        return ids;
    }

    /**
     * T1185 — a title holding the query as a phrase ranks first on Elasticsearch,
     * as on Lucene (T1177), above a document that repeats the words in its body.
     */
    @org.junit.jupiter.api.Test
    void aTitleHoldingTheQueryAsAPhraseRanksFirstOnElasticsearch() throws Exception {
        String index = "turing_title_phrase_it";
        String url = "http://" + ES.getHost() + ":" + ES.getMappedPort(9200);
        Map<String, TurSEFieldType> types = new LinkedHashMap<>();
        types.put(TurSNFieldName.ID, TurSEFieldType.STRING);
        types.put("title", TurSEFieldType.TEXT);
        types.put("text", TurSEFieldType.TEXT);
        TurElasticsearchUtils.createIndex(url, index, types);
        ElasticsearchClient client = client(url);
        TurElasticsearchInstance instance = new TurElasticsearchInstance(client, URI.create(url).toURL(), index);
        TurSNSite phraseSite = new TurSNSite();
        phraseSite.setId("site-phrase");
        phraseSite.setName("phrase");
        List<TurSNSiteFieldExt> fields = types.entrySet().stream().map(e -> {
            TurSNSiteFieldExt ext = new TurSNSiteFieldExt();
            ext.setName(e.getKey());
            ext.setType(e.getValue());
            return ext;
        }).toList();
        TurSESiteSearchConfig sortRepository = mock(TurSESiteSearchConfig.class);
        when(sortRepository.siteSettings("phrase")).thenReturn(Optional.of(
                com.viglet.turing.searchengine.lucene.TurLuceneSpiFixtures.settings(phraseSite)));
        when(sortRepository.enabledFields(any()))
                .thenReturn(com.viglet.turing.searchengine.lucene.TurLuceneSpiFixtures.fields(fields));
        TurElasticsearch engine = new TurElasticsearch(sortRepository, mock(TurLuceneCustomFacets.class));
        engine.indexing(instance, phraseSite.getName(), Map.of(TurSNFieldName.ID, "guide", "title",
                "How to choose a waterproof jacket", "text", "Ratings, breathability and fit."));
        engine.indexing(instance, phraseSite.getName(), Map.of(TurSNFieldName.ID, "shell", "title",
                "Jacket shell, waterproof and light", "text",
                "A waterproof jacket. This waterproof jacket is a jacket that stays waterproof."));
        client.indices().refresh(r -> r.index(index));

        TurSNSiteSearchContext context = new TurSNSiteSearchContext("phrase", new TurSNConfig(),
                new TurSEParameters(request(p -> p.setQ("waterproof jacket"))), java.util.Locale.US,
                URI.create("http://localhost/search"));
        List<String> ids = engine.retrieveElasticsearchFromSN(instance, context)
                .orElseThrow(() -> new AssertionError("Elasticsearch answered nothing"))
                .getResults().stream()
                .map(result -> result.getFields().get(TurSNFieldName.ID).toString())
                .toList();

        assertThat(ids).containsExactly("guide", "shell");
    }

    /**
     * T1185 — on Solr, whose title expands synonyms at query time, the guide titled
     * with the query phrase still ranks above a product that only repeats a synonym:
     * the boost runs on the configsets' synonym-free {@code title_phrase}.
     */
    @org.junit.jupiter.api.Test
    void aTitleHoldingTheQueryAsAPhraseRanksFirstOnSolr() throws Exception {
        String core = "turing_phrase";
        var synonyms = solrContainer.execInContainer("bash", "-c",
                "echo 'raincoat, rain jacket, waterproof jacket' >> /var/solr/data/configsets/en/conf/synonyms.txt");
        assertThat(synonyms.getExitCode()).as(synonyms.getStderr()).isZero();
        String host = "http://" + solrContainer.getHost() + ":" + solrContainer.getMappedPort(8983);
        assertThat(com.viglet.turing.searchengine.solr.TurSolrUtils.createCore(host, core, "en")).as("Solr core").isTrue();
        var solrClient = new org.apache.solr.client.solrj.impl.HttpJdkSolrClient.Builder(host + "/solr").build();
        var instance = new com.viglet.turing.searchengine.solr.TurSolrInstance(solrClient, new java.net.URL(host + "/solr"), core);
        // indexing() adds fields to the map it is given, so each document is a mutable copy.
        solr.indexing(instance, site.getId(), new LinkedHashMap<>(Map.of(TurSNFieldName.ID, "guide", "title",
                "How to choose a waterproof jacket for walking in the hills in every season of the year",
                "text", "Ratings, breathability, fit, hoods, pockets, zips, weight and the price you pay.")));
        for (String colour : List.of("slate", "moss", "ember", "sky")) {
            solr.indexing(instance, site.getId(), new LinkedHashMap<>(Map.of(TurSNFieldName.ID, "catbells-" + colour,
                    "title", "Rain jacket " + colour, "text",
                    "Rain jacket with waterproof seams. A rain jacket, waterproof; the rain jacket packs small.")));
        }
        solrClient.commit(core);

        TurSNSiteSearchContext context = new TurSNSiteSearchContext("jobs", new TurSNConfig(),
                new TurSEParameters(request(p -> p.setQ("waterproof jacket"))), java.util.Locale.US,
                URI.create("http://localhost/search"));
        List<String> ids = solr.retrieveSolrFromSN(instance, context)
                .orElseThrow(() -> new AssertionError("Solr answered nothing"))
                .getResults().stream()
                .map(result -> String.valueOf(result.getFields().get(TurSNFieldName.ID)))
                .toList();

        assertThat(ids).as("the synonym finds the products").contains("catbells-slate");
        assertThat(ids.getFirst()).isEqualTo("guide");
    }

    /**
     * T1222 — the same ranking expressions rank the catalog in the same order on
     * Lucene (T1064) and Elasticsearch: the health job first by its sector's
     * weight, then the rest from the most recently published. Before T1222,
     * Elasticsearch ignored them and returned the catalog unordered.
     */
    @org.junit.jupiter.api.Test
    void rankingExpressionsRankTheSameOnLuceneAndElasticsearch() throws Exception {
        var siteSearchConfig = mock(com.viglet.turing.searchengine.spi.TurSESiteSearchConfig.class);
        when(siteSearchConfig.rankingExpressions(any())).thenReturn(List.of(
                rankingExpression("health-first", 10f, "sector", "saude"),
                rankingExpression("recent", 2f, "publishedAt", "asc")));
        java.util.Map<String, TurSEFieldType> catalogTypes = new java.util.LinkedHashMap<>();
        catalogFields.forEach(field -> catalogTypes.putIfAbsent(field.getName(), field.getType()));
        when(siteSearchConfig.fieldTypes(any())).thenReturn(catalogTypes);

        var luceneRanking = new com.viglet.turing.searchengine.lucene.TurLuceneRankingExpressions(siteSearchConfig);
        TurLuceneQueryBuilder rankedLucene = new TurLuceneQueryBuilder(catalogSortRepository, null,
                luceneRanking, null);
        TurSEParameters seParams = seParameters(request(p -> {
        }), false);
        List<String> lucene = new ArrayList<>();
        for (ScoreDoc hit : luceneSearcher.search(rankedLucene.buildQuery(com.viglet.turing.searchengine.lucene.TurLuceneSpiFixtures.settings(site), seParams), 10).scoreDocs) {
            lucene.add(luceneSearcher.storedFields().document(hit.doc).get(TurSNFieldName.ID));
        }

        var esRanking = new com.viglet.turing.searchengine.elasticsearch.TurElasticsearchRankingExpressions(
                siteSearchConfig);
        TurElasticsearch rankedEs = new TurElasticsearch(catalogSortRepository, mock(TurLuceneCustomFacets.class), esRanking);
        TurSNSiteSearchContext context = new TurSNSiteSearchContext("jobs", new TurSNConfig(),
                seParams, java.util.Locale.US, URI.create("http://localhost/search"));
        List<String> es = rankedEs.retrieveElasticsearchFromSN(esInstance, context)
                .orElseThrow(() -> new AssertionError("Elasticsearch answered nothing"))
                .getResults().stream()
                .map(result -> result.getFields().get(TurSNFieldName.ID).toString())
                .toList();

        List<String> expected = List.of("enfermeira", "creche", "baba", "monitor", "dados");
        assertThat(lucene).as("Lucene").containsExactlyElementsOf(expected);
        assertThat(es).as("Elasticsearch").containsExactlyElementsOf(expected);
    }

    private static com.viglet.turing.searchengine.spi.TurSERankingExpression rankingExpression(String name,
            float weight, String attribute, String value) {
        return new com.viglet.turing.searchengine.spi.TurSERankingExpression(name, weight,
                List.of(new com.viglet.turing.searchengine.spi.TurSERankingCondition(attribute,
                        com.viglet.turing.searchengine.spi.TurSERankingCondition.Kind.IS, value)));
    }

    static Stream<Arguments> missingPlacements() {
        return Stream.of(Arguments.of("closingSoonest", true), Arguments.of("openEndedFirst", false));
    }
}
