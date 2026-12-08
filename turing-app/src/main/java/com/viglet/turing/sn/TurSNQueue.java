/*
 * Copyright (C) 2016-2022 the original author or authors.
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

import java.lang.management.ManagementFactory;
import java.util.Enumeration;

import javax.management.MBeanServer;
import javax.management.ObjectName;

import org.apache.activemq.artemis.api.core.RoutingType;
import org.apache.activemq.artemis.api.core.SimpleString;
import org.apache.activemq.artemis.api.core.management.ObjectNameBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * The work left on the indexing and embedding queues, for the whole broker (every
 * site's batches share one queue each).
 *
 * <p>T1435 - a JMS browse sees only the messages still waiting on the queue, so the
 * batch the listener has taken and the batch it is working on read as done: a count
 * of 0 while the listener still embeds. The broker's own count of the queue includes
 * those delivering messages until they are acknowledged, so this reads it from the
 * embedded broker's management bean, and keeps the browse for a broker that exposes
 * none here (a remote one).
 */
@Slf4j
@Component
public class TurSNQueue {

	static final String MESSAGE_COUNT = "MessageCount";

	private final JmsTemplate jmsTemplate;
	private final ObjectProvider<MBeanServer> mbeanServer;

	public TurSNQueue(JmsTemplate jmsTemplate, ObjectProvider<MBeanServer> mbeanServer) {
		this.jmsTemplate = jmsTemplate;
		this.mbeanServer = mbeanServer;
	}

	/** Indexing batches not finished yet: waiting, taken by the listener, or in progress. */
	public Integer getQueueSize() {
		return sizeOf(TurSNConstants.INDEXING_QUEUE);
	}

	/** T1416 - the import batches whose RAG embedding has not finished, the one running included. */
	public Integer getEmbeddingQueueSize() {
		return sizeOf(TurSNConstants.EMBEDDING_QUEUE);
	}

	Integer sizeOf(String queue) {
		Integer counted = brokerCount(queue);
		return counted != null ? counted : browseCount(queue);
	}

	/** The broker's count, delivering messages included; null when it has no bean here. */
	private Integer brokerCount(String queue) {
		// The embedded broker registers on the platform server, Spring's JMX flag or not.
		MBeanServer server = mbeanServer.getIfAvailable(ManagementFactory::getPlatformMBeanServer);
		if (server == null) {
			return null;
		}
		try {
			ObjectName name = ObjectNameBuilder.DEFAULT.getQueueObjectName(SimpleString.of(queue),
					SimpleString.of(queue), RoutingType.ANYCAST);
			if (!server.isRegistered(name)) {
				return null;
			}
			Object count = server.getAttribute(name, MESSAGE_COUNT);
			return count instanceof Number number ? Math.toIntExact(number.longValue()) : null;
		} catch (Exception e) {
			log.debug("Queue {} has no broker count, browsing it: {}", queue, e.getMessage());
			return null;
		}
	}

	/** Messages still on the queue; misses the ones the listener holds. */
	Integer browseCount(String queue) {
		return jmsTemplate.browse(queue, (session, browser) -> {
			Enumeration<?> messages = browser.getEnumeration();
			int total = 0;
			while (messages.hasMoreElements()) {
				messages.nextElement();
				total++;
			}
			return total;
		});
	}
}
