/*
 *
 * Copyright (C) 2016-2025 the original author or authors.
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

package com.viglet.turing.answer.web;

import java.util.List;

import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.viglet.turing.shared.exception.TurNotFoundException;
import com.viglet.turing.answer.TurSNRagMissingService;
import com.viglet.turing.answer.TurSNRagOrphanPurgeService;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.sn.persistence.repository.locale.TurSNSiteLocaleRepository;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * T1158 — removes the RAG chunks of documents an SN site's search engine no
 * longer holds, one result per locale. Deletes made since T1158 already remove
 * their chunks; this clears the ones stored before.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.6
 */
@RestController
@RequestMapping("/api/sn")
@Tag(name = "Semantic Navigation Site", description = "Semantic Navigation Site API")
public class TurSNSiteRagPurgeAPI {

    private final TurSNSiteRepository turSNSiteRepository;
    private final TurSNSiteLocaleRepository turSNSiteLocaleRepository;
    private final TurSNRagOrphanPurgeService purgeService;
    private final TurSNRagMissingService missingService;

    public TurSNSiteRagPurgeAPI(TurSNSiteRepository turSNSiteRepository,
            TurSNSiteLocaleRepository turSNSiteLocaleRepository, TurSNRagOrphanPurgeService purgeService,
            TurSNRagMissingService missingService) {
        this.turSNSiteRepository = turSNSiteRepository;
        this.turSNSiteLocaleRepository = turSNSiteLocaleRepository;
        this.purgeService = purgeService;
        this.missingService = missingService;
    }

    @Operation(summary = "Remove the RAG chunks of documents the search engine no longer holds")
    @PostMapping("/{id}/genai/purge-orphans")
    @Secured({"ROLE_ADMIN", "SN_VIEW"})
    public List<TurSNRagOrphanPurgeService.Result> purgeOrphans(@PathVariable String id) {
        TurSNSite site = site(id);
        return turSNSiteLocaleRepository.findByTurSNSite(site).stream()
                .map(siteLocale -> purgeService.purge(site, siteLocale))
                .toList();
    }

    /** T1434 — per locale, the indexed documents the RAG collection has no chunk for. */
    @Operation(summary = "Count the indexed documents that have no RAG chunk")
    @GetMapping("/{id}/genai/missing")
    @Secured({"ROLE_ADMIN", "SN_VIEW"})
    public List<TurSNRagMissingService.Result> missing(@PathVariable String id) {
        TurSNSite site = site(id);
        return turSNSiteLocaleRepository.findByTurSNSite(site).stream()
                .map(siteLocale -> missingService.count(site, siteLocale))
                .toList();
    }

    /**
     * T1434 — sends those documents to the embedding queue from the text the
     * index holds, with no reindex from the source. The answer says how many
     * were queued; the site's {@code embeddingQueue} shows them drain.
     */
    @Operation(summary = "Embed the indexed documents that have no RAG chunk")
    @PostMapping("/{id}/genai/reembed-missing")
    @Secured({"ROLE_ADMIN", "SN_VIEW"})
    public List<TurSNRagMissingService.Result> reembedMissing(@PathVariable String id) {
        TurSNSite site = site(id);
        return turSNSiteLocaleRepository.findByTurSNSite(site).stream()
                .map(siteLocale -> missingService.reembed(site, siteLocale))
                .toList();
    }

    private TurSNSite site(String id) {
        return turSNSiteRepository.findById(id)
                .orElseThrow(() -> new TurNotFoundException("SN site not found: " + id));
    }
}
