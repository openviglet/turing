package com.viglet.turing.llm.provider.store.lucene;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;

import com.viglet.turing.llm.provider.TurProviderOptionsParser;
import com.viglet.turing.llm.provider.store.TurStoreChunkPage;
import com.viglet.turing.llm.provider.store.TurStoreCollectionInfo;
import com.viglet.turing.llm.persistence.model.store.TurStoreInstance;
import com.viglet.turing.tenant.TurTenantContext;

/**
 * Unit coverage for {@link TurLuceneStoreProvider} (the embedded Lucene KNN
 * vector store): collection lifecycle, vector-store creation + indexing, chunk
 * listing, metadata delete, system info — all against an embedded index in a
 * temp dir with a mocked {@link EmbeddingModel}. No external services.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.1
 */
class TurLuceneStoreProviderTest {

    @TempDir
    Path tempDir;

    private TurLuceneStoreProvider provider;
    private TurStoreInstance instance;

    @BeforeEach
    void setUp() {
        TurTenantContext tenantContext = mock(TurTenantContext.class);
        lenient().when(tenantContext.isTenancyEnabled()).thenReturn(false);
        provider = new TurLuceneStoreProvider(new TurProviderOptionsParser(), tenantContext);

        instance = new TurStoreInstance();
        instance.setId("store-1");
        instance.setTitle("Lucene Test");
        instance.setUrl(tempDir.toString());
        instance.setCollectionName("docs");
        instance.setProviderOptionsJson("{}");
    }

    @AfterEach
    void tearDown() {
        provider.shutdown();
    }

    private EmbeddingModel embeddingModel() {
        EmbeddingModel model = mock(EmbeddingModel.class);
        lenient().when(model.embed(any(Document.class)))
                .thenAnswer(inv -> vectorFor(((Document) inv.getArgument(0)).getText()));
        lenient().when(model.embed(anyString()))
                .thenAnswer(inv -> vectorFor(inv.getArgument(0)));
        return model;
    }

    private static float[] vectorFor(String text) {
        float[] v = new float[8];
        int h = text == null ? 0 : text.hashCode();
        for (int i = 0; i < v.length; i++) {
            v[i] = ((h >> i) & 1) == 1 ? 1f : 0.1f;
        }
        return v;
    }

    private void indexSampleDocs(VectorStore store) {
        store.add(List.of(
                new Document("a", "alpha refund policy", Map.of("type", "faq")),
                new Document("b", "beta shipping details", Map.of("type", "guide"))));
    }

    /** T1468 — against the real store, a document sent again unchanged is not embedded again. */
    @Test
    void anUnchangedDocumentIsNotEmbeddedTwice() {
        EmbeddingModel model = embeddingModel();
        VectorStore store = provider.createVectorStore(instance, model, null);
        var infra = new com.viglet.turing.rag.TurRagContextBuilder.RagInfrastructure(
                store, model, provider, instance, null, "docs", "emb-1|bge-m3");
        var builder = new com.viglet.turing.rag.TurRagContextBuilder(
                null, null, null, null, null, null, null, null, null);
        java.util.function.Supplier<List<Document>> chunks = () -> List.of(
                new Document("s1_0", "alpha refund policy", Map.of("source_id", "s1", "url", "/a")),
                new Document("s1_1", "alpha refund window", Map.of("source_id", "s1", "url", "/a")));

        builder.reindexByMetadata(infra, chunks.get(), "source_id", "s1");
        int afterFirst = org.mockito.Mockito.mockingDetails(model).getInvocations().size();
        builder.reindexByMetadata(infra, chunks.get(), "source_id", "s1");

        assertThat(org.mockito.Mockito.mockingDetails(model).getInvocations()).hasSize(afterFirst);
        assertThat(provider.listChunks(instance, null, "docs", 0, 10, Map.of()).total()).isEqualTo(2);

        builder.reindexByMetadata(infra, List.of(
                new Document("s1_0", "alpha refund policy, edited", Map.of("source_id", "s1", "url", "/a"))),
                "source_id", "s1");
        assertThat(org.mockito.Mockito.mockingDetails(model).getInvocations()).hasSizeGreaterThan(afterFirst);
        assertThat(provider.listChunks(instance, null, "docs", 0, 10, Map.of()).chunks())
                .extracting(TurStoreChunkPage.Chunk::content)
                .containsExactly("alpha refund policy, edited");
    }

