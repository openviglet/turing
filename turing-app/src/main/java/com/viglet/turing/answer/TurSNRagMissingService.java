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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.viglet.turing.agent.TurGenAiContextFactory;
import com.viglet.turing.client.sn.job.TurSNJobAction;
import com.viglet.turing.client.sn.job.TurSNJobItem;
import com.viglet.turing.client.sn.job.TurSNJobItems;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.rag.TurGenAiContext;
import com.viglet.turing.rag.TurRagContextBuilder;
import com.viglet.turing.searchengine.TurSEInventoryEntry;
import com.viglet.turing.searchengine.TurSEInventoryPage;
import com.viglet.turing.searchengine.TurSearchEnginePlugin;
import com.viglet.turing.searchengine.TurSearchEnginePluginFactory;
import com.viglet.turing.sn.api.TurSNSiteRefs;
import com.viglet.turing.sn.job.TurSNImportService;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.locale.TurSNSiteLocale;

import lombok.extern.slf4j.Slf4j;

/**
 * T1434 — the documents an SN site's search engine holds that its RAG
 * collection has no chunk for: the ones whose embedding failed (the embedding
 * queue is fail-open) or never ran (a queue lost with a non-persistent broker,
 * or a container recreated without its volume). Search finds them and chat
 * never does. The inverse of {@link TurSNRagOrphanPurgeService}, and built on
 * its two reads: the probe that proves the engine reads ids, and the distinct
 * {@link TurSNGenAi#SOURCE_ID}s of the site's chunks.
 *
 * <p>The engine's ids come from its inventory, which reads the id alone. A
 * missing document with no title, abstract or text yields no chunk however
 * often it is embedded, so it is counted as {@code empty} and never sent. The
 * others go to the embedding queue as CREATEs of their stored fields, the path
 * an import's own embedding takes, so no source is read again and the queue's
 * order with other imports holds. A document still waiting in that queue also
 * reads as missing; sending it again writes the same chunks, since an embed
 * replaces a document's chunks.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Slf4j
@Service
public class TurSNRagMissingService {

    static final int INVENTORY_PAGE_SIZE = 500;
    static final int FETCH_BATCH = 100;
    /** Bounds a runaway walk: 500 x 2 000 = one million documents per locale. */
    static final int MAX_INVENTORY_PAGES = 2_000;

    private final TurGenAiContextFactory contextFactory;
    private final TurSearchEnginePluginFactory pluginFactory;
    private final TurSNImportService importService;
    private final TurSNRagMissingLedger ledger;

    public TurSNRagMissingService(TurGenAiContextFactory contextFactory,
            TurSearchEnginePluginFactory pluginFactory, TurSNImportService importService,
            TurSNRagMissingLedger ledger) {
        this.contextFactory = contextFactory;
        this.pluginFactory = pluginFactory;
        this.importService = importService;
        this.ledger = ledger;
    }

    /**
     * One site locale's count.
     *
     * @param locale  the locale's language tag
     * @param indexed documents the search engine holds
     * @param missing documents it holds with text and no chunk
     * @param empty   documents it holds with no chunk and nothing to embed
     * @param queued  missing documents sent to the embedding queue by this call
     * @param refused why nothing was counted, or {@code null}
     */
    public record Result(String locale, int indexed, int missing, int empty, int queued, String refused) {
        static Result refused(String locale, String reason) {
            return new Result(locale, 0, 0, 0, 0, reason);
        }
    }

    /** Counts the locale's missing documents and changes nothing. */
    @Transactional(readOnly = true)
    public Result count(TurSNSite site, TurSNSiteLocale siteLocale) {
        return recorded(site, run(site, siteLocale, false));
    }

    /** Counts them and sends the ones with text to the embedding queue. */
    @Transactional(readOnly = true)
    public Result reembed(TurSNSite site, TurSNSiteLocale siteLocale) {
        return recorded(site, run(site, siteLocale, true));
    }

    /** The site's monitoring status reads the last count from the ledger. */
    private Result recorded(TurSNSite site, Result result) {
        ledger.record(site.getId(), result);
        return result;
    }

    private Result run(TurSNSite site, TurSNSiteLocale siteLocale, boolean send) {
        String locale = siteLocale.getLanguage() == null ? "" : siteLocale.getLanguage().toLanguageTag();
        if (site.getTurSNSiteGenAi() == null) {
            return Result.refused(locale, "the site has no GenAI binding");
        }
        TurGenAiContext context = contextFactory.build(site.getTurSNSiteGenAi(), siteLocale.getCore());
        TurRagContextBuilder.RagInfrastructure infra = context.isEnabled() ? context.getRagInfrastructure() : null;
        if (infra == null) {
            return Result.refused(locale, "RAG is not enabled for the site");
        }
        TurSearchEnginePlugin plugin = pluginFactory.getPluginForSeInstance(
                com.viglet.turing.sn.api.TurSNSites.seInstanceIdOf(site));
        String probeFailure = TurSNRagOrphanPurgeService.probe(plugin, siteLocale);
        if (probeFailure != null) {
            return Result.refused(locale, probeFailure);
        }
        List<String> indexed = indexedIds(plugin, siteLocale);
        if (indexed == null) {
            return Result.refused(locale, "the search engine cannot list the documents it holds");
        }
        Set<String> stored = TurSNRagOrphanPurgeService.storedDocumentIds(infra, site.getName());
        List<String> absent = indexed.stream().filter(id -> !stored.contains(id)).toList();

        int missing = 0;
        int empty = 0;
        int queued = 0;
        for (int from = 0; from < absent.size(); from += FETCH_BATCH) {
            List<String> batch = absent.subList(from, Math.min(absent.size(), from + FETCH_BATCH));
            TurSNJobItems items = new TurSNJobItems();
            for (Map<String, Object> doc : plugin.getStoredDocumentsByIds(TurSNSiteRefs.toSE(siteLocale), batch)) {
                if (!hasText(doc)) {
                    empty++;
                    continue;
                }
                missing++;
                items.add(createOf(site, siteLocale, doc));
            }
            if (send && items.size() > 0) {
                importService.sendToEmbedding(items);
                queued += items.size();
            }
        }
        log.info("RAG missing documents for SN Site '{}' ({}): {} indexed, {} stored, {} missing, {} empty, {} queued",
                site.getName(), locale, indexed.size(), stored.size(), missing, empty, queued);
        return new Result(locale, indexed.size(), missing, empty, queued, null);
    }

    /** Every id the engine holds for the locale; {@code null} when it cannot list them. */
    private static List<String> indexedIds(TurSearchEnginePlugin plugin, TurSNSiteLocale siteLocale) {
        List<String> ids = new ArrayList<>();
        String after = null;
        for (int page = 0; page < MAX_INVENTORY_PAGES; page++) {
            TurSEInventoryPage inventory = plugin.retrieveInventoryPage(TurSNSiteRefs.toSE(siteLocale), null,
                    after, INVENTORY_PAGE_SIZE);
            if (inventory == null || !inventory.supported()) {
                return null;
            }
            inventory.entries().stream().map(TurSEInventoryEntry::id).forEach(ids::add);
            if (!inventory.hasMore() || inventory.nextCursor() == null) {
                break;
            }
            after = inventory.nextCursor();
        }
        return ids;
    }

    /** Whether a document has anything the embedder chunks: a title, an abstract or a text. */
    static boolean hasText(Map<String, Object> doc) {
        return doc != null && List.of(TurSNFieldName.TITLE, TurSNFieldName.ABSTRACT, TurSNFieldName.TEXT).stream()
                .map(doc::get)
                .anyMatch(value -> value != null && !value.toString().isBlank());
    }

    private static TurSNJobItem createOf(TurSNSite site, TurSNSiteLocale siteLocale, Map<String, Object> doc) {
        TurSNJobItem item = new TurSNJobItem();
        item.setTurSNJobAction(TurSNJobAction.CREATE);
        item.setSiteNames(List.of(site.getName()));
        item.setLocale(siteLocale.getLanguage());
        item.setAttributes(new java.util.HashMap<>(doc));
        return item;
    }
}
