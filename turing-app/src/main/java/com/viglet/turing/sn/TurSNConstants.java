/*
 * Copyright (C) 2016-2022 the original author or authors.
 *
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package com.viglet.turing.sn;

/**
 * @author Alexandre Oliveira
 * @since 0.3.5
 */
public class TurSNConstants {
    private TurSNConstants() {
        throw new IllegalStateException("Semantic Navigation Constants class");
    }

    public static final String FILE_PROTOCOL = "file://";
    public static final String EXPORT_FILE = "export.json";
    public static final String INDEXING_QUEUE = "indexing.queue";
    public static final String INDEXING_QUEUE_LISTENER = "indexingQueueListener";

    /**
     * T1416 — Artemis queue carrying the batches whose RAG embedding runs off the
     * import request, in the order they were sent.
     *
     * @since 2026.3.8
     */
    public static final String EMBEDDING_QUEUE = "embedding.queue";
    public static final String EMBEDDING_QUEUE_LISTENER = "embeddingQueueListener";

    /**
     * Artemis queue carrying {@code TurScheduleAgentMessage} payloads for
     * async routine execution (T48 — scheduleAgent chat-flow node).
     *
     * @since 2026.3.1
     */
    public static final String ROUTINE_QUEUE = "routine.queue";
    public static final String ROUTINE_QUEUE_LISTENER = "routineQueueListener";
}