    @Test
    void pluginTypeIsLucene() {
        assertThat(provider.getPluginType()).isEqualTo("lucene");
    }

    /** T1452 — the scheduled pass commits what the store wrote, so the files on disk hold it. */
    @Test
    void theScheduledPassCommitsPendingWritesToDisk() throws java.io.IOException {
        VectorStore store = provider.createVectorStore(instance, embeddingModel(), null);
        indexSampleDocs(store);
        Path collection = tempDir.resolve("docs");

        try (var before = org.apache.lucene.store.FSDirectory.open(collection);
                var committed = org.apache.lucene.index.DirectoryReader.open(before)) {
            assertThat(committed.numDocs()).isZero();
        }
        provider.commitPendingWrites();
        try (var after = org.apache.lucene.store.FSDirectory.open(collection);
                var committed = org.apache.lucene.index.DirectoryReader.open(after)) {
            assertThat(committed.numDocs()).isEqualTo(2);
        }
    }

    @Test
    void createAndListCollections() {
        provider.createCollection(instance, null, "docs");
        List<TurStoreCollectionInfo> collections = provider.listCollections(instance, null);
        assertThat(collections).extracting(TurStoreCollectionInfo::name).contains("docs");
    }

    @Test
    void createVectorStoreIndexesAndListsChunks() {
        VectorStore store = provider.createVectorStore(instance, embeddingModel(), null);
        indexSampleDocs(store);

        TurStoreChunkPage page = provider.listChunks(instance, null, "docs", 0, 10, Map.of());
        assertThat(page.total()).isEqualTo(2);
        assertThat(page.chunks()).hasSize(2);

        Map<String, String> info = provider.getSystemInfo(instance, null);
        assertThat(info).isNotEmpty();
    }

    @Test
    void deleteByMetadataRemovesMatchingChunks() {
        VectorStore store = provider.createVectorStore(instance, embeddingModel(), null);
        indexSampleDocs(store);

        provider.deleteByMetadata(instance, null, "docs", "type", "faq");

        TurStoreChunkPage page = provider.listChunks(instance, null, "docs", 0, 10, Map.of());
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.chunks()).first()
                .satisfies(c -> assertThat(c.content()).contains("beta"));
    }

    /** T1158 — a delete by several fields removes only the chunks holding all of them. */
    @Test
    void deleteByEveryFieldRemovesOnlyTheChunksMatchingAll() {
        VectorStore store = provider.createVectorStore(instance, embeddingModel(), null);
        store.add(List.of(
                new Document("a", "alpha refund policy", Map.of("type", "faq", "site_key", "a.example.org")),
                new Document("b", "beta refund policy", Map.of("type", "faq", "site_key", "b.example.org")),
                new Document("c", "gamma shipping", Map.of("type", "guide", "site_key", "a.example.org"))));

        assertThat(provider.deleteByMetadata(instance, null, "docs",
                Map.of("type", "faq", "site_key", "a.example.org"))).isTrue();

        assertThat(provider.listChunks(instance, null, "docs", 0, 10, Map.of()).chunks())
                .extracting(c -> c.content())
                .containsExactlyInAnyOrder("beta refund policy", "gamma shipping");
    }

    @Test
    void deleteByEveryFieldRefusesABlankEntry() {
        VectorStore store = provider.createVectorStore(instance, embeddingModel(), null);
        indexSampleDocs(store);

        assertThat(provider.deleteByMetadata(instance, null, "docs", Map.of("type", " "))).isFalse();
        assertThat(provider.listChunks(instance, null, "docs", 0, 10, Map.of()).total()).isEqualTo(2);
    }

    @Test
    void clearCollectionEmptiesIt() {
        VectorStore store = provider.createVectorStore(instance, embeddingModel(), null);
        indexSampleDocs(store);

        provider.clearCollection(instance, null, "docs");

        assertThat(provider.listChunks(instance, null, "docs", 0, 10, Map.of()).total()).isZero();
    }

    @Test
    void deleteCollectionRemovesItFromListing() {
        provider.createCollection(instance, null, "docs");
        provider.deleteCollection(instance, null, "docs");
        assertThat(provider.listCollections(instance, null))
                .extracting(TurStoreCollectionInfo::name).doesNotContain("docs");
    }
}
