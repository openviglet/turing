/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.viglet.turing.sn.api;

import java.time.Instant;
import java.util.Optional;

/**
 * T1434 — the last count of a site's indexed documents that have no RAG chunk,
 * for the site's monitoring status. Declared by sn and implemented by the
 * answer module, which owns the count (ADR 0005 section 6: answer sits above
 * sn). Counting reads the whole store, so this returns what the last count
 * found and never counts.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public interface TurSNRagMissingCounts {

    /**
     * A site's last count, summed over the locales it could count.
     *
     * @param missing   documents with text and no chunk
     * @param empty     documents with no chunk and nothing to embed
     * @param countedAt when the count ran
     */
    record Count(int missing, int empty, Instant countedAt) {
    }

    /** The site's last count, or empty when none has run since startup. */
    Optional<Count> lastCount(String siteId);
}
