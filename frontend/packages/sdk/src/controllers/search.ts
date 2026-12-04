import type { TuringClient } from "../client.js";
import {
  applyFacetAction,
  fetchChat,
  fetchSearch,
  parseHrefToParams,
  postClick,
  postStructuredSearch,
  type SearchParams,
} from "../api.js";
import { TURING_ANALYTICS_EVENTS, type TuringAnalytics } from "../analytics.js";
import {
  createAbandonmentWatcher,
  type AbandonmentOptions,
  type AbandonmentReason,
  type AbandonmentWatcher,
} from "../analytics-lifecycle.js";
import { getOrCreateTurSession, TUR_SESSION_DEFAULT_COOKIE_NAME } from "../session.js";
import { resolveDocuments, resolveGroups, resolveStructuredGroups } from "../resolve.js";
import { problemOf, type TuringProblem } from "../errors.js";
import { createStore, type Store } from "../store.js";
import type {
  ResolvedDocument,
  ResolvedGroup,
  SearchStatus,
  TuringConfig,
  TurChatResponse,
  TurSearchRequest,
  TurSearchMode,
  TurSearchResponse,
  TurFacetToggleTarget,
  TurStructuredFacet,
  TurStructuredSearchResponse,
} from "../types.js";

/**
 * Vanilla search controller — the framework-agnostic equivalent of the React
 * SDK's `useTuringSearch`. Manages the full search lifecycle (query,
 * pagination, facet navigation, locale/sort changes, AI chat) over an
 * observable {@link Store}.
 *
 * @example
 * ```js
 * const search = createSearchController(client, { site: "my-site", locale: "en_US" });
 * search.subscribe((state) => render(state.documents));
 * await search.searchQuery("hello");
 * ```
 *
 * @author Alexandre Oliveira
 * @since 2026.3.1
 */

export interface SearchControllerState {
  status: SearchStatus;
  /**
   * The legacy link-bearing response. Populated only in GET mode
   * (`postNative: false`); `null` when the controller runs POST-native, where
   * {@link SearchControllerState.structured} is authoritative.
   */
  data: TurSearchResponse | null;
  /**
   * T709 — the link-free response. Populated when the controller runs
   * POST-native (the default). Facets, pagination, locales and spell-check all
   * live here as data, never as hrefs.
   */
  structured: TurStructuredSearchResponse | null;
  chat: TurChatResponse | null;
  documents: ResolvedDocument[];
  groups: ResolvedGroup[];
  error: string | null;
  /** T1240 — the problem details behind `error`, when the server answered with them (a 429's `resetsAt`). */
  errorProblem?: TuringProblem;
  /** Legacy GET params. Kept in sync in both modes for backwards compatibility. */
  params: SearchParams;
  /**
   * T709 — the request that will be sent next. In POST-native mode this is the
   * single source of truth: every toggle below is a change to this object.
   */
  request: TurSearchRequest;
}

