package com.viglet.turing.sn.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.viglet.turing.client.sn.job.TurSNJobAction;
import com.viglet.turing.client.sn.job.TurSNJobItem;
import com.viglet.turing.client.sn.job.TurSNJobItems;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.sn.api.TurSNSiteEmbeddings;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.tenant.TurJmsTenantPropagation;

/**
 * T1416 — the RAG side of an import, applied in the order it was sent.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNEmbeddingQueueTest {

    private TurSNSiteEmbeddings siteEmbeddings;
    private TurSNSiteRepository siteRepository;
    private TurSNEmbeddingQueue queue;
    private final TurSNSite site = new TurSNSite();

    @BeforeEach
    void setUp() {
        siteEmbeddings = mock(TurSNSiteEmbeddings.class);
        siteRepository = mock(TurSNSiteRepository.class);
        site.setName("site1");
        when(siteRepository.findByNameIgnoreCase("site1")).thenReturn(Optional.of(site));
        queue = new TurSNEmbeddingQueue(siteEmbeddings, siteRepository,
                mock(TurJmsTenantPropagation.class), null, mock(com.viglet.turing.sn.TurSNPendingDocuments.class));
    }

    private static TurSNJobItem item(TurSNJobAction action, String key, String value) {
        TurSNJobItem item = new TurSNJobItem();
        item.setTurSNJobAction(action);
        item.setSiteNames(List.of("site1"));
        item.setLocale(Locale.US);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put(key, value);
        item.setAttributes(attributes);
        return item;
    }

    private static TurSNJobItems batch(TurSNJobItem... items) {
        TurSNJobItems batch = new TurSNJobItems();
        for (TurSNJobItem item : items) {
            batch.add(item);
        }
        return batch;
    }

    @Test
    void aBatchThatFailsStillComesOffTheSitesPendingCount() {
        // T1436 - the count follows what is left to do, not what succeeded.
        TurJmsTenantPropagation tenants = mock(TurJmsTenantPropagation.class);
        org.mockito.Mockito.doAnswer(call -> {
            call.<Runnable>getArgument(1).run();
            return null;
        }).when(tenants).runForHeader(org.mockito.ArgumentMatchers.isNull(), any(Runnable.class));
        TurSNEmbeddingQueue self = mock(TurSNEmbeddingQueue.class);
        com.viglet.turing.sn.TurSNPendingDocuments pending = mock(com.viglet.turing.sn.TurSNPendingDocuments.class);
        TurSNEmbeddingQueue failing = new TurSNEmbeddingQueue(siteEmbeddings, siteRepository, tenants, self, pending);
        TurSNJobItems batch = batch(item(TurSNJobAction.CREATE, TurSNFieldName.ID, "a"));
        org.mockito.Mockito.doThrow(new IllegalStateException("store down")).when(self).process(batch);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> failing.receive(batch, null));

        verify(pending).finished(com.viglet.turing.sn.TurSNConstants.EMBEDDING_QUEUE, batch);
    }

    @Test
    void consecutiveCreatesAreEmbeddedInOneCall() {
        List<Integer> sizes = new ArrayList<>();
        when(siteEmbeddings.addDocuments(any())).thenAnswer(call -> {
            sizes.add(((TurSNJobItems) call.getArgument(0)).size());
            return 0;
        });

        queue.process(batch(item(TurSNJobAction.CREATE, TurSNFieldName.ID, "1"),
                item(TurSNJobAction.CREATE, TurSNFieldName.ID, "2")));

        assertThat(sizes).containsExactly(2);
    }

    @Test
    void aDeleteBetweenCreatesKeepsTheOrderTheBatchWasSentIn() {
        List<Integer> sizes = new ArrayList<>();
        when(siteEmbeddings.addDocuments(any())).thenAnswer(call -> {
            sizes.add(((TurSNJobItems) call.getArgument(0)).size());
            return 0;
        });

        queue.process(batch(item(TurSNJobAction.CREATE, TurSNFieldName.ID, "1"),
                item(TurSNJobAction.DELETE, TurSNFieldName.ID, "1"),
                item(TurSNJobAction.CREATE, TurSNFieldName.ID, "2")));

        InOrder order = inOrder(siteEmbeddings);
        order.verify(siteEmbeddings).addDocuments(any());
        order.verify(siteEmbeddings).removeDocument(site, Locale.US, "1");
        order.verify(siteEmbeddings).addDocuments(any());
        assertThat(sizes).containsExactly(1, 1);
    }

    @Test
    void aCreateThenADeleteInConsecutiveBatchesLeavesTheChunksRemoved() {
        queue.process(batch(item(TurSNJobAction.CREATE, TurSNFieldName.ID, "1")));
        queue.process(batch(item(TurSNJobAction.DELETE, TurSNFieldName.ID, "1")));

        InOrder order = inOrder(siteEmbeddings);
        order.verify(siteEmbeddings).addDocuments(any());
        order.verify(siteEmbeddings).removeDocument(site, Locale.US, "1");
    }

    @Test
    void aDeleteByTypeRemovesByType() {
        queue.process(batch(item(TurSNJobAction.DELETE, TurSNFieldName.TYPE, "news")));

        verify(siteEmbeddings).removeDocuments(site, Locale.US, Map.of(TurSNFieldName.TYPE, "news"));
        verify(siteEmbeddings, never()).addDocuments(any());
    }

    @Test
    void aDeleteByFieldsRemovesEveryDocumentHoldingThem() {
        queue.process(batch(item(TurSNJobAction.DELETE, "site_key", "a.example.org")));

        verify(siteEmbeddings).removeDocuments(site, Locale.US, Map.of("site_key", "a.example.org"));
    }

    @Test
    void anEmbeddingFailureIsLoggedAndTheNextItemStillRuns() {
        when(siteEmbeddings.addDocuments(any())).thenThrow(new IllegalStateException("embedder down"));

        queue.process(batch(item(TurSNJobAction.CREATE, TurSNFieldName.ID, "1"),
                item(TurSNJobAction.DELETE, TurSNFieldName.ID, "2")));

        verify(siteEmbeddings).removeDocument(site, Locale.US, "2");
    }

    @Test
    void commitsAndEmptyBatchesWriteNothing() {
        queue.process(null);
        queue.process(batch(item(TurSNJobAction.COMMIT, "x", "y")));

        verify(siteEmbeddings, never()).addDocuments(any());
        verify(siteEmbeddings, never()).removeDocuments(any(), any(), any());
    }
}
