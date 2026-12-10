import type { TurSEInstance } from "../se/se-instance.model.ts";

/**
 * T24b — BM25 source for hybrid retrieval. `EMBEDDED` keeps the T24 base
 * path (single in-process Lucene index); `SE_INSTANCE` routes BM25 to
 * per-locale Solr / Elasticsearch cores via {@link TurSEInstance}.
 */
export type TurRagBm25Source = "EMBEDDED" | "SE_INSTANCE";

/**
 * T383 / §XX.3 — ranking mode for the PUBLIC SN search (faceted catalog
 * results), distinct from the RAG flags which only affect the chat
 * knowledge-base tool. `LEGACY` (default) is lexical-only; `HYBRID_RRF`
 * fuses BM25 + a vector ranking of the same documents via Reciprocal Rank
 * Fusion (k=60) when the sort is relevance. `HYBRID_RRF_RERANK` (T389)
 * additionally re-orders the fused page through the Block N reranker strategy
 * seam (LLM | CROSS_ENCODER | COHERE, selected in Global Settings).
 */
export type TurSNRankingMode = "LEGACY" | "HYBRID_RRF" | "HYBRID_RRF_RERANK";

/**
 * T790 / §LIV.1 (Block BF) — the site's knowledge-base MODE: the explicitly-named
 * retrieval strategy that grounds its GenAI answers. `VECTOR` (default) is the
 * classic embedding RAG chat and needs a full embedding-model + vector-store
 * setup; `VECTORLESS_STRUCTURED` is the catalog copilot (NL→DSL over the declared
 * field schema, no embeddings) and needs only a default LLM; `HYBRID` exposes both
 * on the same site. Naming the vectorless path makes it discoverable to an
 * integrator who wants LLM Q&A over structured data without standing up a vector DB.
 */
export type TurSNKnowledgeBaseMode = "VECTOR" | "VECTORLESS_STRUCTURED" | "HYBRID";

/**
 * T1157 — what a site's chat retrieval searches on a follow-up turn ("Where do I
 * send it?"): the latest message alone (`LATEST_ONLY`, default), the last user
 * turns joined (`JOINED`, no LLM call), or an LLM rewrite of the turn as a
 * standalone question (`REWRITE`). The answer always keeps the visitor's words.
 */
export type TurFollowupQueryMode = "LATEST_ONLY" | "JOINED" | "REWRITE";

/**
 * T818 / §LIX.1 (Block BK) — the catalog copilot's query-planning STRATEGY: how a
 * natural-language question becomes a structured DSL query.
 *
 * - `DETERMINISTIC` — today's path: the deterministic ranking planner resolves any
 *   superlative / "sorted by" intent, then a single LLM facet parse handles the rest.
 *   Instant and cheap, but the ranking lexicon is English-only.
 * - `LLM_ASSISTED` — multi-pass parse → judge → refine. Understands other languages
 *   natively and repairs a dropped facet / missing sort, at N× LLM calls per turn.
 * - `HYBRID` — the deterministic fast-path, escalating to the LLM passes only when
 *   retrieval comes back empty or the plan is degenerate.
 *
 * `null`/absent inherits the deployment default
 * (`turing.genai.copilot.planning.strategy`, itself `DETERMINISTIC`).
 */
export type TurCopilotPlanningStrategy =
  | "DETERMINISTIC"
  | "LLM_ASSISTED"
  | "HYBRID";

