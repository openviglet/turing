export type TurSNSiteStatus = {
  queue: number;
  /** T1416 — import batches whose RAG embedding has not run yet. */
  embeddingQueue?: number;
  /** T1436 — this site's documents still on the indexing queue (`queue` is every site's batches). */
  queuedDocuments?: number;
  /** T1436 — this site's documents whose RAG embedding has not finished. */
  embeddingDocuments?: number;
  documents: number;
  /** False when the search engine was unreachable (e.g. Solr down or circuit breaker open). `documents` is then best-effort. */
  searchEngineAvailable: boolean;
  /** T1343 — field values the engine dropped from this site's documents in the last 24 hours. */
  droppedValues?: number;
  /** T1343 — documents of this site the engine refused in the last 24 hours. */
  refusedDocuments?: number;
  /**
   * T1434 — indexed documents with text and no RAG chunk, as the last count
   * found them; absent until a count has run since the server started.
   */
  ragMissing?: number;
  /** T1434 — documents with no chunk and nothing to embed, from the same count. */
  ragEmpty?: number;
  /** T1434 — when that count ran (ISO-8601). */
  ragMissingCountedAt?: string;
};