export interface SearchController extends Store<SearchControllerState> {
  /** Execute a search with explicit params. */
  search(params: SearchParams): Promise<void>;
  /**
   * T709 — execute a search from an explicit structured request. The POST-native
   * counterpart of {@link SearchController.search}.
   */
  searchRequest(request: TurSearchRequest): Promise<void>;
  /**
   * Execute a new text query (resets page to 1). Pass `{ mode: "instant" }` from
   * a box that searches while the visitor types (T1120): the server matches the
   * last term as a prefix and leaves the query out of the search log. A call
   * without it is a submitted search again.
   */
  searchQuery(query: string, options?: { mode?: TurSearchMode }): Promise<void>;
  /**
   * Navigate via a Turing href link (facet, pagination, spell-check).
   *
   * @deprecated T709 / T713 — this is the query-string round-trip the block
   * exists to remove. Use {@link SearchController.toggleFacet},
   * {@link SearchController.clearFacet},
   * {@link SearchController.clearAllFilters},
   * {@link SearchController.goToPage} or {@link SearchController.applySpellCheck}
   * instead; they carry no URL. Calling this logs a one-time console notice and
   * it is **scheduled for removal in the next major** — as of T714 nothing in
   * this repository calls it. The server-rendered links it consumes are *not*
   * deprecated: render them as real anchors for deep-linking / SEO / no-JS.
   */
  navigate(href: string): Promise<void>;
  /**
   * T709 — toggle a facet value from the structured response. Applies the item's
   * own `action` (ADD / REMOVE / REPLACE), so single-select AND fields behave
   * correctly, and resets to page 1.
   *
   * T869 — takes a {@link TurFacetToggleTarget}, so a result's facet chip
   * (`document.metadata[n]`) is toggled by this same call.
   */
  toggleFacet(item: TurFacetToggleTarget): Promise<void>;
  /** T709 — clear every selection of one facet (replaces `cleanUpLink`). */
  clearFacet(facet: TurStructuredFacet): Promise<void>;
  /**
   * T709 — clear every filter (replaces `cleanUpFacets`). T1249: except those of a
   * secondary facet (`secondaryFacets`, usually rendered as tabs), which stay.
   */
  clearAllFilters(): Promise<void>;
  /**
   * T709 — re-run using the spell-checker's suggestion, or force the original
   * term (`useOriginal: true`, the structured form of `nfpr=1`).
   */
  applySpellCheck(useOriginal?: boolean): Promise<void>;
  /** Change locale and re-run the current query. */
  changeLocale(locale: string): Promise<void>;
  /** Change sort and re-run the current query. */
  changeSort(sort: string): Promise<void>;
  /** Go to a specific page. */
  goToPage(page: number): Promise<void>;
  /**
   * T462 — record a result click. Mirrors `postClick` (server CTR) **and**
   * emits `turing_search_result_click` in one call, so a host wires click
   * tracking once and both the server analytics and GA4 funnel light up.
   */
  trackResultClick(documentId: string, position: number, term?: string): void;
}

export interface SearchControllerOptions {
  /**
   * T462 (Block Z) — canonical analytics bus. When set, the controller emits
   * `turing_search` / `turing_search_no_results` / `turing_search_refined` and
   * (via {@link SearchController.trackResultClick}) `turing_search_result_click`.
   * The bus context is stamped with the `TUR_SESSION` id so a later chat lead
   * stitches back to the originating search.
   */
  readonly analytics?: TuringAnalytics;
  /** Cookie used for cross-surface session stitching. Defaults to `TUR_SESSION`. */
  readonly sessionCookieName?: string;
  /**
   * T1129 — asked before every analytics event and before the session cookie is
   * written, and (T1156) before {@link SearchController.trackResultClick} posts the
   * click to Turing. While it returns `false` nothing is emitted, no click is
   * posted and no cookie is set, so
   * a site can hand over the bus before the visitor has answered a consent
   * banner. Once it returns `true` the session id is stamped on the next event.
   * Omitted, consent is assumed (the historic behaviour).
   */
  readonly consent?: () => boolean;
  /**
   * T1129 — `false` stamps no session id on the bus and never writes the
   * `TUR_SESSION` cookie. Search events are then not stitched to a later chat
   * lead. Defaults to `true`.
   */
  readonly sessionCookie?: boolean;
  /**
   * T1130 — search abandonment. When `analytics` is set and this is `true` (or
   * an {@link AbandonmentOptions}), each settled search arms a watcher, and a
   * visitor who leaves (tab hide, unload, or the idle timeout) without opening
   * a result emits one `turing_search_abandoned { query, results, reason }`.
   * {@link SearchController.trackResultClick} disarms it. Defaults to `false`.
   */
  readonly abandonment?: AbandonmentOptions | boolean;
  /**
   * T484 — whether a non-wildcard query should also fetch the AI chat answer
   * (`GET /sn/{site}/chat`) alongside the search results. Defaults to `true`
   * (the historic behaviour: search + chat in one round-trip). Set `false` for a
   * **search-only** surface — e.g. a faceted search box that must not incur an
   * LLM call (and its cost/rate-limit) on every query. When disabled,
   * {@link SearchControllerState.chat} stays `null`.
   */
  readonly chat?: boolean;
  /**
   * T709 / §XLV — drive search over `POST /sn/{site}/search/query` with a JSON
   * body and the link-free `STRUCTURED` response, instead of `GET …/search`
   * with a query string. **Defaults to `true`.**
   *
   * <p>This is what makes a filter value containing `& = + # %` or a space
   * impossible to mis-parse: it never touches a query string. Facet, pagination,
   * locale and spell-check navigation all become changes to
   * {@link SearchControllerState.request}.
   *
   * <p>Set `false` for the legacy GET behaviour, where
   * {@link SearchControllerState.data} carries the link-bearing response. The
   * only reason to do so is a consumer that still reads `state.data` — nothing
   * else differs, and `documents` / `groups` / `status` / `error` are identical
   * in both modes. T713: in that mode, render the response's hrefs as real
   * anchors (which is what they are good for — deep-linking, SEO, no-JS);
   * {@link SearchController.navigate} still works but is deprecated and logs a
   * notice, because parsing those hrefs back is the round-trip Block AV removes.
   */
  readonly postNative?: boolean;
}

