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

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.sn.persistence.repository.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.tenant.TurTenantScheduledFanOut;

import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/**
 * T1434 — re-embeds, on a schedule, the indexed documents of every SN site that
 * have no RAG chunk, so a document whose embedding failed or was lost reaches
 * the chat without anyone asking. Off by default
 * ({@code turing.genai.rag-missing.reembed.enabled}): each pass reads every
 * site's whole store. Daily at 04:37 unless
 * {@code turing.genai.rag-missing.reembed.cron} says otherwise, once across the
 * cluster through ShedLock, and once per active tenant when tenancy is on. A
 * site without RAG is refused by the count and costs nothing; a site that fails
 * is logged and the pass goes on.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Slf4j
@Component
public class TurSNRagMissingReembedJob {

    private final TurSNRagMissingService missingService;
    private final TurSNSiteRepository siteRepository;
    private final TurSNSiteLocaleRepository siteLocaleRepository;
    private final TurTenantScheduledFanOut tenantFanOut;
    private final TransactionTemplate readOnly;
    private final boolean enabled;

    public TurSNRagMissingReembedJob(TurSNRagMissingService missingService, TurSNSiteRepository siteRepository,
            TurSNSiteLocaleRepository siteLocaleRepository, TurTenantScheduledFanOut tenantFanOut,
            PlatformTransactionManager transactionManager,
            @Value("${turing.genai.rag-missing.reembed.enabled:false}") boolean enabled) {
        this.missingService = missingService;
        this.siteRepository = siteRepository;
        this.siteLocaleRepository = siteLocaleRepository;
        this.tenantFanOut = tenantFanOut;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
        this.enabled = enabled;
    }

    @Scheduled(cron = "${turing.genai.rag-missing.reembed.cron:0 37 4 * * *}")
    @SchedulerLock(name = "ragMissingReembed", lockAtMostFor = "PT2H", lockAtLeastFor = "PT1S")
    public void run() {
        if (!enabled) {
            return;
        }
        tenantFanOut.forEachActiveTenant(this::reembedEverySite);
    }

    /** One pass over the current tenant's sites. */
    void reembedEverySite() {
        List<String> siteIds = siteRepository.findAll().stream().map(TurSNSite::getId).toList();
        for (String siteId : siteIds) {
            try {
                Integer queued = readOnly.execute(status -> reembed(siteId));
                if (queued != null && queued > 0) {
                    log.info("[RagMissing] queued {} document(s) of SN site {} for embedding", queued, siteId);
                }
            } catch (RuntimeException e) {
                log.warn("[RagMissing] SN site {} skipped: {}", siteId, e.getMessage(), e);
            }
        }
    }

    private int reembed(String siteId) {
        TurSNSite site = siteRepository.findById(siteId).orElse(null);
        if (site == null || site.getTurSNSiteGenAi() == null) {
            return 0;
        }
        return siteLocaleRepository.findByTurSNSite(site).stream()
                .map(siteLocale -> missingService.reembed(site, siteLocale))
                .mapToInt(TurSNRagMissingService.Result::queued)
                .sum();
    }
}
