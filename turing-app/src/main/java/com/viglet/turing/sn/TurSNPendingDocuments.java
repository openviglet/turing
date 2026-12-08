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
package com.viglet.turing.sn;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import com.hazelcast.core.HazelcastInstance;
import com.viglet.turing.client.sn.job.TurSNJobItem;
import com.viglet.turing.client.sn.job.TurSNJobItems;
import com.viglet.turing.tenant.TurTenantContext;

import lombok.extern.slf4j.Slf4j;

/**
 * T1436 — the documents each SN site still has on the indexing and the embedding
 * queue. The queues are shared by every site and count batches, so a site's
 * monitoring status could not tell its own work from another site's import.
 *
 * <p>A send adds each site's documents once the broker took the batch; the listener
 * takes them off when it finishes the batch, a failure included. A node that dies
 * holding a batch would leave its count behind, so a queue the broker reads as empty
 * resets every site's count for it. Held in a Hazelcast map when the node has one, so
 * a send on one node and a finish on another meet; otherwise in this node's memory.
 * Keys carry the tenant, since site names are unique within a tenant only.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Slf4j
@Component
public class TurSNPendingDocuments {

    static final String MAP_NAME = "snPendingDocuments";
    private static final String SEPARATOR = "|";

    private final ObjectProvider<HazelcastInstance> hazelcast;
    private final TurTenantContext tenantContext;
    private final ConcurrentMap<String, Long> local = new ConcurrentHashMap<>();

    public TurSNPendingDocuments(ObjectProvider<HazelcastInstance> hazelcast, TurTenantContext tenantContext) {
        this.hazelcast = hazelcast;
        this.tenantContext = tenantContext;
    }

    /** The batch's documents, counted on each site it names, now waiting on {@code queue}. */
    public void added(String queue, TurSNJobItems batch) {
        bySite(batch).forEach((site, count) -> change(key(queue, site), count));
    }

    /** The batch's documents, done on {@code queue} whether they succeeded or not. */
    public void finished(String queue, TurSNJobItems batch) {
        bySite(batch).forEach((site, count) -> change(key(queue, site), -count));
    }

    /**
     * The site's documents still on {@code queue}. {@code queueEmpty} is the broker's
     * word that nothing is left: every count for the queue is then reset to zero.
     */
    public long pending(String queue, String siteName, boolean queueEmpty) {
        if (queueEmpty) {
            reset(queue);
            return 0;
        }
        Long count = map().get(key(queue, siteName));
        return count == null ? 0 : Math.max(0, count);
    }

    /** Documents per site, a document naming two sites counted on each. */
    static Map<String, Long> bySite(TurSNJobItems batch) {
        Map<String, Long> counts = new HashMap<>();
        if (batch == null) {
            return counts;
        }
        for (TurSNJobItem item : batch) {
            if (item == null || item.getSiteNames() == null) {
                continue;
            }
            item.getSiteNames().stream().filter(Objects::nonNull).distinct()
                    .forEach(site -> counts.merge(site.toLowerCase(Locale.ROOT), 1L, Long::sum));
        }
        return counts;
    }

    private void change(String key, long delta) {
        try {
            if (delta > 0) {
                map().merge(key, delta, Long::sum);
            } else {
                // A finish only lowers a count that is there: one reset in between leaves nothing to lower.
                map().computeIfPresent(key, (k, current) -> current + delta > 0 ? current + delta : null);
            }
        } catch (RuntimeException e) {
            // A count is advice: it never stops an import or a listener.
            log.debug("Pending document count for {} not updated: {}", key, e.getMessage());
        }
    }

    private void reset(String queue) {
        String prefix = tenant() + SEPARATOR + queue + SEPARATOR;
        try {
            map().keySet().stream().filter(key -> key.startsWith(prefix)).toList().forEach(map()::remove);
        } catch (RuntimeException e) {
            log.debug("Pending document counts for {} not reset: {}", queue, e.getMessage());
        }
    }

    private String key(String queue, String siteName) {
        return tenant() + SEPARATOR + queue + SEPARATOR
                + (siteName == null ? "" : siteName.toLowerCase(Locale.ROOT));
    }

    private String tenant() {
        String tenant = tenantContext.resolveCurrentTenant();
        return tenant == null ? "" : tenant;
    }

    private ConcurrentMap<String, Long> map() {
        HazelcastInstance instance = hazelcast.getIfAvailable();
        return instance != null ? instance.getMap(MAP_NAME) : local;
    }
}
