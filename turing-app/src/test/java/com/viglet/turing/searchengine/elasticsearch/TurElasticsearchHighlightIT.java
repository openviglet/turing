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
package com.viglet.turing.searchengine.elasticsearch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.searchengine.spi.TurSESearchField;
import com.viglet.turing.searchengine.spi.TurSESiteSettings;

/**
 * T1485 — against a real Elasticsearch, the highlight the SN search asks for marks a text
 * field in the site's tags, and a field stored once per page comes back as the pages that
 * matched, whole, with their labels.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Testcontainers(disabledWithoutDocker = true)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TurElasticsearchHighlightIT {

    private static final GenericContainer<?> ES = new GenericContainer<>(DockerImageName
            .parse("docker.elastic.co/elasticsearch/elasticsearch:9.1.0"))
                    .withExposedPorts(9200)
                    .withEnv("discovery.type", "single-node")
                    .withEnv("xpack.security.enabled", "false")
                    .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m")
                    .waitingFor(Wait.forHttp("/_cluster/health")
                            .forStatusCode(200)
                            .withStartupTimeout(java.time.Duration.ofMinutes(4)));

    private static final String INDEX = "hl_pages";
    private static final TurSESiteSettings SITE = TurSESiteSettings.builder().hl(1)
            .hlPre("<mark>").hlPost("</mark>").build();
    private static final List<TurSESearchField> FIELDS = List.of(
            TurSESearchField.builder().name("title").type(TurSEFieldType.TEXT).hl(1).build(),
            TurSESearchField.builder().name("text_pages").type(TurSEFieldType.TEXT).hl(1).build());

    private ElasticsearchClient client;

    @BeforeAll
    void startAndSeed() throws Exception {
        ES.start();
        String url = "http://" + ES.getHost() + ":" + ES.getMappedPort(9200);
        client = new ElasticsearchClient(new RestClientTransport(
                RestClient.builder(HttpHost.create(url)).build(), new JacksonJsonpMapper()));
        TurElasticsearchUtils.createIndex(url, INDEX,
                Map.of("title", TurSEFieldType.TEXT, "text_pages", TurSEFieldType.TEXT));
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("title", "Minutes of the board");
        doc.put("text_pages", List.of("p. 1: The board met.", "p. 2: The budget passed.",
                "p. 3: The notifiers were named."));
        client.index(i -> i.index(INDEX).id("minutes").document(doc));
        client.indices().refresh(r -> r.index(INDEX));
    }

    @AfterAll
    void stopContainer() {
        ES.stop();
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private Map<String, Object> search(String field, String text) throws Exception {
        SearchRequest.Builder builder = new SearchRequest.Builder().index(INDEX)
                .query(q -> q.match(m -> m.field(field).query(text)));
        TurElasticsearchHighlight.apply(builder, FIELDS, SITE);
        Hit<Map<String, Object>> hit = (Hit<Map<String, Object>>) (Hit) client
                .search(builder.build(), Map.class).hits().hits().getFirst();
        return TurElasticsearchHighlight.merge(hit.source(), hit.highlight(), FIELDS);
    }

    @Test
    void aMatchOnOnePageReturnsThatPageWholeAndMarked() throws Exception {
        assertThat(search("text_pages", "notifiers").get("text_pages"))
                .isEqualTo(List.of("p. 3: The <mark>notifiers</mark> were named."));
    }

    @Test
    void aMatchOnSeveralPagesKeepsThemInStoredOrder() throws Exception {
        assertThat(search("text_pages", "board budget").get("text_pages"))
                .isEqualTo(List.of("p. 1: The <mark>board</mark> met.", "p. 2: The <mark>budget</mark> passed."));
    }

    @Test
    void aFieldStoredOnceIsMarkedWholeAndTheOtherKeepsItsPages() throws Exception {
        Map<String, Object> fields = search("title", "board");

        assertThat(fields.get("title")).isEqualTo("Minutes of the <mark>board</mark>");
        assertThat(fields.get("text_pages")).isEqualTo(List.of("p. 1: The board met.",
                "p. 2: The budget passed.", "p. 3: The notifiers were named."));
    }
}