/**
 * T709 — bridges the legacy GET params onto the POST body. Only used to seed
 * the first request from `initialParams` / `TuringConfig`; after that the
 * request is the source of truth and is never re-derived from a query string.
 *
 * @since 2026.3.4
 */
export function searchParamsToRequest(params: SearchParams): TurSearchRequest {
  return {
    q: params.q || "*",
    page: params.p ? Number(params.p) : 1,
    locale: params._setlocale,
    sort: params.sort,
    fq: params.fq ? [...params.fq] : [],
    targetingRules: params.tr ? [...params.tr] : [],
    prefer: params.prefer?.length ? [...params.prefer] : undefined,
    rows: params.rows ? Number(params.rows) : undefined,
    group: params.group,
    autoCorrectionDisabled: params.nfpr ? params.nfpr !== "0" : undefined,
  };
}

/**
 * T709 — keeps the public `state.params` in step with the request, so a consumer
 * reading it (or building a shareable GET URL from it) still works POST-native.
 *
 * @since 2026.3.4
 */
export function requestToSearchParams(request: TurSearchRequest): SearchParams {
  return {
    q: request.q || "*",
    p: String(request.page ?? 1),
    _setlocale: request.locale,
    sort: request.sort,
    fq: request.fq?.length ? [...request.fq] : undefined,
    tr: request.targetingRules?.length ? [...request.targetingRules] : undefined,
    prefer: request.prefer?.length ? [...request.prefer] : undefined,
    rows: request.rows === undefined ? undefined : String(request.rows),
    group: request.group,
    nfpr: nfprOf(request.autoCorrectionDisabled),
  };
}

/**
 * T1249 — the filter queries of `fq` that belong to a secondary facet: what
 * clearing every filter keeps. A filter's field is what precedes its first `:`.
 */
export function keepSecondaryFilterQueries(
  fq: string[],
  secondaryFacets: TurStructuredFacet[] | undefined,
): string[] {
  const fields = new Set<string>();
  for (const facet of secondaryFacets ?? []) {
    fields.add(facet.name);
    for (const item of facet.items ?? []) fields.add(item.field);
  }
  if (fields.size === 0) return [];
  return fq.filter((filterQuery) => {
    const colon = filterQuery.indexOf(":");
    return colon > 0 && fields.has(filterQuery.slice(0, colon));
  });
}

