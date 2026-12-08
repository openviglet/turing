/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.sn;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jms.core.JmsTemplate;

import com.viglet.turing.testutil.AbstractTuringSpringIT;

import jakarta.jms.Connection;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.Message;
import jakarta.jms.MessageConsumer;
import jakarta.jms.Session;

/**
 * T1435 — against the embedded broker, a message a consumer has taken and not
 * acknowledged yet still counts as work left, where a browse reads it as done.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNQueueCountIT extends AbstractTuringSpringIT {

    private static final String QUEUE = "turing.test.t1435";

    @Autowired
    private TurSNQueue turSNQueue;

    @Autowired
    private JmsTemplate jmsTemplate;

    @Autowired
    private ConnectionFactory connectionFactory;

    @Test
    void aTakenUnacknowledgedMessageStillCounts() throws Exception {
        jmsTemplate.convertAndSend(QUEUE, "batch-1");
        assertThat(turSNQueue.sizeOf(QUEUE)).isEqualTo(1);

        try (Connection connection = connectionFactory.createConnection()) {
            connection.start();
            Session session = connection.createSession(false, Session.CLIENT_ACKNOWLEDGE);
            MessageConsumer consumer = session.createConsumer(session.createQueue(QUEUE));
            Message taken = consumer.receive(5_000);
            assertThat(taken).isNotNull();

            // The browse misses the message the consumer holds; the broker count does not.
            assertThat(turSNQueue.browseCount(QUEUE)).isZero();
            assertThat(turSNQueue.sizeOf(QUEUE)).isEqualTo(1);

            taken.acknowledge();
        }
        assertThat(turSNQueue.sizeOf(QUEUE)).isZero();
    }
}
