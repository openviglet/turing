/*
 *
 * Copyright (C) 2016-2026 the original author or authors.
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.viglet.turing.answer;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.viglet.turing.sn.api.TurSNRagMissingCounts;

/**
 * T1434 — what the last count of each site locale found, so the site's
 * monitoring status can show it without counting again. A count that was
 * refused leaves the locale's previous answer in place. Held in this node's
 * memory: the node that counted answers, and a restart forgets until the next
 * count.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Component
public class TurSNRagMissingLedger implements TurSNRagMissingCounts {

    private record Entry(int missing, int empty, Instant countedAt) {
    }

    private final Map<String, Map<String, Entry>> bySite = new ConcurrentHashMap<>();
    private final Clock clock;

    public TurSNRagMissingLedger() {
        this(Clock.systemUTC());
    }

    TurSNRagMissingLedger(Clock clock) {
        this.clock = clock;
    }

    /** Keeps a locale's answer, unless it was refused. */
    void record(String siteId, TurSNRagMissingService.Result result) {
        if (siteId == null || result == null || result.refused() != null) {
            return;
        }
        bySite.computeIfAbsent(siteId, id -> new ConcurrentHashMap<>())
                .put(result.locale(), new Entry(result.missing(), result.empty(), clock.instant()));
    }

    @Override
    public Optional<Count> lastCount(String siteId) {
        Map<String, Entry> locales = siteId == null ? null : bySite.get(siteId);
        if (locales == null || locales.isEmpty()) {
            return Optional.empty();
        }
        int missing = 0;
        int empty = 0;
        Instant countedAt = Instant.MIN;
        for (Entry entry : locales.values()) {
            missing += entry.missing();
            empty += entry.empty();
            if (entry.countedAt().isAfter(countedAt)) {
                countedAt = entry.countedAt();
            }
        }
        return Optional.of(new Count(missing, empty, countedAt));
    }
}
