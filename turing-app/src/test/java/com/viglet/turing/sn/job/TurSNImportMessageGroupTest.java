package com.viglet.turing.sn.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jms.core.JmsMessagingTemplate;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.listener.DefaultMessageListenerContainer;
import org.springframework.jms.support.converter.SimpleMessageConverter;

import com.viglet.turing.client.sn.job.TurSNJobAction;
import com.viglet.turing.client.sn.job.TurSNJobItem;
import com.viglet.turing.client.sn.job.TurSNJobItems;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.sn.TurSNConstants;
import com.viglet.turing.sn.api.TurSNSiteAgents;
import com.viglet.turing.sn.domain.TurSNSiteRepositoryPort;
import com.viglet.turing.tenant.TurJmsTenantPropagation;

import jakarta.jms.Message;

/**
 * T1418 — against a real embedded Artemis broker: with four consumers on the
 * indexing queue, the batches of one site still arrive in the order they were sent,
 * so a CREATE followed by a DELETE of one document is never applied the other way.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNImportMessageGroupTest {

    /**
     * One more site than consumers: the broker deals messages round-robin, so as many
     * interleaved sites as consumers would land one site per consumer by accident.
     */
    private static final int SITES = 5;
    private static final int BATCHES_PER_SITE = 12;

    private EmbeddedActiveMQ broker;
    private ActiveMQConnectionFactory connectionFactory;
    private DefaultMessageListenerContainer container;

    @BeforeEach
    void startBroker() throws Exception {
        ConfigurationImpl configuration = new ConfigurationImpl();
        configuration.setPersistenceEnabled(false);
        configuration.setSecurityEnabled(false);
        configuration.setJMXManagementEnabled(false);
        configuration.addAcceptorConfiguration("in-vm", "vm://1418");
        broker = new EmbeddedActiveMQ();
        broker.setConfiguration(configuration);
        broker.start();
        connectionFactory = new ActiveMQConnectionFactory("vm://1418");
        // No prefetch: one consumer buffering the whole queue would serialise it by itself.
        connectionFactory.setConsumerWindowSize(0);
    }

    @AfterEach
    void stopBroker() throws Exception {
        if (container != null) {
            container.shutdown();
        }
        connectionFactory.close();
        broker.stop();
    }

    private static TurSNJobItems batch(String site, TurSNJobAction action, int seq) {
        TurSNJobItem item = new TurSNJobItem();
        item.setTurSNJobAction(action);
        item.setSiteNames(List.of(site));
        item.setLocale(Locale.US);
        item.setAttributes(new java.util.HashMap<>(Map.of(TurSNFieldName.ID, site + "-" + seq)));
        TurSNJobItems batch = new TurSNJobItems();
        batch.add(item);
        return batch;
    }

    @Test
    void eachSitesBatchesArriveInTheOrderSentUnderFourConsumers() throws Exception {
        Map<String, List<String>> received = new ConcurrentHashMap<>();
        java.util.Set<String> consumers = ConcurrentHashMap.newKeySet();
        CountDownLatch done = new CountDownLatch(SITES * BATCHES_PER_SITE);
        SimpleMessageConverter converter = new SimpleMessageConverter();

        container = new DefaultMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.setDestinationName(TurSNConstants.INDEXING_QUEUE);
        container.setConcurrency("4-4");
        container.setMessageListener((jakarta.jms.MessageListener) (Message message) -> {
            try {
                TurSNJobItems items = (TurSNJobItems) converter.fromMessage(message);
                consumers.add(Thread.currentThread().getName());
                // An uneven consumer is what lets an ungrouped batch overtake the one before it.
                Thread.sleep(ThreadLocalRandom.current().nextInt(0, 30));
                for (TurSNJobItem item : items) {
                    String site = item.getSiteNames().getFirst();
                    received.computeIfAbsent(site, key -> Collections.synchronizedList(new ArrayList<>()))
                            .add(item.getTurSNJobAction() + ":" + item.getId());
                }
            } catch (Exception e) {
                throw new IllegalStateException(e);
            } finally {
                done.countDown();
            }
        });
        container.afterPropertiesSet();

        TurSNSiteRepositoryPort sites = mock(TurSNSiteRepositoryPort.class);
        when(sites.findByNameIgnoreCase(org.mockito.ArgumentMatchers.anyString())).thenReturn(Optional.empty());
        TurJmsTenantPropagation tenants = mock(TurJmsTenantPropagation.class);
        when(tenants.headers()).thenReturn(Map.of());
        TurSNImportService service = new TurSNImportService(new JmsMessagingTemplate(new JmsTemplate(connectionFactory)),
                sites, tenants, mock(TurSNSiteAgents.class), mock(com.viglet.turing.sn.TurSNPendingDocuments.class));

        // Interleave the sites, each one a CREATE then a DELETE of the same document, in turn.
        List<String> expected = new ArrayList<>();
        for (int seq = 0; seq < BATCHES_PER_SITE; seq++) {
            TurSNJobAction action = seq % 2 == 0 ? TurSNJobAction.CREATE : TurSNJobAction.DELETE;
            int doc = seq / 2;
            expected.add(action + ":%s-" + doc);
            for (int s = 0; s < SITES; s++) {
                service.send(batch("site" + s, action, doc));
            }
        }

        // The whole reindex is queued before any consumer runs, as a backlog would be.
        container.start();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        // The order below proves nothing unless the batches really were spread out.
        assertThat(consumers).hasSizeGreaterThan(1);
        for (int s = 0; s < SITES; s++) {
            String site = "site" + s;
            List<String> sitesExpected = expected.stream().map(e -> String.format(e, site)).toList();
            assertThat(received.get(site)).as(site).containsExactlyElementsOf(sitesExpected);
        }
    }

    @Test
    void aBatchIsGroupedByItsSitesAndOneWithoutSitesIsNot() {
        TurSNJobItems two = batch("Site-B", TurSNJobAction.CREATE, 1);
        TurSNJobItem other = new TurSNJobItem();
        other.setSiteNames(List.of("site-a", "SITE-B"));
        two.add(other);

        assertThat(TurSNImportService.messageGroup(two)).isEqualTo("sn:site-a,site-b");
        assertThat(TurSNImportService.messageGroup(new TurSNJobItems())).isNull();
    }
}
