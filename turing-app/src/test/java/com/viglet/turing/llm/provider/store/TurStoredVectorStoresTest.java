/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.llm.provider.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chroma.vectorstore.ChromaApi;
import org.springframework.ai.chroma.vectorstore.ChromaVectorStore;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.milvus.MilvusVectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import com.google.protobuf.ByteString;

import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.DataType;
import io.milvus.grpc.FieldData;
import io.milvus.grpc.FloatArray;
import io.milvus.grpc.IDs;
import io.milvus.grpc.JSONArray;
import io.milvus.grpc.QueryResults;
import io.milvus.grpc.ScalarField;
import io.milvus.grpc.SearchResultData;
import io.milvus.grpc.SearchResults;
import io.milvus.grpc.StringArray;
import io.milvus.grpc.VectorField;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.dml.QueryParam;
import io.milvus.param.dml.SearchParam;

/**
 * T1458 — the stored-vector seam on the PgVector, Chroma and Milvus stores: the
 * embedding a point holds is read by id, and a search from a vector embeds nothing.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurStoredVectorStoresTest {

    private final EmbeddingModel embeddingModel = mock(EmbeddingModel.class);

    // --- PgVector -------------------------------------------------------------

    @Test
    void pgVectorParsesThePgvectorTextForm() {
        assertThat(TurPgVectorStore.parseVector("[0.5,-1,2.25]")).containsExactly(0.5f, -1f, 2.25f);
        assertThat(TurPgVectorStore.parseVector(" [ 1 , 2 ] ")).containsExactly(1f, 2f);
        assertThat(TurPgVectorStore.parseVector("[]")).isNull();
        assertThat(TurPgVectorStore.parseVector(null)).isNull();
    }

    @Test
    void pgVectorReadsTheStoredEmbeddingByUuid() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID id = UUID.randomUUID();
        when(jdbc.queryForList(anyString(), eq(String.class), eq(id))).thenReturn(List.of("[0.1,0.2]"));
        TurPgVectorStore store = pgStore(jdbc);

        assertThat(store.storedVector(id.toString())).hasValueSatisfying(
                v -> assertThat(v).containsExactly(0.1f, 0.2f));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(String.class), eq(id));
        assertThat(sql.getValue()).contains("public.tur_vectors").contains("WHERE id = ?");
        verify(embeddingModel, never()).embed(anyString());
    }

    @Test
    void pgVectorAnswersEmptyForAMissingRowOrAFailure() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class))).thenReturn(List.of());
        assertThat(pgStore(jdbc).storedVector("not-a-uuid")).isEmpty();

        JdbcTemplate failing = mock(JdbcTemplate.class);
        when(failing.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenThrow(new IllegalStateException("down"));
        assertThat(pgStore(failing).storedVector(UUID.randomUUID().toString())).isEmpty();
        assertThat(pgStore(failing).storedVector(" ")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void pgVectorSearchesFromTheGivenVectorWithTheFilterAndThreshold() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        TurPgVectorStore store = pgStore(jdbc);

        store.similaritySearch(new float[] { 0.3f, 0.4f }, 7, 0.25,
                new FilterExpressionBuilder().eq("siteId", "s1").build());

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), args.capture());
        assertThat(sql.getValue()).contains("public.tur_vectors").contains("::jsonpath").contains("siteId");
        Object[] bound = args.getValue();
        assertThat(bound).hasSize(4);
        assertThat(bound[2]).isEqualTo(0.75);
        assertThat(bound[3]).isEqualTo(7);
        verify(embeddingModel, never()).embed(anyString());
    }

    @Test
    void pgVectorSearchAnswersNothingForAnEmptyVector() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        assertThat(pgStore(jdbc).similaritySearch(new float[0], 5, 0, null)).isEmpty();
        assertThat(pgStore(jdbc).similaritySearch(new float[] { 1f }, 0, 0, null)).isEmpty();
    }

    private TurPgVectorStore pgStore(JdbcTemplate jdbc) {
        return new TurPgVectorStore(PgVectorStore.builder(jdbc, embeddingModel).schemaName("public")
                .vectorTableName("tur_vectors").initializeSchema(false), jdbc, "public", "tur_vectors");
    }

    // --- Chroma ---------------------------------------------------------------

    @Test
    void chromaReadsTheStoredEmbeddingById() {
        ChromaApi api = chromaApi();
        when(api.getEmbeddings(eq("t"), eq("d"), eq("cid"), any(ChromaApi.GetEmbeddingsRequest.class)))
                .thenReturn(new ChromaApi.GetEmbeddingResponse(List.of("doc-1"),
                        List.<float[]>of(new float[] { 0.6f, 0.8f }), null, null));

        assertThat(chromaStore(api).storedVector("doc-1")).hasValueSatisfying(
                v -> assertThat(v).containsExactly(0.6f, 0.8f));
        ArgumentCaptor<ChromaApi.GetEmbeddingsRequest> request =
                ArgumentCaptor.forClass(ChromaApi.GetEmbeddingsRequest.class);
        verify(api).getEmbeddings(eq("t"), eq("d"), eq("cid"), request.capture());
        assertThat(request.getValue().ids()).containsExactly("doc-1");
        verify(embeddingModel, never()).embed(anyString());
    }

    @Test
    void chromaAnswersEmptyForAMissingPointOrAFailure() {
        ChromaApi api = chromaApi();
        when(api.getEmbeddings(anyString(), anyString(), anyString(), any(ChromaApi.GetEmbeddingsRequest.class)))
                .thenReturn(new ChromaApi.GetEmbeddingResponse(List.of(), List.of(), null, null))
                .thenThrow(new IllegalStateException("down"));
        TurChromaVectorStore store = chromaStore(api);

        assertThat(store.storedVector("gone")).isEmpty();
        assertThat(store.storedVector("doc-1")).isEmpty();
        assertThat(store.storedVector(null)).isEmpty();
    }

    @Test
    void chromaSearchesByQueryEmbeddingsAndKeepsTheThreshold() {
        ChromaApi api = chromaApi();
        when(api.queryCollection(eq("t"), eq("d"), eq("cid"), any(ChromaApi.QueryRequest.class)))
                .thenReturn(new ChromaApi.QueryResponse(List.of(List.of("a", "b")), null,
                        List.of(List.of("near", "far")),
                        List.of(List.of(Map.of("siteId", "s1"), Map.of("siteId", "s1"))),
                        List.of(List.of(0.1, 0.9))));

        List<Document> found = chromaStore(api).similaritySearch(new float[] { 1f, 0f }, 5, 0.5,
                new FilterExpressionBuilder().eq("siteId", "s1").build());

        assertThat(found).extracting(Document::getId).containsExactly("a");
        assertThat(found.getFirst().getScore()).isEqualTo(0.9, org.assertj.core.data.Offset.offset(1e-9));
        ArgumentCaptor<ChromaApi.QueryRequest> request = ArgumentCaptor.forClass(ChromaApi.QueryRequest.class);
        verify(api).queryCollection(eq("t"), eq("d"), eq("cid"), request.capture());
        assertThat(request.getValue().queryEmbeddings().getFirst()).containsExactly(1f, 0f);
        assertThat(request.getValue().where()).isNotNull();
        verify(embeddingModel, never()).embed(anyString());
    }

    private ChromaApi chromaApi() {
        ChromaApi api = mock(ChromaApi.class);
        when(api.getCollection("t", "d", "c")).thenReturn(new ChromaApi.Collection("cid", "c", Map.of()));
        return api;
    }

    private TurChromaVectorStore chromaStore(ChromaApi api) {
        return new TurChromaVectorStore(mock(ChromaVectorStore.class), api, embeddingModel, "t", "d", "c");
    }

    // --- Milvus ---------------------------------------------------------------

    @Test
    void milvusReadsTheStoredEmbeddingById() {
        MilvusServiceClient client = mock(MilvusServiceClient.class);
        FieldData embedding = FieldData.newBuilder().setFieldName(MilvusVectorStore.EMBEDDING_FIELD_NAME)
                .setType(DataType.FloatVector)
                .setVectors(VectorField.newBuilder().setDim(2)
                        .setFloatVector(FloatArray.newBuilder().addData(0.25f).addData(0.5f)))
                .build();
        when(client.query(any(QueryParam.class)))
                .thenReturn(R.success(QueryResults.newBuilder().addFieldsData(embedding).build()));

        assertThat(milvusStore(client).storedVector("doc-\"1")).hasValueSatisfying(
                v -> assertThat(v).containsExactly(0.25f, 0.5f));
        ArgumentCaptor<QueryParam> query = ArgumentCaptor.forClass(QueryParam.class);
        verify(client).query(query.capture());
        assertThat(query.getValue().getExpr()).isEqualTo("doc_id in [\"doc-\\\"1\"]");
        verify(embeddingModel, never()).embed(anyString());
    }

    @Test
    void milvusAnswersEmptyForAFailedQuery() {
        MilvusServiceClient client = mock(MilvusServiceClient.class);
        when(client.query(any(QueryParam.class))).thenReturn(R.failed(new IllegalStateException("down")));
        assertThat(milvusStore(client).storedVector("doc-1")).isEmpty();
        assertThat(milvusStore(client).storedVector("")).isEmpty();
    }

    @Test
    void milvusSearchesFromTheGivenVectorAndKeepsTheThreshold() {
        MilvusServiceClient client = mock(MilvusServiceClient.class);
        SearchResultData data = SearchResultData.newBuilder().setNumQueries(1).setTopK(2).addTopks(2)
                .setIds(IDs.newBuilder().setStrId(StringArray.newBuilder().addData("a").addData("b")))
                .addScores(0.9f).addScores(0.2f)
                .addFieldsData(varchar(MilvusVectorStore.DOC_ID_FIELD_NAME, "a", "b"))
                .addFieldsData(varchar(MilvusVectorStore.CONTENT_FIELD_NAME, "near", "far"))
                .addFieldsData(json(MilvusVectorStore.METADATA_FIELD_NAME, "{\"siteId\":\"s1\"}",
                        "{\"siteId\":\"s1\"}"))
                .build();
        when(client.search(any(SearchParam.class)))
                .thenReturn(R.success(SearchResults.newBuilder().setResults(data).build()));

        List<Document> found = milvusStore(client).similaritySearch(new float[] { 1f, 0f }, 5, 0.5,
                new FilterExpressionBuilder().eq("siteId", "s1").build());

        assertThat(found).extracting(Document::getId).containsExactly("a");
        assertThat(found.getFirst().getText()).isEqualTo("near");
        assertThat(found.getFirst().getMetadata()).containsEntry("siteId", "s1");
        ArgumentCaptor<SearchParam> search = ArgumentCaptor.forClass(SearchParam.class);
        verify(client).search(search.capture());
        assertThat(search.getValue().getTopK()).isEqualTo(5);
        assertThat(search.getValue().getExpr()).contains("siteId");
        verify(embeddingModel, never()).embed(anyString());
    }

    @Test
    void milvusSearchAnswersNothingForAFailedSearch() {
        MilvusServiceClient client = mock(MilvusServiceClient.class);
        when(client.search(any(SearchParam.class))).thenReturn(R.failed(new IllegalStateException("down")));
        assertThat(milvusStore(client).similaritySearch(new float[] { 1f }, 5, 0, null)).isEmpty();
    }

    private TurMilvusVectorStore milvusStore(MilvusServiceClient client) {
        return new TurMilvusVectorStore(MilvusVectorStore.builder(client, embeddingModel)
                .collectionName("tur_vectors").initializeSchema(false), client, "tur_vectors", MetricType.COSINE);
    }

    private static FieldData varchar(String name, String... values) {
        return FieldData.newBuilder().setFieldName(name).setType(DataType.VarChar)
                .setScalars(ScalarField.newBuilder().setStringData(StringArray.newBuilder()
                        .addAllData(List.of(values))))
                .build();
    }

    private static FieldData json(String name, String... values) {
        JSONArray.Builder array = JSONArray.newBuilder();
        for (String value : values) {
            array.addData(ByteString.copyFrom(value, StandardCharsets.UTF_8));
        }
        return FieldData.newBuilder().setFieldName(name).setType(DataType.JSON)
                .setScalars(ScalarField.newBuilder().setJsonData(array)).build();
    }
}