export interface TurSNSiteGenAi {
  id: string;
  /**
   * AI Agent that powers this site's GenAI features. The agent owns the
   * RAG enabled flag, LLM list, embedding model, vector store AND the
   * system prompt used by the chat. When null, GenAI is disabled for the
   * site. T1315 — held by id; the agent itself is loaded from /ai-agent.
   */
  turAIAgentId?: string | null;
  /**
   * Site description prompt used by the summary/insights LLM call. This is
   * NOT the chat system prompt (that one lives on the agent).
   */
  sitePrompt?: string;
  /**
   * T19 / §III.3 (repositioned 2026.2.7) — opt-out for the BM25 emergency
   * fallback in `search_knowledge_base`. When `true` (default), low-
   * confidence vector misses retry as BM25 and the result is tagged
   * "keyword-only" so the LLM softens its answer. When `false`, vector
   * misses return "no results" directly. Moved here from `TurAIAgent`
   * because RAG only runs in SN site context. @since 2026.2.7
   */
  ragBm25Fallback?: boolean;
  /**
   * T24 / §III.2 (repositioned 2026.2.7) — opt-in for hybrid retrieval
   * (vector + BM25 fused via RRF). Effective only when `ragBm25Fallback`
   * is also `true`. Default `true`. @since 2026.2.7
   */
  ragHybridSearch?: boolean;
  /**
   * T24b / §III.2 — BM25 source for hybrid retrieval. `EMBEDDED` (default)
   * uses a single in-process Lucene index for every locale; `SE_INSTANCE`
   * routes BM25 to per-locale Solr / Elasticsearch cores on
   * {@link ragSeInstanceId} (one core per SN site locale).
   * @since 2026.2.7
   */
  ragBm25Source?: TurRagBm25Source;
  /**
   * T24b / §III.2 — the SE instance hosting per-locale BM25 cores when
   * {@link ragBm25Source} is `SE_INSTANCE`. Null on the embedded path.
   * @since 2026.2.7
   */
  /** T1315 — the SE instance that hosts the per-locale BM25 cores, by id. */
  ragSeInstanceId?: string | null;
  /**
   * T383 / §XX.3 — ranking mode for the public SN search. `LEGACY` (default)
   * keeps lexical-only ranking; `HYBRID_RRF` opts into BM25 + vector RRF
   * fusion; `HYBRID_RRF_RERANK` (T389) adds the reranker stage on top.
   * Independent of the `rag*` flags above. @since 2026.3.1
   */
  snRankingMode?: TurSNRankingMode;
  /**
   * T1103 / §CXVI — semantic recall: on a hybrid ranking mode, also bring in
   * the vector hits the lexical first page missed, inside the request's filters.
   * Off by default. @since 2026.3.5
   */
  snSemanticRecall?: boolean;
  /** T1449 — apply the ranking expressions again after hybrid fusion and rerank. */
  snHybridRankingExpressions?: boolean;
  /** T1453 — attach each result's cluster of near-identical documents on a hybrid search. */
  snDuplicateClustering?: boolean;
  /** T1454 — keyword results hybrid ranking reorders before the page is cut; 0 = the page only. */
  snHybridCandidateWindow?: number;
  /** T1103 — similarity floor for a recalled hit; null = server default (0.6). */
  snSemanticRecallMinScore?: number | null;
  /**
   * T1105 — the vector share of the hybrid blend, 0 (lexical only) to 1 (vector
   * only); null = 0.5, plain RRF. @since 2026.3.5
   */
  snHybridVectorWeight?: number | null;
  /** T1105 — comma-separated fields to embed; blank = title, abstract, text. */
  snEmbeddedFields?: string | null;
  /**
   * T790 / §LIV.1 (Block BF) — knowledge-base mode. `VECTOR` (default) is the
   * classic embedding RAG chat; `VECTORLESS_STRUCTURED` is the catalog copilot
   * (NL→DSL over the declared field schema, no embeddings, needs only a default
   * LLM); `HYBRID` exposes both. @since 2026.3.4
   */
  knowledgeBaseMode?: TurSNKnowledgeBaseMode;
  /**
   * T1157 / §CLVIII.1 — what the chat and copilot retrieval search on a follow-up
   * turn. `LATEST_ONLY` (default) is today's behaviour. @since 2026.3.5
   */
  followupQueryMode?: TurFollowupQueryMode;
  /**
   * T1445 — the chat answers from the documents the site's spotlights pin for the
   * question first. `false` (default) keeps the chat's retrieval as before.
   * @since 2026.3.8
   */
  chatSpotlights?: boolean;
  /**
   * T818 / §LIX.1 (Block BK) — the copilot's query-planning strategy. `null`
   * inherits the deployment default (`DETERMINISTIC` = today's behaviour), so an
   * existing site is unchanged. @since 2026.3.4
   */
  copilotPlanningStrategy?: TurCopilotPlanningStrategy | null;
  /**
   * T819 / §LIX.2 (Block BK) — analysis depth for the LLM planning strategies: how
   * many LLM passes beyond the initial parse may run (0 = parse only, 1 = + judge,
   * 2 = + refine). `null` inherits `turing.genai.copilot.planning.max-passes`.
   * Ignored when the resolved strategy is `DETERMINISTIC`. @since 2026.3.4
   */
  copilotPlanningMaxPasses?: number | null;
  /**
   * T817 / §LVIII.4 (Block BJ) — this site's ranking-lexicon override: a lexicon
   * bundle in the same JSON shape as the shipped `ranking/lexicon-<language>.json`
   * resources, merged OVER whichever bundle the request locale resolved to. It
   * extends rather than replaces, so a catalog adds its own domain vocabulary
   * without restating the shipped one. `null`/blank leaves ranking exactly as the
   * resource bundles define it. @since 2026.3.4
   */
  rankingLexicon?: string | null;
  /**
   * T472 / §XXVI.9 — opt-in for the index-time content-fit (readability)
   * signal. When `true` and {@link contentFitPersonaId} resolves to an
   * AUDIENCE/BOTH persona, each document is scored against that audience as it
   * is indexed and the 0–100 fit score is stored as the `content_fit_score`
   * SN field, surfaced by the content-fit coverage report. Default `false`
   * keeps the indexing path unchanged. @since 2026.3.4
   */
  contentFitIndexingEnabled?: boolean;
  /**
   * T1228 — extract the people, organisations and places each document names
   * into the entity facets at import, with the site's LLM. @since 2026.3.5
   */
  entityExtraction?: boolean;
  /**
   * T472 / §XXVI.9 — target-audience `TurPersona` id read as the reader proxy
   * by the index-time scorer. Null/blank disables the signal even when
   * {@link contentFitIndexingEnabled} is `true`. @since 2026.3.4
   */
  contentFitPersonaId?: string | null;
  /**
   * T501 / §X.19 — opt-in for index-time native video/audio understanding. When
   * `true` and the site's GenAI agent resolves to a Gemini LLM, a document that
   * references a video/audio asset (a `media_url` attribute, or a media-typed
   * `url`) is run through Gemini understanding as it is indexed and the resulting
   * timestamped transcript + scene description is appended to the document's text
   * field — so the clip's content becomes searchable. Gemini-only, fail-open;
   * spends one LLM call per media document. Default `false` keeps indexing
   * unchanged. @since 2026.3.4
   */
  mediaUnderstandingIndexingEnabled?: boolean;
  /**
   * T513 / §XXVIII.9 — per-site domain-specialized embedding model override
   * (`TurEmbeddingModel` id). When set, the public SN hybrid-ranking path
   * indexes AND queries this site's `sn_<siteId>` vector collection through the
   * chosen embedder — so a legal site can pick `voyage-law`, a code site
   * `voyage-code`, etc., while other sites stay on the platform default.
   * Null/blank falls back to the Global Settings default embedding model.
   * Switching the model requires clearing + re-indexing the site's collection
   * (the vector space changes). @since 2026.3.4
   */
  embeddingModelId?: string | null;
}

/**
 * T24b / §III.2 — one row in the per-locale BM25 core status table shown
 * to the admin when {@code ragBm25Source = SE_INSTANCE}. Mirrors the
 * `CoreStatusDto` returned by `GET /api/sn/{siteId}/rag/cores`.
 *
 * @since 2026.2.7
 */
export interface TurRagBm25CoreStatus {
  /** IETF BCP 47 tag (e.g. `pt-BR`, `en-US`). */
  locale: string;
  /** Auto-derived core name (`rag_<storeShortId>_<locale>`). */
  coreName: string;
  /**
   * Lifecycle: `NOT_PROVISIONED` (row missing in SE), `PROVISIONING`,
   * `PROVISIONED`, `ERROR`, `DELETING`. The UI maps these to badge
   * colours; only PROVISIONED rows can serve queries.
   */
  status:
    | "NOT_PROVISIONED"
    | "PROVISIONING"
    | "PROVISIONED"
    | "ERROR"
    | "DELETING";
  /** Denormalized indexed-document count (may lag SE by seconds). */
  docCount: number;
  /** Captured message from the last failed provisioning, if any. */
  lastError?: string | null;
  /** Whether a row exists in `rag_bm25_core` (false → never provisioned). */
  provisioned: boolean;
}