function nfprOf(autoCorrectionDisabled: boolean | undefined): string | undefined {
  if (autoCorrectionDisabled === undefined) return undefined;
  return autoCorrectionDisabled ? "1" : "0";
}

export function createSearchController(
  client: TuringClient,
  config: TuringConfig,
  initialParams?: Partial<SearchParams>,
  options: SearchControllerOptions = {},
): SearchController {
  const {
    analytics,
    sessionCookieName = TUR_SESSION_DEFAULT_COOKIE_NAME,
    consent = () => true,
    sessionCookie = true,
    abandonment = false,
    chat: chatEnabled = true,
    postNative = true,
  } = options;
  const defaultParams: SearchParams = {
    q: "*",
    p: "1",
    _setlocale: config.locale,
    sort: config.sort ?? "relevance",
    ...initialParams,
  };

  const store = createStore<SearchControllerState>({
    status: "idle",
    data: null,
    structured: null,
    chat: null,
    documents: [],
    groups: [],
    error: null,
    errorProblem: undefined,
    params: defaultParams,
    request: searchParamsToRequest(defaultParams),
  });

  // T462 — stamp the cross-surface session id so search events stitch to a
  // later chat lead (both key off the same `TUR_SESSION` cookie). T1129: the
  // cookie is minted on the first consented event, not at construction, so
  // nothing is stored before the visitor agrees. No-op (null id) outside a
  // browser.
  analytics?.setContext({ site: config.site });
  let sessionStamped = !sessionCookie;

  /** The bus, when consent allows an event now; stamps the session first. */
  function consentedAnalytics(): TuringAnalytics | null {
    if (!analytics || !consent()) return null;
    if (!sessionStamped) {
      sessionStamped = true;
      analytics.setContext({ sessionId: getOrCreateTurSession({ name: sessionCookieName }) ?? undefined });
    }
    return analytics;
  }
  // Last real (non-wildcard) query, for refinement detection.
  let lastNonEmptyQuery: string | null = null;
  // T1155 — the query the bus last reported as a search. A filter, sort, page
  // or locale change on the same `q` is a refinement and reports nothing; a
  // wildcard search clears it, so typing the same term again is a new search.
  let lastReportedQuery: string | null = null;

  // T1130 — one watcher per settled search; a click or the next search
  // replaces it, and it fires at most once.
  let abandonmentOptions: AbandonmentOptions | null = null;
  if (analytics && abandonment) {
    abandonmentOptions = abandonment === true ? {} : abandonment;
  }
  let abandonmentWatcher: AbandonmentWatcher | null = null;
  // Read when the watcher fires, so a refinement can update the count it reports.
  let abandonmentResults = 0;

  function disarmAbandonment(): void {
    abandonmentWatcher?.stop();
    abandonmentWatcher = null;
  }

  function armAbandonment(query: string, results: number): void {
    disarmAbandonment();
    if (!abandonmentOptions) return;
    abandonmentResults = results;
    abandonmentWatcher = createAbandonmentWatcher((reason: AbandonmentReason) => {
      disarmAbandonment();
      consentedAnalytics()?.emit(TURING_ANALYTICS_EVENTS.searchAbandoned, {
        query,
        results: abandonmentResults,
        reason,
      });
    }, abandonmentOptions);
  }

  /** T1155 — a refinement keeps the watcher, with the new count and a fresh idle timer. */
  function refreshAbandonment(results: number): void {
    if (!abandonmentWatcher) return;
    abandonmentResults = results;
    abandonmentWatcher.ping();
  }

  // Monotonic request id — the closure equivalent of `useRef(0)`. A late
  // response from a superseded request is dropped.
  let latestRequestId = 0;
  // T1121 — the request a newer one supersedes is aborted, not just ignored, so
  // a pause in typing does not leave a full search running and downloading.
  let inFlight: AbortController | null = null;

  /** Aborts the request in flight and starts the next one's signal. */
  function nextSignal(): AbortSignal {
    inFlight?.abort();
    inFlight = new AbortController();
    return inFlight.signal;
  }

  /** Emits the canonical search events after a successful result set. */
  function emitSearchEvents(query: string, resultCount: number): void {
    if (!query || query === "*") {
      lastReportedQuery = null;
      return;
    }
    if (query === lastReportedQuery) {
      refreshAbandonment(resultCount);
      return;
    }
    const bus = consentedAnalytics();
    if (!bus) return;
    lastReportedQuery = query;
    if (lastNonEmptyQuery && lastNonEmptyQuery !== query) {
      bus.emit(TURING_ANALYTICS_EVENTS.searchRefined, {
        from: lastNonEmptyQuery,
        to: query,
      });
    }
    bus.emit(TURING_ANALYTICS_EVENTS.search, { query, results: resultCount });
    if (resultCount === 0) {
      bus.emit(TURING_ANALYTICS_EVENTS.searchNoResults, { query });
    }
    lastNonEmptyQuery = query;
    armAbandonment(query, resultCount);
  }

  async function executeSearch(searchParams: SearchParams): Promise<void> {
    if (postNative) {
      return executeRequest(searchParamsToRequest(searchParams));
    }
    const requestId = ++latestRequestId;
    const signal = nextSignal();
    store.setState({ status: "loading", error: null, errorProblem: undefined, params: searchParams });

    try {
      const q = searchParams.q || "*";
      const shouldChat = chatEnabled && q !== "*";

      const [searchResult, chatResult] = await Promise.all([
        fetchSearch(client, config.site, searchParams, { signal }),
        shouldChat
          ? fetchChat(client, config.site, { q, _setlocale: searchParams._setlocale }, { signal })
          : Promise.resolve(null),
      ]);

      if (requestId !== latestRequestId) return;

      const documents = resolveDocuments(searchResult);
      store.setState({
        data: searchResult,
        chat: chatResult,
        documents,
        groups: resolveGroups(searchResult),
        status: "success",
      });

      // T462 — emit the search funnel events. `count` is the total hit count
      // (across pages); fall back to the resolved page when absent.
      const resultCount = searchResult?.queryContext?.count ?? documents.length;
      emitSearchEvents(q, resultCount);
    } catch (err) {
      if (requestId !== latestRequestId) return;
      store.setState({
        error: err instanceof Error ? err.message : "Search failed",
        errorProblem: problemOf(err),
        status: "error",
      });
    }
  }

  /**
   * T709 — the POST-native path. Identical lifecycle to {@link executeSearch}
   * (stale-response guard, parallel chat call, analytics), but the query travels
   * as a JSON body and the response is the link-free shape.
   */
  async function executeRequest(searchRequest: TurSearchRequest): Promise<void> {
    const requestId = ++latestRequestId;
    const signal = nextSignal();
    // T1200 — the opt-out applies to this call only: the request the next
    // toggle starts from never carries it.
    // T1388: and so does its origin, which labels this search alone.
    const { populateMetrics, origin: _origin, ...carried } = searchRequest;
    store.setState({
      status: "loading",
      error: null,
      errorProblem: undefined,
      request: carried,
      params: requestToSearchParams(carried),
    });

    try {
      const q = searchRequest.q || "*";
      const shouldChat = chatEnabled && q !== "*";

      // An aborted call rejects, and the guard below drops it: a newer request
      // already owns the state.
      const [searchResult, chatResult] = await Promise.all([
        postStructuredSearch(client, config.site, searchRequest, { signal }),
        shouldChat
          ? fetchChat(client, config.site, { q, _setlocale: searchRequest.locale }, { signal })
          : Promise.resolve(null),
      ]);

      if (requestId !== latestRequestId) return;

      const documents = resolveDocuments(searchResult);
      store.setState({
        data: null,
        structured: searchResult,
        chat: chatResult,
        documents,
        groups: resolveStructuredGroups(searchResult),
        status: "success",
        // The server echoes the request with every default resolved — adopt it
        // so the next toggle starts from what actually ran, not from what we
        // guessed.
        request: searchResult.request ?? carried,
        params: requestToSearchParams(searchResult.request ?? carried),
      });

      // T1129 — an as-you-type request is not a search the visitor settled on:
      // "work", "works", "workshop" must not report three searches. T1200: nor
      // is one the caller kept out of the search log.
      if (searchRequest.mode !== "instant" && populateMetrics !== false) {
        const resultCount = searchResult?.queryContext?.count ?? documents.length;
        emitSearchEvents(q, resultCount);
      }
    } catch (err) {
      if (requestId !== latestRequestId) return;
      store.setState({
        error: err instanceof Error ? err.message : "Search failed",
        errorProblem: problemOf(err),
        status: "error",
      });
    }
  }

  /** Re-runs the current request with `changes` applied, back on page 1. */
  function patchRequest(changes: Partial<TurSearchRequest>, resetPage = true): Promise<void> {
    const current = store.getState().request;
    return executeRequest({ ...current, ...changes, ...(resetPage ? { page: 1 } : {}) });
  }

  return {
    getState: store.getState,
    setState: store.setState,
    subscribe: store.subscribe,
    search: (p) => executeSearch(p),
    searchRequest: (r) => executeRequest(r),
    searchQuery: (query, options) =>
      postNative
        ? patchRequest({ q: query, mode: options?.mode ?? "standard" })
        : executeSearch({ ...store.getState().params, q: query, p: "1" }),
    // T713 — deprecated calling deprecated, on purpose: `parseHrefToParams` is
    // where the one-time console notice lives, so routing through it keeps the
    // warning exact (one per page) instead of duplicating it here.
    navigate: (href) => executeSearch(parseHrefToParams(href)),
    toggleFacet: (item) =>
      patchRequest({ fq: applyFacetAction(store.getState().request.fq ?? [], item) }),
    clearFacet: (facet) => {
      const clear = new Set(facet.clearFilterQueries ?? facet.selectedFilterQueries ?? []);
      return patchRequest({
        fq: (store.getState().request.fq ?? []).filter((fq) => !clear.has(fq)),
      });
    },
    // T1249 — the secondary facets (the tab the visitor is on) stay selected.
    clearAllFilters: () =>
      patchRequest({
        fq: keepSecondaryFilterQueries(
          store.getState().request.fq ?? [],
          store.getState().structured?.secondaryFacets,
        ),
      }),
    applySpellCheck: (useOriginal = false) => {
      const spellCheck = store.getState().structured?.spellCheck;
      const text = useOriginal ? spellCheck?.originalText : spellCheck?.correctedTextValue;
      if (!text) return Promise.resolve();
      return patchRequest({ q: text, autoCorrectionDisabled: useOriginal });
    },
    changeLocale: (locale) =>
      postNative
        ? patchRequest({ locale })
        : executeSearch({ ...store.getState().params, _setlocale: locale }),
    changeSort: (sort) =>
      postNative
        ? patchRequest({ sort })
        : executeSearch({ ...store.getState().params, sort }),
    goToPage: (page) =>
      postNative
        ? patchRequest({ page }, false)
        : executeSearch({ ...store.getState().params, p: String(page) }),
    trackResultClick: (documentId, position, term) => {
      const params = store.getState().params;
      const query = term ?? params.q ?? "";
      disarmAbandonment();
      // T1156 — consent gates the click report to Turing, not only the event.
      if (!consent()) return;
      // Server CTR (fire-and-forget; swallows its own errors).
      void postClick(client, config.site, {
        term: query,
        documentId,
        position,
        locale: params._setlocale,
      });
      consentedAnalytics()?.emit(TURING_ANALYTICS_EVENTS.searchResultClick, {
        query,
        document_id: documentId,
        position,
      });
    },
  };
}
