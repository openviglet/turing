package com.viglet.turing.sn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import com.hazelcast.core.HazelcastInstance;
import com.viglet.turing.client.sn.job.TurSNJobItem;
import com.viglet.turing.client.sn.job.TurSNJobItems;
import com.viglet.turing.tenant.TurTenantContext;

/**
 * T1436 — each site counts its own documents on the two queues; a finish takes
 * them off, and an empty queue resets what a lost batch left behind.
 */
class TurSNPendingDocumentsTest {

    private static final String INDEXING = TurSNConstants.INDEXING_QUEUE;
    private static final String EMBEDDING = TurSNConstants.EMBEDDING_QUEUE;

    private TurTenantContext tenantContext;
    private TurSNPendingDocuments pending;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ObjectProvider<HazelcastInstance> noHazelcast = mock(ObjectProvider.class);
        tenantContext = mock(TurTenantContext.class);
        pending = new TurSNPendingDocuments(noHazelcast, tenantContext);
    }

    private static TurSNJobItems batch(String... siteNames) {
        TurSNJobItems items = new TurSNJobItems();
        for (String siteName : siteNames) {
            TurSNJobItem item = new TurSNJobItem();
            item.setSiteNames(List.of(siteName));
            items.add(item);
        }
        return items;
    }

    @Test
    void twoSitesImportingAtOnceEachSeeTheirOwnDocuments() {
        pending.added(INDEXING, batch("Handbook", "Handbook", "Catalog"));
        pending.added(INDEXING, batch("catalog"));

        assertThat(pending.pending(INDEXING, "handbook", false)).isEqualTo(2);
        assertThat(pending.pending(INDEXING, "Catalog", false)).isEqualTo(2);
        assertThat(pending.pending(EMBEDDING, "Handbook", false)).isZero();
    }

    @Test
    void aFinishedBatchComesOffItsSite() {
        TurSNJobItems first = batch("Handbook", "Handbook");
        pending.added(EMBEDDING, first);
        pending.added(EMBEDDING, batch("Handbook"));

        pending.finished(EMBEDDING, first);

        assertThat(pending.pending(EMBEDDING, "Handbook", false)).isEqualTo(1);
    }

    @Test
    void anEmptyQueueResetsWhatALostBatchLeft() {
        pending.added(EMBEDDING, batch("Handbook", "Handbook"));

        assertThat(pending.pending(EMBEDDING, "Handbook", true)).isZero();
        // The batch the reset forgot finishes later: nothing goes below zero.
        pending.finished(EMBEDDING, batch("Handbook", "Handbook"));
        pending.added(EMBEDDING, batch("Handbook"));
        assertThat(pending.pending(EMBEDDING, "Handbook", false)).isEqualTo(1);
    }

    @Test
    void aSiteNameInTwoTenantsCountsApart() {
        when(tenantContext.resolveCurrentTenant()).thenReturn("acme");
        pending.added(INDEXING, batch("Handbook"));
        when(tenantContext.resolveCurrentTenant()).thenReturn("globex");

        assertThat(pending.pending(INDEXING, "Handbook", false)).isZero();
    }

    @Test
    void aDocumentNamingTwoSitesCountsOnEach() {
        TurSNJobItem item = new TurSNJobItem();
        item.setSiteNames(List.of("Handbook", "Catalog", "Handbook"));
        TurSNJobItems items = new TurSNJobItems();
        items.add(item);
        items.add(null);

        assertThat(TurSNPendingDocuments.bySite(items)).containsEntry("handbook", 1L).containsEntry("catalog", 1L);
        assertThat(TurSNPendingDocuments.bySite(null)).isEmpty();
    }
}
