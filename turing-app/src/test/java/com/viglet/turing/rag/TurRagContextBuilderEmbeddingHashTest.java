package com.viglet.turing.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;

import com.viglet.turing.llm.persistence.model.embedding.TurEmbeddingModel;
import com.viglet.turing.llm.persistence.model.store.TurStoreInstance;
import com.viglet.turing.llm.provider.store.TurGenAiStoreProvider;
import com.viglet.turing.llm.provider.store.TurStoreChunkPage;

/**
 * T1468 — a document sent again unchanged is not embedded again; a change to its
 * text, its metadata or the embedding model is.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurRagContextBuilderEmbeddingHashTest {

    private static final String SOURCE_ID = "source_id";

    /** The chunks the fake store holds, by source id. */
    private final Map<String, List<Document>> stored = new HashMap<>();
    /** One entry per document embedded, by source id. */
    private final List<String> embedded = new ArrayList<>();

    private TurRagContextBuilder builder;
    private VectorStore vectorStore;
    private TurGenAiStoreProvider storeProvider;

    @BeforeEach
    void setUp() {
        builder = new TurRagContextBuilder(null, null, null, null, null, null, null, null, null);
        vectorStore = mock(VectorStore.class);
        doAnswer(invocation -> {
            List<Document> documents = invocation.getArgument(0);
            String sourceId = String.valueOf(documents.getFirst().getMetadata().get(SOURCE_ID));
            stored.computeIfAbsent(sourceId, k -> new ArrayList<>()).addAll(documents);
            embedded.add(sourceId);
            return null;
        }).when(vectorStore).add(anyList());
        storeProvider = new FakeStore();
    }

    @Test
    void theSameBatchTwiceIsEmbeddedOnce() {
        var infra = infra("model-a");

        indexAll(infra, Map.of("a", "text a", "b", "text b"), "/a");
        indexAll(infra, Map.of("a", "text a", "b", "text b"), "/a");

        assertThat(embedded).containsExactlyInAnyOrder("a", "b");
        assertThat(stored.get("a")).hasSize(1);
        assertThat(stored.get("a").getFirst().getMetadata())
                .containsKey(TurRagContextBuilder.EMBEDDING_HASH);
    }

    @Test
    void aChangedTextIsEmbeddedAgain() {
        var infra = infra("model-a");

        indexAll(infra, Map.of("a", "text a", "b", "text b"), "/a");
        embedded.clear();
        indexAll(infra, Map.of("a", "text a", "b", "text b, edited"), "/a");

        assertThat(embedded).containsExactly("b");
        assertThat(stored.get("b")).hasSize(1);
        assertThat(stored.get("b").getFirst().getText()).isEqualTo("text b, edited");
    }

    @Test
    void aChangedMetadataValueIsEmbeddedAgain() {
        var infra = infra("model-a");

        indexAll(infra, Map.of("a", "text a"), "/a");
        embedded.clear();
        indexAll(infra, Map.of("a", "text a"), "/moved");

        assertThat(embedded).containsExactly("a");
        assertThat(stored.get("a").getFirst().getMetadata()).containsEntry("url", "/moved");
    }

    @Test
    void anotherEmbeddingModelEmbedsEverythingAgain() {
        indexAll(infra("model-a"), Map.of("a", "text a", "b", "text b"), "/a");
        embedded.clear();
        indexAll(infra("model-b"), Map.of("a", "text a", "b", "text b"), "/a");

        assertThat(embedded).containsExactlyInAnyOrder("a", "b");
    }

    @Test
    void anEmptiedStoreEmbedsAgain() {
        var infra = infra("model-a");

        indexAll(infra, Map.of("a", "text a"), "/a");
        stored.clear();
        embedded.clear();
        indexAll(infra, Map.of("a", "text a"), "/a");

        assertThat(embedded).containsExactly("a");
    }

    @Test
    void aStoreThatCannotListChunksEmbedsEveryTime() {
        storeProvider = new FakeStore() {
            @Override
            public TurStoreChunkPage listChunks(TurStoreInstance instance, String credential,
                    String collectionName, int page, int pageSize, Map<String, List<String>> filters) {
                throw new UnsupportedOperationException("no listing");
            }
        };
        var infra = infra("model-a");

        indexAll(infra, Map.of("a", "text a"), "/a");
        indexAll(infra, Map.of("a", "text a"), "/a");

        assertThat(embedded).containsExactly("a", "a");
        assertThat(stored.get("a")).hasSize(1);
    }

    @Test
    void anUnknownModelEmbedsEveryTime() {
        var infra = new TurRagContextBuilder.RagInfrastructure(vectorStore, mock(EmbeddingModel.class),
                storeProvider, new TurStoreInstance(), "cred", "coll");

        indexAll(infra, Map.of("a", "text a"), "/a");
        indexAll(infra, Map.of("a", "text a"), "/a");

        assertThat(embedded).containsExactly("a", "a");
    }

    @Test
    void theContextualPathSkipsAnUnchangedDocumentToo() {
        EmbeddingModel contextualModel = mock(EmbeddingModel.class, org.mockito.Mockito.withSettings()
                .extraInterfaces(com.viglet.turing.llm.provider.llm.TurContextualEmbeddingModel.class));
        var asContextual = (com.viglet.turing.llm.provider.llm.TurContextualEmbeddingModel) contextualModel;
        org.mockito.Mockito.when(asContextual.supportsContextualChunks()).thenReturn(true);
        org.mockito.Mockito.when(asContextual.embedDocumentChunks(anyList()))
                .thenReturn(List.of(new float[] { 0.1f }));
        var infra = new TurRagContextBuilder.RagInfrastructure(vectorStore, contextualModel,
                storeProvider, new TurStoreInstance(), "cred", "coll", "voyage");
        Map<String, Object> metadata = Map.of("objectName", "doc.pdf");
        List<Document> chunks = List.of(Document.builder().text("one").metadata(metadata).build());

        assertThat(builder.reindexByMetadataContextual(infra, chunks, "objectName", "doc.pdf")).isTrue();
        assertThat(builder.reindexByMetadataContextual(infra, chunks, "objectName", "doc.pdf")).isTrue();

        org.mockito.Mockito.verify(asContextual, org.mockito.Mockito.times(1)).embedDocumentChunks(anyList());
    }

    @Test
    void theModelKeyFollowsTheModelReference() {
        TurEmbeddingModel model = new TurEmbeddingModel();
        model.setId("emb-1");
        model.setModelReference("bge-m3");
        String before = TurRagContextBuilder.embeddingModelKey(model);
        model.setModelReference("bge-large");

        assertThat(TurRagContextBuilder.embeddingModelKey(model)).isNotEqualTo(before);
        assertThat(TurRagContextBuilder.embeddingModelKey(null)).isNull();
    }

    private TurRagContextBuilder.RagInfrastructure infra(String modelKey) {
        return new TurRagContextBuilder.RagInfrastructure(vectorStore, mock(EmbeddingModel.class),
                storeProvider, new TurStoreInstance(), "cred", "coll", modelKey);
    }

    private void indexAll(TurRagContextBuilder.RagInfrastructure infra, Map<String, String> texts, String url) {
        texts.forEach((sourceId, text) -> {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put(SOURCE_ID, sourceId);
            metadata.put("url", url);
            builder.reindexByMetadata(infra,
                    List.of(Document.builder().id(sourceId + "_0").text(text).metadata(metadata).build()),
                    SOURCE_ID, sourceId);
        });
    }

    /** A store that answers by source id, as the Lucene, Chroma, PGVector and Milvus providers do. */
    private class FakeStore implements TurGenAiStoreProvider {

        @Override
        public String getPluginType() {
            return "fake";
        }

        @Override
        public VectorStore createVectorStore(TurStoreInstance instance, EmbeddingModel model, String credential) {
            return vectorStore;
        }

        @Override
        public void deleteByMetadata(TurStoreInstance instance, String credential, String collectionName,
                String metadataKey, String metadataValue) {
            stored.remove(metadataValue);
        }

        @Override
        public com.viglet.turing.llm.provider.store.TurStoreImportResult importChunks(TurStoreInstance instance,
                String credential, String collectionName,
                Iterable<com.viglet.turing.llm.provider.store.TurStoreExportRecord> records, EmbeddingModel model) {
            for (var r : records) {
                String key = String.valueOf(r.metadata().get("objectName"));
                stored.computeIfAbsent(key, k -> new ArrayList<>())
                        .add(Document.builder().id(r.id()).text(r.content()).metadata(r.metadata()).build());
            }
            return null;
        }

        @Override
        public TurStoreChunkPage listChunks(TurStoreInstance instance, String credential,
                String collectionName, int page, int pageSize, Map<String, List<String>> filters) {
            List<Document> chunks = stored.getOrDefault(
                    filters.values().iterator().next().getFirst(), List.of());
            return new TurStoreChunkPage(chunks.stream().limit(pageSize)
                    .map(d -> new TurStoreChunkPage.Chunk(d.getId(), d.getText(), d.getMetadata()))
                    .toList(), chunks.size());
        }
    }
}
