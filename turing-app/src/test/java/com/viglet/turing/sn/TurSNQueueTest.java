/*
 * Copyright (C) 2016-2025 the original author or authors.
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

package com.viglet.turing.sn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import javax.management.MBeanServer;
import javax.management.ObjectName;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jms.core.BrowserCallback;
import org.springframework.jms.core.JmsTemplate;

import jakarta.jms.QueueBrowser;
import jakarta.jms.Session;

/**
 * Unit tests for TurSNQueue.
 *
 * @author Alexandre Oliveira
 * @since 2026.1.10
 */
@ExtendWith(MockitoExtension.class)
class TurSNQueueTest {

    @Mock
    private JmsTemplate jmsTemplate;

    @Mock
    private Session session;

    @Mock
    private QueueBrowser browser;

    @Test
    void testGetQueueSizeCountsMessages() throws Exception {
        when(browser.getEnumeration()).thenReturn(Collections.enumeration(List.of("a", "b", "c")));
        when(jmsTemplate.browse(eq(TurSNConstants.INDEXING_QUEUE),
                ArgumentMatchers.<BrowserCallback<Integer>>any()))
                .thenAnswer(invocation -> {
                    BrowserCallback<Integer> callback = invocation.getArgument(1);
                    return callback.doInJms(session, browser);
                });

        TurSNQueue queue = new TurSNQueue(jmsTemplate, noBroker());

        assertThat(queue.getQueueSize()).isEqualTo(3);
    }

    @Test
    void theEmbeddingQueueSizeCountsItsPendingBatchesAndFallsToZeroWhenDrained() throws Exception {
        // T1416 - a reindex can read how much of its RAG side is still pending.
        when(browser.getEnumeration())
                .thenReturn(Collections.enumeration(List.of("batch-1", "batch-2")))
                .thenReturn(Collections.emptyEnumeration());
        when(jmsTemplate.browse(eq(TurSNConstants.EMBEDDING_QUEUE),
                ArgumentMatchers.<BrowserCallback<Integer>>any()))
                .thenAnswer(invocation -> {
                    BrowserCallback<Integer> callback = invocation.getArgument(1);
                    return callback.doInJms(session, browser);
                });

        TurSNQueue queue = new TurSNQueue(jmsTemplate, noBroker());

        assertThat(queue.getEmbeddingQueueSize()).isEqualTo(2);
        assertThat(queue.getEmbeddingQueueSize()).isZero();
    }

    @Test
    void theBrokerCountIncludesTheBatchesTheListenerHolds() throws Exception {
        // T1435 - the browse would read 0 here: both batches were taken by the listener.
        MBeanServer server = mock(MBeanServer.class);
        when(server.isRegistered(any(ObjectName.class))).thenReturn(true);
        when(server.getAttribute(any(ObjectName.class), eq(TurSNQueue.MESSAGE_COUNT))).thenReturn(2L);

        TurSNQueue queue = new TurSNQueue(jmsTemplate, broker(server));

        assertThat(queue.getEmbeddingQueueSize()).isEqualTo(2);
        verify(jmsTemplate, never()).browse(any(String.class), ArgumentMatchers.<BrowserCallback<Integer>>any());
    }

    @Test
    void aBrokerWithNoBeanForTheQueueFallsBackToTheBrowse() throws Exception {
        // T1435 - a remote broker registers nothing in this JVM.
        MBeanServer server = mock(MBeanServer.class);
        when(server.isRegistered(any(ObjectName.class))).thenReturn(false);
        when(browser.getEnumeration()).thenReturn(Collections.enumeration(List.of("batch-1")));
        when(jmsTemplate.browse(eq(TurSNConstants.EMBEDDING_QUEUE),
                ArgumentMatchers.<BrowserCallback<Integer>>any()))
                .thenAnswer(invocation -> {
                    BrowserCallback<Integer> callback = invocation.getArgument(1);
                    return callback.doInJms(session, browser);
                });

        TurSNQueue queue = new TurSNQueue(jmsTemplate, broker(server));

        assertThat(queue.getEmbeddingQueueSize()).isEqualTo(1);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<MBeanServer> broker(MBeanServer server) {
        ObjectProvider<MBeanServer> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable(any())).thenReturn(server);
        return provider;
    }

    private static ObjectProvider<MBeanServer> noBroker() {
        return broker(null);
    }
}
