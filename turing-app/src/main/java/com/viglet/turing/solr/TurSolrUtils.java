/*
 * Copyright (C) 2016-2023 the original author or authors.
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
package com.viglet.turing.solr;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.commons.collections4.KeyValue;
import org.apache.http.HttpHeaders;
import org.apache.solr.common.SolrDocument;
import org.jetbrains.annotations.NotNull;
import org.json.JSONObject;
import org.springframework.http.MediaType;

import com.google.gson.Gson;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.utils.TurCommonsUtils;
import com.viglet.turing.persistence.model.se.TurSEInstance;
import com.viglet.turing.plugins.se.TurSEQueryValidation;
import com.viglet.turing.se.result.TurSEResult;
import com.viglet.turing.solr.bean.TurSECoreInfo;
import com.viglet.turing.solr.bean.TurSolrFieldBean;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

@Slf4j
public class TurSolrUtils {

    public static final String STR_SUFFIX = "_str";
    /** Solr field type backing {@code TurSEFieldType.DATE_RANGE} ({@code solr.DateRangeField}). */
    public static final String DATE_RANGE_FIELD_TYPE = "daterange";
    public static final String SCHEMA_API_URL = "%s/solr/%s/schema";
    /** Limit for each sort / boost query validation request (connect and response). */
    public static final Duration VALIDATION_TIMEOUT = Duration.ofSeconds(5);

    private TurSolrUtils() {
        throw new IllegalStateException("Solr Utility class");
    }

    public static void clearCore(TurSEInstance turSEInstance, String coreName) {
        String json = "{\"delete\":{\"query\":\"*:*\"}}";
        HttpRequest request = getHttpRequestBuilderJson()
                .uri(URI.create(String.format("%s/solr/%s/update?commit=true",
                        getSolrUrl(turSEInstance), coreName)))
                .POST(BodyPublishers.ofString(json))
                .build();
        executeRequest(request, "Failed to clear core: " + coreName);
    }

    private static String getSolrUrl(TurSEInstance turSEInstance) {
        try {
            URI uri = URI.create(turSEInstance.getEndpointUrl());
            return uri.getScheme() + "://" + uri.getAuthority();
        } catch (Exception e) {
            return turSEInstance.getEndpointUrl();
        }
    }

    /**
     * Runs a {@code rows=0} query with the given sort clause so Solr parses it.
     * HTTP 400 means Solr rejected the clause; any other failure means it could
     * not be checked.
     *
     * @since 2026.2.9
     */
    public static TurSEQueryValidation validateSort(TurSEInstance turSEInstance, String coreName,
            String sortClause) {
        return validateSort(turSEInstance, coreName, sortClause, VALIDATION_TIMEOUT);
    }

    static TurSEQueryValidation validateSort(TurSEInstance turSEInstance, String coreName,
            String sortClause, Duration timeout) {
        return validateSelect(turSEInstance, coreName,
                "sort=" + URLEncoder.encode(sortClause, StandardCharsets.UTF_8), "sort", timeout);
    }

    /**
     * Runs a {@code rows=0} edismax query with the given boost query ({@code bq})
     * so Solr parses it — e.g. {@code periodo:NOW/HOUR^5} on a DATE_RANGE field.
     * Same status mapping as {@link #validateSort}.
     *
     * @since 2026.2.9
     */
    public static TurSEQueryValidation validateBoostQuery(TurSEInstance turSEInstance, String coreName,
            String boostQuery) {
        return validateBoostQuery(turSEInstance, coreName, boostQuery, VALIDATION_TIMEOUT);
    }

    static TurSEQueryValidation validateBoostQuery(TurSEInstance turSEInstance, String coreName,
            String boostQuery, Duration timeout) {
        return validateSelect(turSEInstance, coreName,
                "defType=edismax&bq=" + URLEncoder.encode(boostQuery, StandardCharsets.UTF_8), "boost query",
                timeout);
    }

    /**
     * Validations run while the console waits for a save, so a Solr that accepts the
     * connection but never answers must not hold the request: past {@code timeout}
     * (to connect, or to get the response) the result is {@code UNAVAILABLE}.
     */
    private static TurSEQueryValidation validateSelect(TurSEInstance turSEInstance, String coreName,
            String extraParams, String what, Duration timeout) {
        URI uri = URI.create(String.format("%s/solr/%s/select?q=%s&rows=0&wt=json&%s",
                getSolrUrl(turSEInstance), coreName,
                URLEncoder.encode("*:*", StandardCharsets.UTF_8), extraParams));
        HttpRequest request = HttpRequest.newBuilder().uri(uri).timeout(timeout).GET().build();
        String errorMessage = "Failed to validate " + what + " on core: " + coreName;
        try (HttpClient client = getHttpClientBuilder().connectTimeout(timeout).build()) {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return switch (response.statusCode()) {
                case 200 -> TurSEQueryValidation.valid();
                case 400 -> TurSEQueryValidation.invalid(solrErrorMessage(response.body()));
                default -> TurSEQueryValidation.unavailable(String.format("Solr returned HTTP %d: %s",
                        response.statusCode(), solrErrorMessage(response.body())));
            };
        } catch (HttpTimeoutException e) {
            log.warn("{}: Solr did not respond within {} ms", errorMessage, timeout.toMillis());
            return TurSEQueryValidation.unavailable(
                    "Solr did not respond within %d ms.".formatted(timeout.toMillis()));
        } catch (IOException e) {
            log.error("{}: {}", errorMessage, e.getMessage(), e);
            return TurSEQueryValidation.unavailable("Solr is not reachable.");
        } catch (InterruptedException e) {
            log.error("{}: {}", errorMessage, e.getMessage(), e);
            Thread.currentThread().interrupt();
            return TurSEQueryValidation.unavailable("Solr is not reachable.");
        }
    }

    private static String solrErrorMessage(String body) {
        try {
            return new JSONObject(body).getJSONObject("error").optString("msg", body);
        } catch (Exception e) {
            return body == null ? "" : body.substring(0, Math.min(body.length(), 300));
        }
    }

    public static void deleteCore(String solrUrl, String name) {
        String uri = String.format(
                "%s/api/cores?action=UNLOAD&core=%s&deleteIndex=true&deleteDataDir=true&deleteInstanceDir=true",
                solrUrl, name);
        HttpRequest request = getHttpRequestBuilderJson()
                .uri(URI.create(uri))
                .GET()
                .build();
        executeRequest(request, "Failed to delete core: " + name);
    }

    public static TurSolrFieldBean getField(TurSEInstance turSEInstance, String coreName, String fieldName) {
        URI uri = getFieldUri(turSEInstance, coreName, fieldName);
        HttpRequest request = getHttpRequestBuilderJson()
                .uri(uri)
                .GET()
                .build();

        return executeRequest(request, "Failed to get field: " + fieldName)
                .filter(response -> response.statusCode() == 200)
                .map(HttpResponse::body)
                .map(JSONObject::new)
                .filter(json -> json.has("field"))
                .map(json -> new Gson().fromJson(json.getJSONObject("field").toString(), TurSolrFieldBean.class))
                .orElse(TurSolrFieldBean.builder().build());
    }

    private static URI getFieldUri(TurSEInstance turSEInstance, String coreName, String fieldName) {
        return URI.create(String.format("%s/solr/%s/schema/fields/%s",
                getSolrUrl(turSEInstance), coreName, fieldName));
    }

    public static boolean existsField(TurSEInstance turSEInstance, String coreName, String fieldName) {
        URI uri = getFieldUri(turSEInstance, coreName, fieldName);
        HttpRequest request = getHttpRequestBuilderJson()
                .uri(uri)
                .GET()
                .build();

        return executeRequest(request, "Failed to check field existence: " + fieldName)
                .map(response -> response.statusCode() == 200)
                .orElse(false);
    }

    public static void addOrUpdateField(TurSolrFieldAction turSolrFieldAction, TurSEInstance turSEInstance,
            String coreName, String fieldName, TurSEFieldType turSEFieldType,
            boolean stored, boolean multiValued) {
        ensureCurrencyFieldTypeByCore(turSEInstance, coreName, turSEFieldType);
        ensureDateRangeFieldTypeByCore(turSEInstance, coreName, turSEFieldType);

        Map<String, Object> fieldDetails = Map.of(
                "name", fieldName,
                "type", getSolrFieldType(turSEFieldType),
                "stored", stored,
                "multiValued", multiValued);

        executeSchemaAction(turSEInstance, coreName, turSolrFieldAction.getSolrAction(), fieldDetails);

        if (isCreateCopyFieldByCore(turSEInstance, coreName, fieldName, turSEFieldType)) {
            createCopyFieldByCore(turSEInstance, coreName, fieldName, multiValued);
        }
    }

    /**
     * Makes the Solr field multiValued while PRESERVING its current type. No-op
     * when the field is missing or already multiValued. It never changes the
     * field type: flipping a numeric/points type (e.g. pdouble→pfloat) corrupts
     * an index that already has documents ("cannot change field ... numBytes").
     *
     * @since 2026.2.7
     */
    public static void reconcileMultiValued(TurSEInstance turSEInstance, String coreName,
            String fieldName) {
        if (!existsField(turSEInstance, coreName, fieldName)) {
            return;
        }
        TurSolrFieldBean current = getField(turSEInstance, coreName, fieldName);
        if (current == null || current.isMultiValued()) {
            return;
        }
        TurSEFieldType preservedType = null;
        for (TurSEFieldType type : TurSEFieldType.values()) {
            if (getSolrFieldType(type).equals(current.getType())) {
                preservedType = type;
                break;
            }
        }
        if (preservedType == null) {
            log.warn("Skipping multiValued reconciliation for field '{}' (core '{}'): "
                    + "unknown Solr type '{}'", fieldName, coreName, current.getType());
            return;
        }
        addOrUpdateField(TurSolrFieldAction.REPLACE, turSEInstance, coreName, fieldName,
                preservedType, true, true);
    }

    private static void ensureCurrencyFieldTypeByCore(TurSEInstance turSEInstance,
            String coreName, TurSEFieldType turSEFieldType) {
        if (turSEFieldType != TurSEFieldType.CURRENCY) {
            return;
        }

        Map<String, Object> currencyFieldTypeDetails = new LinkedHashMap<>();
        currencyFieldTypeDetails.put("name", "currency");
        currencyFieldTypeDetails.put("class", "solr.CurrencyFieldType");
        currencyFieldTypeDetails.put("amountLongSuffix", "_l_ns");
        currencyFieldTypeDetails.put("codeStrSuffix", "_s_ns");
        currencyFieldTypeDetails.put("defaultCurrency", "USD");
        currencyFieldTypeDetails.put("currencyConfig", "currency.xml");

        executeSchemaAction(turSEInstance, coreName, "add-field-type", currencyFieldTypeDetails);
    }

    /**
     * Cores created from an older configset have no {@code daterange} field
     * type; add it before the first DATE_RANGE field is created. Solr rejects a
     * duplicate {@code add-field-type}, which is harmless when it already exists.
     *
     * @since 2026.2.9
     */
    private static void ensureDateRangeFieldTypeByCore(TurSEInstance turSEInstance,
            String coreName, TurSEFieldType turSEFieldType) {
        if (turSEFieldType != TurSEFieldType.DATE_RANGE) {
            return;
        }
        Map<String, Object> dateRangeFieldTypeDetails = new LinkedHashMap<>();
        dateRangeFieldTypeDetails.put("name", DATE_RANGE_FIELD_TYPE);
        dateRangeFieldTypeDetails.put("class", "solr.DateRangeField");
        executeSchemaAction(turSEInstance, coreName, "add-field-type", dateRangeFieldTypeDetails);
    }

    public static void deleteField(TurSEInstance turSEInstance,
            String coreName, String fieldName, TurSEFieldType turSEFieldType) {
        Map<String, Object> fieldDetails = Map.of("name", fieldName);

        executeSchemaAction(turSEInstance, coreName, TurSolrFieldAction.DELETE.getSolrAction(), fieldDetails);

        if (isDeleteCopyFieldByCore(turSEInstance, coreName, fieldName, turSEFieldType)) {
            deleteCopyFieldByCore(turSEInstance, coreName, fieldName);
        }
    }

    public static boolean isCreateCopyFieldByCore(TurSEInstance turSEInstance, String coreName,
            String fieldName, TurSEFieldType turSEFieldType) {
        return turSEFieldType.equals(TurSEFieldType.TEXT)
                && !fieldName.endsWith(STR_SUFFIX)
                && !existsField(turSEInstance, coreName, fieldName.concat(STR_SUFFIX));
    }

    public static boolean isDeleteCopyFieldByCore(TurSEInstance turSEInstance, String coreName,
            String fieldName, TurSEFieldType turSEFieldType) {
        return turSEFieldType.equals(TurSEFieldType.TEXT)
                && !fieldName.endsWith(STR_SUFFIX)
                && existsField(turSEInstance, coreName, fieldName.concat(STR_SUFFIX));
    }

    public static void deleteCopyFieldByCore(TurSEInstance turSEInstance,
            String coreName, String fieldName) {
        Map<String, Object> copyFieldDetails = createCopyFieldDetails(fieldName);
        executeSchemaAction(turSEInstance, coreName, TurSolrFieldAction.DELETE_COPY.getSolrAction(), copyFieldDetails);
    }

    public static void createCopyFieldByCore(TurSEInstance turSEInstance,
            String coreName, String fieldName,
            boolean multiValued) {
        String stringFieldName = fieldName.concat(STR_SUFFIX);
        addOrUpdateField(TurSolrFieldAction.ADD, turSEInstance, coreName, stringFieldName,
                TurSEFieldType.STRING, true, multiValued);

        Map<String, Object> copyFieldDetails = createCopyFieldDetails(fieldName);
        executeSchemaAction(turSEInstance, coreName, TurSolrFieldAction.ADD_COPY.getSolrAction(), copyFieldDetails);
    }

    private static Map<String, Object> createCopyFieldDetails(String fieldName) {
        List<String> destinations = List.of(fieldName.concat(STR_SUFFIX));
        return Map.of(
                "source", fieldName,
                "dest", destinations);
    }

    private static HttpRequest getHttpRequestSchemaApi(TurSEInstance turSEInstance, String coreName,
            String publisher) {
        return getHttpRequestBuilderJson()
                .uri(getSchemaUri(turSEInstance, coreName))
                .POST(BodyPublishers.ofString(publisher)).build();
    }

    @NotNull
    private static URI getSchemaUri(TurSEInstance turSEInstance, String coreName) {
        return URI.create(String.format(SCHEMA_API_URL,
                getSolrUrl(turSEInstance), coreName));
    }

    @NotNull
    public static String getSolrFieldType(TurSEFieldType turSEFieldType) {
        return switch (turSEFieldType) {
            case TEXT -> "text_general";
            case STRING -> "string";
            case INT -> "pint";
            case BOOL -> "boolean";
            case DATE -> "pdate";
            case LONG -> "plong";
            case ARRAY -> "strings";
            case FLOAT -> "pfloat";
            case DOUBLE -> "pdouble";
            case CURRENCY -> "currency";
            case DATE_RANGE -> DATE_RANGE_FIELD_TYPE;
        };
    }

    private static HttpRequest.Builder getHttpRequestBuilderJson() {
        return HttpRequest.newBuilder()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
    }

    private static HttpClient getHttpClient() {
        return getHttpClientBuilder().build();
    }

    private static HttpClient.Builder getHttpClientBuilder() {
        return HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL);
    }

    public static void createCore(String solrUrl, String coreName, String configSet) {
        Map<String, String> coreDetails = Map.of(
                "name", coreName,
                "instanceDir", coreName,
                "configSet", configSet);
        List<Map<String, String>> createList = List.of(coreDetails);
        Map<String, Object> root = Map.of("create", createList);
        String json = new ObjectMapper().writeValueAsString(root);

        HttpRequest request = getHttpRequestBuilderJson()
                .uri(URI.create(String.format("%s/api/cores", solrUrl)))
                .POST(BodyPublishers.ofString(json))
                .build();

        executeRequest(request, "Failed to create core: " + coreName);
    }

    public static void createCollection(String solrUrl, String coreName, InputStream inputStream, int shards) {
        try {
            uploadConfigSet(solrUrl, coreName, inputStream);
            createCollectionFromConfig(solrUrl, coreName, shards);
        } catch (IOException e) {
            log.error("Failed to create collection: {}", coreName, e);
        }
    }

    private static void uploadConfigSet(String solrUrl, String coreName, InputStream inputStream) throws IOException {
        HttpRequest configSetRequest = HttpRequest.newBuilder()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_OCTET_STREAM_VALUE)
                .uri(URI.create(String.format("%s/api/cluster/configs/%s", solrUrl, coreName)))
                .PUT(BodyPublishers.ofByteArray(inputStream.readAllBytes()))
                .build();

        executeRequest(configSetRequest, "Failed to upload config set: " + coreName);
    }

    private static void createCollectionFromConfig(String solrUrl, String coreName, int shards) {
        Map<String, Object> root = Map.of(
                "name", coreName,
                "config", coreName,
                "numShards", shards);
        String json = new ObjectMapper().writeValueAsString(root);

        HttpRequest request = getHttpRequestBuilderJson()
                .uri(URI.create(String.format("%s/api/collections", solrUrl)))
                .POST(BodyPublishers.ofString(json))
                .build();

        executeRequest(request, "Failed to create collection from config: " + coreName);
    }

    public static String getValueFromQuery(String q) {
        return TurCommonsUtils.getKeyValueFromColon(q).map(KeyValue::getValue).orElse(q);
    }

    public static TurSEResult createTurSEResultFromDocument(SolrDocument document) {
        Map<String, Object> fields = new java.util.HashMap<>();
        document.getFieldNames()
                .forEach(attribute -> fields.put(attribute, document.getFieldValue(attribute)));
        return TurSEResult.builder()
                .fields(fields)
                .build();
    }

    public static int firstRowPositionFromCurrentPage(TurSEParameters turSEParameters) {
        // Clamp to 0: a client-supplied page <= 0 would otherwise yield a negative Solr
        // 'start', which Solr rejects with "'start' parameter cannot be negative".
        return Math.max(0,
                (turSEParameters.getCurrentPage() * turSEParameters.getRows()) - turSEParameters.getRows());
    }

    public static int lastRowPositionFromCurrentPage(TurSEParameters turSEParameters) {
        return (turSEParameters.getCurrentPage() * turSEParameters.getRows());
    }

    public static List<TurSECoreInfo> listCores(TurSEInstance turSEInstance) {
        HttpRequest request = getHttpRequestBuilderJson()
                .uri(URI.create(String.format("%s/api/cores", getSolrUrl(turSEInstance))))
                .GET()
                .build();

        return executeRequest(request, "Failed to list cores")
                .filter(response -> response.statusCode() == 200)
                .map(HttpResponse::body)
                .map(body -> {
                    Configuration configuration = Configuration.builder().options(Option.DEFAULT_PATH_LEAF_TO_NULL)
                            .build();
                    DocumentContext jsonContext = JsonPath.parse(body, configuration);
                    Object statusObj = jsonContext.read("$.status");
                    if (statusObj instanceof Map<?, ?> statusMap) {
                        return statusMap.keySet().stream()
                                .map(Object::toString)
                                .sorted()
                                .map(name -> {
                                    Number numDocsRaw = jsonContext.read("$.status." + name + ".index.numDocs");
                                    long numDocs = numDocsRaw != null ? numDocsRaw.longValue() : 0L;
                                    return new TurSECoreInfo(name, numDocs, Collections.emptyList());
                                })
                                .toList();
                    }
                    return Collections.<TurSECoreInfo>emptyList();
                })
                .orElse(Collections.emptyList());
    }

    public static List<TurSECoreInfo> listCollections(TurSEInstance turSEInstance) {
        HttpRequest request = getHttpRequestBuilderJson()
                .uri(URI.create(String.format("%s/api/collections", getSolrUrl(turSEInstance))))
                .GET()
                .build();

        String solrUrl = getSolrUrl(turSEInstance);
        return executeRequest(request, "Failed to list collections")
                .filter(response -> response.statusCode() == 200)
                .map(HttpResponse::body)
                .map(body -> {
                    Configuration configuration = Configuration.builder().options(Option.DEFAULT_PATH_LEAF_TO_NULL)
                            .build();
                    DocumentContext jsonContext = JsonPath.parse(body, configuration);
                    Object collectionsObj = jsonContext.read("$.collections");
                    if (collectionsObj instanceof List<?> collectionsList) {
                        return collectionsList.stream()
                                .map(Object::toString)
                                .sorted()
                                .map(name -> new TurSECoreInfo(name,
                                        getCollectionDocCount(solrUrl, name),
                                        Collections.emptyList()))
                                .toList();
                    }
                    return Collections.<TurSECoreInfo>emptyList();
                })
                .orElse(Collections.emptyList());
    }

    private static long getCollectionDocCount(String solrUrl, String collectionName) {
        HttpRequest request = getHttpRequestBuilderJson()
                .uri(URI.create(String.format("%s/solr/%s/select?q=*:*&rows=0",
                        solrUrl, collectionName)))
                .GET()
                .build();
        return executeRequest(request, "Failed to get doc count for collection: " + collectionName)
                .filter(response -> response.statusCode() == 200)
                .map(HttpResponse::body)
                .map(body -> {
                    Configuration configuration = Configuration.builder()
                            .options(Option.DEFAULT_PATH_LEAF_TO_NULL).build();
                    DocumentContext jsonContext = JsonPath.parse(body, configuration);
                    Number numFound = jsonContext.read("$.response.numFound");
                    return numFound != null ? numFound.longValue() : 0L;
                })
                .orElse(0L);
    }

    public static void deleteCollection(String solrUrl, String name) {
        HttpRequest request = getHttpRequestBuilderJson()
                .uri(URI.create(String.format("%s/api/collections/%s", solrUrl, name)))
                .DELETE()
                .build();
        executeRequest(request, "Failed to delete collection: " + name);
    }

    public static boolean collectionExists(TurSEInstance turSEInstance, String collection) {
        HttpRequest request = getHttpRequestBuilderJson()
                .uri(URI.create(String.format("%s/api/collections/%s",
                        getSolrUrl(turSEInstance), collection)))
                .GET()
                .build();

        return executeRequest(request, "Failed to check collection existence: " + collection)
                .map(response -> response.statusCode() == 200)
                .orElse(false);
    }

    public static boolean coreExists(TurSEInstance turSEInstance, String core) {
        HttpRequest request = getHttpRequestBuilderJson()
                .uri(URI.create(String.format("%s/api/cores/%s",
                        getSolrUrl(turSEInstance), core)))
                .GET()
                .build();

        return executeRequest(request, "Failed to check core existence: " + core)
                .filter(response -> response.statusCode() == 200)
                .map(HttpResponse::body)
                .map(body -> parseCoreStatus(body, core))
                .orElse(false);
    }

    private static boolean parseCoreStatus(String body, String core) {
        Configuration configuration = Configuration.builder().options(Option.DEFAULT_PATH_LEAF_TO_NULL).build();
        DocumentContext jsonContext = JsonPath.parse(body, configuration);
        return jsonContext.read("$.status." + core + ".name") != null;
    }

    private static void executeSchemaAction(TurSEInstance turSEInstance, String coreName,
            String action, Map<String, Object> details) {
        Map<String, Object> root = Map.of(action, details);
        String json = new ObjectMapper().writeValueAsString(root);
        HttpRequest request = getHttpRequestSchemaApi(turSEInstance, coreName, json);
        executeRequest(request, "Failed to execute schema action: " + action);
    }

    private static Optional<HttpResponse<String>> executeRequest(HttpRequest request, String errorMessage) {
        try (HttpClient client = getHttpClient()) {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return Optional.of(response);
        } catch (IOException e) {
            log.error("{}: {}", errorMessage, e.getMessage(), e);
            return Optional.empty();
        } catch (InterruptedException e) {
            log.error("{}: {}", errorMessage, e.getMessage(), e);
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }
}
