import type { TuringCallOptions, TuringClient } from "./client.js";
import { warnDeprecated } from "./deprecation.js";
import { assertOk, emptyBody } from "./errors.js";
import type {
  TurAnswerArtifact,
  TurAnswerCitation,
  TurAnswerFreshnessSource,
  TurAnswerFreshnessVerdict,
  TurAnswerShareView,
  TurAnswerTrace,
  TurChatCitation,
  TurChatConversationMessage,
  TurChatConversationResponse,
  TurChatForm,
  TurChatFormSubmitResponse,
  TurChatGrounding,
  TurChatResponse,
  TurChatSecondOpinion,
  TurChatSource,
  TurChatStreamEvent,
  TurChatToolCall,
  TurClientToolCall,
  TurContentFit,
  TurPersonaOption,
  TurIntent,
  TurLlmContextInfo,
  TurLlmInstance,
  TurLlmVendor,
  TurSearchRequest,
  TurSearchResponse,
  TurFacetToggleTarget,
  TurStructuredSearchResponse,
  TurSearchSuggestions,
  TurSortOption,
  TurSearchInsightReport,
  TurSearchOriginWindow,
  TurClickThroughReport,
  TurClickThroughWindow,
  TurAiCapabilities,
  TurSpellCheck,
  TurRelatedTermSuggestion,
} from "./types.js";

/**
 * Low-level Turing API client functions for the vanilla SDK. Every function
 * takes a {@link TuringClient} as its first argument (the React SDK instead
 * delegated to a global axios instance). Controllers and consumers can also
 * use {@link createTuringApi} to get a `client`-bound object of these methods.
 *
 * <p>Ported from the React SDK's `core/api.ts`: axios `get/post/delete` calls
 * become `client.request`, and the fetch-based SSE helpers (already fetch in
 * the React SDK) read {@code client.baseURL} and {@code client.ensureCsrfToken()}
 * instead of `axios.defaults`.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.1
 */

/**
 * T74 — best-effort browser timezone header. The chat endpoints read
 * {@code X-Timezone} into the analytics cohort (alongside locale from
 * {@code Accept-Language} and device class from {@code User-Agent}) so the
 * scorecard can slice variants by sub-population. Returns an empty object
 * outside a browser / when {@code Intl} can't resolve a zone, so the request
 * is unchanged and the server simply records a {@code null} timezone.
 */
function browserTimezoneHeaders(): Record<string, string> {
  try {
    const tz = Intl.DateTimeFormat().resolvedOptions().timeZone;
    return tz ? { "X-Timezone": tz } : {};
  } catch {
    return {};
  }
}

export interface SearchParams {
  q: string;
  p?: string;
  _setlocale?: string;
  sort?: string;
  fq?: string[];
  tr?: string[];
  nfpr?: string;
  /** Group results by a field value (e.g. "templateName") */
  group?: string;
  /** Number of results per page */
  rows?: string;
  /** T1223 — filter queries every result must match (`fq.and[]`). */
  fqAnd?: string[];
  /** T1223 — filter queries of which a result must match one (`fq.or[]`). */
  fqOr?: string[];
  /** T1223 — how filters on different fields combine (`fq.op`). */
  fqOperator?: "AND" | "OR" | "NONE";
  /** T1223 — how the values of one field combine (`fqi.op`). */
  fqItemOperator?: "AND" | "OR" | "NONE";
  /** T1410 — `field:value` pairs ranked first, never filtered on (`prefer`). */
  prefer?: string[];
}

function buildQueryString(params: SearchParams): string {
  const qs = new URLSearchParams();

  qs.append("q", params.q || "*");
  if (params.p) qs.append("p", params.p);
  if (params._setlocale) qs.append("_setlocale", params._setlocale);
  if (params.sort) qs.append("sort", params.sort);

  for (const v of params.fq ?? []) qs.append("fq[]", v);
  for (const v of params.fqAnd ?? []) qs.append("fq.and[]", v);
  for (const v of params.fqOr ?? []) qs.append("fq.or[]", v);
  if (params.fqOperator) qs.append("fq.op", params.fqOperator);
  if (params.fqItemOperator) qs.append("fqi.op", params.fqItemOperator);
  for (const v of params.tr ?? []) qs.append("tr[]", v);
  for (const v of params.prefer ?? []) qs.append("prefer", v);

  if (params.nfpr) qs.append("nfpr", params.nfpr);
  if (params.group) qs.append("group", params.group);
  if (params.rows) qs.append("rows", params.rows);

  return qs.toString().replaceAll("%5B%5D", "[]");
}

export function fetchSearch(
  client: TuringClient,
  site: string,
  params: SearchParams,
  options: TuringCallOptions = {},
): Promise<TurSearchResponse> {
  return client.get<TurSearchResponse>(`/sn/${site}/search?${buildQueryString(params)}`, {
    signal: options.signal,
  });
}

/**
 * T709 / §XLV — POST-native search: `POST /api/sn/{site}/search/query`.
 *
 * The whole request travels as a JSON body, so a filter value containing
 * `& = + # %` or a space never has to survive a query string. Prefer this over
 * {@link fetchSearch} for anything that toggles facets; the GET form stays for
 * deep-linkable / bookmarkable / no-JS search URLs.
 *
 * **No CSRF priming.** The server lists `/api/sn/**` as CSRF-exempt and
 * `/api/sn/{site}/search/**` as anonymous, so this POST is sent with `csrf: false` —
 * it costs exactly one round-trip, the same as the GET it replaces. Priming
 * `/csrf` here would add a request for nothing.
 *
 * @param request the search request; set `responseFormat: "STRUCTURED"` to get
 *                the link-free {@link TurStructuredSearchResponse} instead.
 * @since 2026.3.4
 */
export function postSearch(
  client: TuringClient,
  site: string,
  request: TurSearchRequest,
  options: TuringCallOptions = {},
): Promise<TurSearchResponse> {
  const { origin, ...body } = request;
  return client.post<TurSearchResponse>(`/sn/${site}/search/query${originQuery(origin)}`, body, {
    csrf: false,
    signal: options.signal,
  });
}

/** T1388 — a search's origin as the query string Turing reads it from (`?origin=404`). */
function originQuery(origin: string | undefined): string {
  return origin ? `?origin=${encodeURIComponent(origin)}` : "";
}

/**
 * T709 / §XLV — POST-native search returning the **link-free** response. Same
 * endpoint as {@link postSearch}, with `responseFormat` forced to
 * `"STRUCTURED"`.
 *
 * @since 2026.3.4
 */
export function postStructuredSearch(
  client: TuringClient,
  site: string,
  request: TurSearchRequest,
  options: TuringCallOptions = {},
): Promise<TurStructuredSearchResponse> {
  const { origin, ...body } = request;
  return client.post<TurStructuredSearchResponse>(
    `/sn/${site}/search/query${originQuery(origin)}`,
    { ...body, responseFormat: "STRUCTURED" },
    { csrf: false, signal: options.signal },
  );
}

/**
 * T709 — applies a facet item's action to a filter-query list, returning a new
 * list. This is the structured replacement for "parse the item's href and
 * re-serialize it": no string is ever split on `&` or `=`.
 *
 * <p>T869 — takes a {@link TurFacetToggleTarget}, so a result's facet chip is as
 * toggleable as a rail item.
 *
 * @since 2026.3.4
 */
export function applyFacetAction(
  filterQueries: readonly string[],
  item: TurFacetToggleTarget,
): string[] {
  switch (item.action) {
    case "REMOVE":
      return filterQueries.filter((fq) => fq !== item.filterQuery);
    case "REPLACE":
      // Single-select field: drop this field's other selections first.
      return [
        ...filterQueries.filter((fq) => !fq.startsWith(`${item.field}:`)),
        item.filterQuery,
      ];
    default:
      return filterQueries.includes(item.filterQuery)
        ? [...filterQueries]
        : [...filterQueries, item.filterQuery];
  }
}

/**
 * Payload for {@link postClick}. The minimum needed to reconstruct CTR is the
 * query that produced the result (`term`) and the document the user opened
 * (`documentId`). `position` is the 1-based rank within the page.
 */
export interface ClickTrackParams {
  readonly term: string;
  readonly documentId: string;
  readonly position: number;
  readonly userId?: string;
  readonly locale?: string;
}

/**
 * Records a click-through on a search result. Fire-and-forget by design —
 * errors are swallowed and surfaced via {@code console.warn}.
 *
 * T1128 — sent with `keepalive`, so the navigation the click starts does not
 * cancel it, and without the CSRF prime: `/click` is public and CSRF-exempt,
 * and a second request is one more thing an unloading page can lose.
 *
 * Server endpoint: {@code POST /api/sn/{site}/click}.
 */
export async function postClick(
  client: TuringClient,
  site: string,
  params: ClickTrackParams,
  options: TuringCallOptions = {},
): Promise<void> {
  try {
    await client.post(`/sn/${site}/click`, params, {
      signal: options.signal,
      csrf: false,
      keepalive: true,
    });
  } catch (error) {
    if (typeof console !== "undefined") {
      console.warn("[Turing] click tracking failed", error);
    }
  }
}

export function fetchChat(
  client: TuringClient,
  site: string,
  params: Pick<SearchParams, "q" | "_setlocale">,
  options: TuringCallOptions = {},
): Promise<TurChatResponse> {
  const qs = new URLSearchParams();
  qs.append("q", params.q);
  if (params._setlocale) qs.append("_setlocale", params._setlocale);
  return client.get<TurChatResponse>(`/sn/${site}/chat?${qs}`, { signal: options.signal });
}

/**
 * Why the chat endpoint is disabled for a site. Mirror of the server-side
 * enum in {@code TurSNSiteGenAiAPI.ChatDisabledReason}.
 */
export type ChatDisabledReason =
  | "NONE"
  | "NO_GENAI"
  | "NO_AGENT"
  | "AGENT_DISABLED"
  | "RAG_DISABLED"
  | "MISSING_LLM"
  | "MISSING_EMBEDDING"
  | "MISSING_STORE"
  /**
   * T790 — the site runs in `VECTORLESS_STRUCTURED` mode (the catalog copilot,
   * which needs neither an embedding model nor a vector store) but no usable
   * default LLM is configured. The vectorless readiness path reports this
   * instead of `MISSING_EMBEDDING` / `MISSING_STORE`.
   */
  | "MISSING_DEFAULT_LLM";

export interface ChatEnabledResponse {
  readonly enabled: boolean;
  readonly reason?: ChatDisabledReason;
  readonly sessionCookieName?: string;
  readonly sessionTtlSeconds?: number;
}

/**
 * Human-readable hint for each {@link ChatDisabledReason} value. Localized to
 * PT-BR by default (the diagnostic is admin-facing).
 */
export const CHAT_DISABLED_HINTS: Readonly<Record<ChatDisabledReason, string>> = {
  NONE: "Chat com IA está disponível",
  NO_GENAI: "Site não tem GenAI configurado no admin do Turing",
  NO_AGENT: "Nenhum AI Agent vinculado a este site no admin do Turing",
  AGENT_DISABLED: "O AI Agent vinculado está desabilitado",
  RAG_DISABLED: "RAG está desabilitado no AI Agent (habilite no admin)",
  MISSING_LLM: "O AI Agent não tem nenhuma instância de LLM configurada",
  MISSING_EMBEDDING: "O AI Agent não tem um modelo de embedding selecionado",
  MISSING_STORE: "O AI Agent não tem um vector store selecionado",
  MISSING_DEFAULT_LLM:
    "Este site responde sem vetores, mas nenhum LLM padrão está configurado",
};

/**
 * Lightweight check whether the site has RAG (Generative AI) enabled.
 *
 * Server endpoint: {@code GET /api/sn/{site}/chat/enabled}.
 */
export function fetchChatEnabled(
  client: TuringClient,
  site: string,
  options: TuringCallOptions = {},
): Promise<ChatEnabledResponse> {
  return client.get<ChatEnabledResponse>(`/sn/${site}/chat/enabled`, { signal: options.signal });
}

export interface PostChatConversationOptions {
  readonly onToken?: (token: string) => void;
  readonly onOptions?: (options: string[]) => void;
  /** Fired when the engine emits a native multi-field form schema (T107). */
  readonly onForm?: (form: TurChatForm) => void;
  /** Fired when the engine emits RAG provenance for the answer (T292). */
  readonly onSources?: (sources: TurChatSource[]) => void;
  /** Fired when the engine emits per-sentence Anthropic citations (T152). */
  readonly onCitations?: (citations: TurChatCitation[]) => void;
  /** Fired when the answer-grounding guardrail flags the answer (T516). */
  readonly onGrounding?: (grounding: TurChatGrounding) => void;
  /** Fired when the cross-vendor second-opinion check returns a verdict (T522). */
  readonly onSecondOpinion?: (secondOpinion: TurChatSecondOpinion) => void;
  /**
   * Fired on each live tool-call lifecycle event (T436): `call` is the just-
   * received `start`/`end`, `all` is the merged-by-`callId` list so far.
   */
  readonly onToolCall?: (call: TurChatToolCall, all: TurChatToolCall[]) => void;
  /** Fired when an OpenAI reasoning model returns its "Why this answer" summary (T178). */
  readonly onReasoning?: (reasoning: string) => void;
  readonly signal?: AbortSignal;
  readonly conversationId?: string;
  readonly flowId?: string;
  /**
   * Forced A/B variant label (T73) — when set, the engine hard-pins this
   * experiment arm regardless of the deterministic hash / bandit / schedule
   * window. Typically sourced from the `?_ab_variant=<label>` URL param for
   * QA + sales demos. Blank/undefined → normal sticky assignment.
   */
  readonly forcedVariant?: string;
  /**
   * T635 — per-request persona ("same question, different eyes"). Validated
   * against the site agent's catalog server-side (unknown → default), so any
   * value here is safe. Blank/undefined → the agent's default voice.
   */
  readonly personaId?: string;
  /**
   * T1086 — scopes the answer to the visitor's current search: field → values,
   * the same shape {@link postNlFilters} returns. Sent as the turn's `filters`.
   */
  readonly filters?: Readonly<Record<string, readonly string[]>>;
  /**
   * T1086 — receives the filters the server read from a list-style question
   * (T1085), ahead of the answer. Passing it asks the server for them
   * (`includeFilters`); without it the event is never sent.
   */
  readonly onFilters?: (filters: TurNLFilters) => void;
  /**
   * T1178 — the indexed id of the document the question is about (the product on
   * the page): its content leads the answer's context and sources, never a filter.
   */
  readonly documentId?: string;
}

/**
 * T1086 — the body of `POST /sn/{site}/chat/conversation`, mirroring the server's
 * `ConversationRequest`. Both SDKs build it with {@link chatConversationBody}, so a
 * field the endpoint gains is added here once instead of in two hand-kept lists.
 */
export interface TurChatConversationRequest {
  readonly messages: readonly TurChatConversationMessage[];
  readonly locale?: string;
  readonly filters?: Readonly<Record<string, readonly string[]>>;
  readonly conversationId?: string;
  readonly flowId?: string;
  readonly forcedVariant?: string;
  readonly personaId?: string;
  readonly includeFilters?: boolean;
  readonly documentId?: string;
}

/** T1086 — the request body for a chat turn, from the call's options. */
export function chatConversationBody(
  messages: readonly TurChatConversationMessage[],
  locale?: string,
  options?: PostChatConversationOptions,
): TurChatConversationRequest {
  return {
    messages,
    locale,
    filters: options?.filters,
    conversationId: options?.conversationId,
    flowId: options?.flowId,
    forcedVariant: options?.forcedVariant,
    personaId: options?.personaId,
    includeFilters: options?.onFilters ? true : undefined,
    documentId: options?.documentId,
  };
}

/** T1086 — parses a `"filters"` SSE event payload (T1085), or `null`. */
export function parseFiltersEvent(content: string): TurNLFilters | null {
  try {
    const parsed = JSON.parse(content) as TurNLFilters;
    return parsed && Array.isArray(parsed.fq) ? parsed : null;
  } catch {
    return null;
  }
}

/** Parses an `"options"` SSE event payload into chip labels, or `null`. */
function parseOptionsEvent(content: string): string[] | null {
  try {
    const parsed = JSON.parse(content) as unknown;
    if (Array.isArray(parsed)) {
      const labels = parsed.filter((s): s is string => typeof s === "string");
      if (labels.length > 0) return labels;
    }
  } catch {
    // ignore malformed payloads
  }
  return null;
}

/** Parses a `"form"` SSE event payload (T107) into a form schema, or `null`. */
function parseFormEvent(content: string): TurChatForm | null {
  try {
    const parsed = JSON.parse(content) as TurChatForm;
    if (parsed && Array.isArray(parsed.fields) && parsed.fields.length > 0) {
      return parsed;
    }
  } catch {
    // ignore malformed payloads
  }
  return null;
}

/** Parses a `"sources"` SSE event payload (T292) into RAG provenance, or `null`. */
function parseSourcesEvent(content: string): TurChatSource[] | null {
  try {
    const parsed = JSON.parse(content) as unknown;
    if (Array.isArray(parsed) && parsed.length > 0) {
      return parsed as TurChatSource[];
    }
  } catch {
    // ignore malformed payloads
  }
  return null;
}

/** Parses a `"grounding"` SSE event payload (T516) into a guardrail verdict, or `null`. */
function parseGroundingEvent(content: string): TurChatGrounding | null {
  try {
    const parsed = JSON.parse(content) as TurChatGrounding;
    if (parsed && typeof parsed.action === "string") {
      return parsed;
    }
  } catch {
    // ignore malformed payloads
  }
  return null;
}

/** Parses a `"secondOpinion"` SSE event payload (T522) into a verdict, or `null`. */
function parseSecondOpinionEvent(content: string): TurChatSecondOpinion | null {
  try {
    const parsed = JSON.parse(content) as TurChatSecondOpinion;
    if (parsed && typeof parsed.agree === "boolean") {
      return parsed;
    }
  } catch {
    // ignore malformed payloads
  }
  return null;
}

/** Parses a `"tool_call"` SSE event payload (T436) into a tool-call lifecycle event, or `null`. */
function parseToolCallEvent(content: string): TurChatToolCall | null {
  try {
    const parsed = JSON.parse(content) as TurChatToolCall;
    if (parsed && typeof parsed.callId === "string" && typeof parsed.name === "string") {
      return parsed;
    }
  } catch {
    // ignore malformed payloads
  }
  return null;
}

/**
 * Upserts a tool-call lifecycle event into the accumulated list by `callId`
 * (T436): a `start` appends a new entry; a matching `end` merges status/duration
 * onto it (keeping the `start`'s `argsSummary`). Returns a new array so callers
 * can treat it immutably.
 */
function mergeToolCall(existing: TurChatToolCall[], event: TurChatToolCall): TurChatToolCall[] {
  const idx = existing.findIndex((c) => c.callId === event.callId);
  if (idx === -1) return [...existing, event];
  const next = [...existing];
  const prev = next[idx];
  next[idx] = {
    ...prev,
    ...event,
    // an `end` event carries no args — keep the digest captured at `start`.
    argsSummary: event.argsSummary ?? prev.argsSummary,
  };
  return next;
}

/** Parses a `"client_tool_call"` SSE event payload (T438), or `null`. */
function parseClientToolCallEvent(content: string): TurClientToolCall | null {
  try {
    const parsed = JSON.parse(content) as TurClientToolCall;
    if (parsed && typeof parsed.callId === "string" && typeof parsed.name === "string") {
      return { callId: parsed.callId, name: parsed.name, args: parsed.args ?? "" };
    }
  } catch {
    // ignore malformed payloads
  }
  return null;
}

/** Parses a `"citations"` SSE event payload (T152) into per-sentence citations, or `null`. */
function parseCitationsEvent(content: string): TurChatCitation[] | null {
  try {
    const parsed = JSON.parse(content) as unknown;
    if (Array.isArray(parsed) && parsed.length > 0) {
      return parsed as TurChatCitation[];
    }
  } catch {
    // ignore malformed payloads
  }
  return null;
}

/** Parses a `"searchSuggestions"` SSE event payload (T490) into the Gemini chips, or `null`. */
function parseSearchSuggestionsEvent(content: string): TurSearchSuggestions | null {
  try {
    const parsed = JSON.parse(content) as TurSearchSuggestions;
    if (parsed && (parsed.renderedContent || (parsed.queries?.length ?? 0) > 0)) {
      return parsed;
    }
  } catch {
    // ignore malformed payloads
  }
  return null;
}

/**
 * Drains a Spring `Flux<ChatResponse>` SSE stream and returns the
 * concatenated assistant text, any chip labels (`type === "options"`), any
 * native multi-field form schema (`type === "form"`, T107), and any RAG
 * provenance (`type === "sources"`, T292) emitted by the chat pipeline.
 */
async function consumeAssistantStream(
  response: Response,
  onToken?: (token: string) => void,
  onOptions?: (options: string[]) => void,
  onForm?: (form: TurChatForm) => void,
  onSources?: (sources: TurChatSource[]) => void,
  onCitations?: (citations: TurChatCitation[]) => void,
  onToolCall?: (call: TurChatToolCall, all: TurChatToolCall[]) => void,
  onReasoning?: (reasoning: string) => void,
  onGrounding?: (grounding: TurChatGrounding) => void,
  onSecondOpinion?: (secondOpinion: TurChatSecondOpinion) => void,
  onFilters?: (filters: TurNLFilters) => void,
): Promise<{
  text: string;
  options: string[];
  form?: TurChatForm;
  sources?: TurChatSource[];
  citations?: TurChatCitation[];
  searchSuggestions?: TurSearchSuggestions;
  reasoning?: string;
  toolCalls?: TurChatToolCall[];
  clientToolCall?: TurClientToolCall;
  grounding?: TurChatGrounding;
  secondOpinion?: TurChatSecondOpinion;
}> {
  if (!response.body) {
    throw emptyBody(response.url, "Chat response");
  }
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let aggregated = "";
  let optionLabels: string[] = [];
  let form: TurChatForm | undefined;
  let sources: TurChatSource[] | undefined;
  let citations: TurChatCitation[] | undefined;
  let searchSuggestions: TurSearchSuggestions | undefined;
  let reasoning: string | undefined;
  let toolCalls: TurChatToolCall[] = [];
  let clientToolCall: TurClientToolCall | undefined;
  let grounding: TurChatGrounding | undefined;
  let secondOpinion: TurChatSecondOpinion | undefined;

  /** Handle a non-token structured event; returns true when it was one. */
  function handleStructuredEvent(parsed: TurChatStreamEvent): boolean {
    if (parsed.type === "options") {
      const labels = parseOptionsEvent(parsed.content);
      if (labels) {
        optionLabels = labels;
        onOptions?.(labels);
      }
      return true;
    }
    if (parsed.type === "form") {
      const parsedForm = parseFormEvent(parsed.content);
      if (parsedForm) {
        form = parsedForm;
        onForm?.(parsedForm);
      }
      return true;
    }
    if (parsed.type === "sources") {
      const parsedSources = parseSourcesEvent(parsed.content);
      if (parsedSources) {
        sources = parsedSources;
        onSources?.(parsedSources);
      }
      return true;
    }
    if (parsed.type === "citations") {
      const parsedCitations = parseCitationsEvent(parsed.content);
      if (parsedCitations) {
        citations = parsedCitations;
        onCitations?.(parsedCitations);
      }
      return true;
    }
    if (parsed.type === "searchSuggestions") {
      const parsedSuggestions = parseSearchSuggestionsEvent(parsed.content);
      if (parsedSuggestions) {
        searchSuggestions = parsedSuggestions;
      }
      return true;
    }
    if (parsed.type === "reasoning") {
      // T178 — the reasoning summary is plain text (one or more parts joined
      // server-side); accumulate in case the backend emits more than one event.
      if (parsed.content) {
        reasoning = (reasoning ?? "") + parsed.content;
        onReasoning?.(reasoning);
      }
      return true;
    }
    if (parsed.type === "tool_call") {
      const parsedCall = parseToolCallEvent(parsed.content);
      if (parsedCall) {
        toolCalls = mergeToolCall(toolCalls, parsedCall);
        onToolCall?.(parsedCall, toolCalls);
      }
      return true;
    }
    if (parsed.type === "client_tool_call") {
      const parsedClientCall = parseClientToolCallEvent(parsed.content);
      if (parsedClientCall) {
        clientToolCall = parsedClientCall;
      }
      return true;
    }
    if (parsed.type === "grounding") {
      const parsedGrounding = parseGroundingEvent(parsed.content);
      if (parsedGrounding) {
        grounding = parsedGrounding;
        onGrounding?.(parsedGrounding);
      }
      return true;
    }
    if (parsed.type === "secondOpinion") {
      const parsedSecondOpinion = parseSecondOpinionEvent(parsed.content);
      if (parsedSecondOpinion) {
        secondOpinion = parsedSecondOpinion;
        onSecondOpinion?.(parsedSecondOpinion);
      }
      return true;
    }
    if (parsed.type === "filters") {
      // T1086 — never answer text, even when nobody listens for it.
      const parsedFilters = parseFiltersEvent(parsed.content);
      if (parsedFilters) {
        onFilters?.(parsedFilters);
      }
      return true;
    }
    return false;
  }

  function consumeLine(line: string) {
    if (!line.startsWith("data:")) return;
    const jsonStr = line.slice(5).trim();
    if (!jsonStr) return;
    let parsed: TurChatStreamEvent;
    try {
      parsed = JSON.parse(jsonStr) as TurChatStreamEvent;
    } catch {
      // Skip malformed JSON chunks (e.g. heartbeat comments)
      return;
    }
    if (handleStructuredEvent(parsed)) return;
    // Default to text — treat unknown/absent `type` as a token event.
    if (parsed.content) {
      aggregated += parsed.content;
      onToken?.(parsed.content);
    }
  }

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const lines = buffer.split("\n");
      buffer = lines.pop() ?? "";
      for (const line of lines) consumeLine(line);
    }
    if (buffer) consumeLine(buffer);
  } finally {
    reader.releaseLock();
  }
  return {
    text: aggregated,
    options: optionLabels,
    form,
    sources,
    citations,
    searchSuggestions,
    reasoning,
    toolCalls: toolCalls.length > 0 ? toolCalls : undefined,
    clientToolCall,
    grounding,
    secondOpinion,
  };
}

/**
 * Conversational RAG: sends the full message history to the site's GenAI chat
 * (`POST /sn/{site}/chat/conversation`) and consumes the SSE stream.
 */
export async function postChatConversation(
  client: TuringClient,
  site: string,
  messages: TurChatConversationMessage[],
  locale?: string,
  options?: PostChatConversationOptions,
): Promise<TurChatConversationResponse> {
  const response = await client.fetchRaw(`/sn/${site}/chat/conversation`, {
    method: "POST",
    headers: {
      Accept: "text/event-stream",
      "Content-Type": "application/json",
      ...browserTimezoneHeaders(),
    },
    body: JSON.stringify(chatConversationBody(messages, locale, options)),
    signal: options?.signal,
  });

  await assertOk(response);

  const {
    text,
    options: chipOptions,
    form,
    sources,
    citations,
    searchSuggestions,
    reasoning,
    toolCalls,
    clientToolCall,
    grounding,
    secondOpinion,
  } = await consumeAssistantStream(
    response,
    options?.onToken,
    options?.onOptions,
    options?.onForm,
    options?.onSources,
    options?.onCitations,
    options?.onToolCall,
    options?.onReasoning,
    options?.onGrounding,
    options?.onSecondOpinion,
    options?.onFilters,
  );
  return {
    role: "assistant",
    content: text,
    options: chipOptions,
    form,
    sources,
    citations,
    searchSuggestions,
    reasoning,
    toolCalls,
    clientToolCall,
    grounding,
    secondOpinion,
  };
}

export interface PostAgentChatOptions {
  readonly onToken?: (token: string) => void;
  readonly onOptions?: (options: string[]) => void;
  /** Fired when the engine emits a native multi-field form schema (T107). */
  readonly onForm?: (form: TurChatForm) => void;
  /** Fired when the engine emits RAG provenance for the answer (T292). */
  readonly onSources?: (sources: TurChatSource[]) => void;
  /** Fired when the engine emits per-sentence Anthropic citations (T152). */
  readonly onCitations?: (citations: TurChatCitation[]) => void;
  /** Fired when the answer-grounding guardrail flags the answer (T516). */
  readonly onGrounding?: (grounding: TurChatGrounding) => void;
  /** Fired when the cross-vendor second-opinion check returns a verdict (T522). */
  readonly onSecondOpinion?: (secondOpinion: TurChatSecondOpinion) => void;
  /**
   * Fired on each live tool-call lifecycle event (T436): `call` is the just-
   * received `start`/`end`, `all` is the merged-by-`callId` list so far.
   */
  readonly onToolCall?: (call: TurChatToolCall, all: TurChatToolCall[]) => void;
  /** Fired when an OpenAI reasoning model returns its "Why this answer" summary (T178). */
  readonly onReasoning?: (reasoning: string) => void;
  readonly signal?: AbortSignal;
  readonly conversationId?: string;
  readonly flowId?: string;
  /**
   * Forced A/B variant label (T73) — hard-pins this experiment arm for QA +
   * sales demos, bypassing the deterministic hash / bandit / schedule window.
   * Typically sourced from the `?_ab_variant=<label>` URL param.
   */
  readonly forcedVariant?: string;
  /**
   * Skill-mode pin (T325) — selects a single skill (by id or name) for this
   * turn so the agent operates that one skill as a distinct "mode/flow",
   * instead of offering the full enabled skill set for progressive disclosure.
   * Blank/undefined keeps the legacy all-skills behaviour.
   */
  readonly selectedSkillId?: string;
  /** Optional file attachments — switches the request to multipart/form-data. */
  readonly files?: ReadonlyArray<File>;
}

/**
 * Streams a turn through an explicit AI Agent
 * (`POST /v2/ai-agent/{agentId}/chat`).
 */
export async function postAgentChat(
  client: TuringClient,
  agentId: string,
  llmInstanceId: string,
  messages: TurChatConversationMessage[],
  options?: PostAgentChatOptions,
): Promise<TurChatConversationResponse> {
  const requestPayload = {
    llmInstanceId,
    messages,
    conversationId: options?.conversationId,
    flowId: options?.flowId,
    forcedVariant: options?.forcedVariant,
    selectedSkillId: options?.selectedSkillId,
  };

  const headers: Record<string, string> = {
    Accept: "text/event-stream",
    ...browserTimezoneHeaders(),
  };
  let body: BodyInit;
  if (options?.files && options.files.length > 0) {
    const form = new FormData();
    form.append(
      "request",
      new Blob([JSON.stringify(requestPayload)], { type: "application/json" }),
    );
    for (const file of options.files) form.append("files", file);
    body = form;
    // FormData → browser sets multipart Content-Type + boundary.
  } else {
    headers["Content-Type"] = "application/json";
    body = JSON.stringify(requestPayload);
  }

  const response = await client.fetchRaw(`/v2/ai-agent/${agentId}/chat`, {
    method: "POST",
    headers,
    body,
    signal: options?.signal,
  });

  await assertOk(response);

  const {
    text,
    options: chipOptions,
    form,
    sources,
    citations,
    searchSuggestions,
    reasoning,
    toolCalls,
    clientToolCall,
    grounding,
    secondOpinion,
  } = await consumeAssistantStream(
    response,
    options?.onToken,
    options?.onOptions,
    options?.onForm,
    options?.onSources,
    options?.onCitations,
    options?.onToolCall,
    options?.onReasoning,
    options?.onGrounding,
    options?.onSecondOpinion,
  );
  return {
    role: "assistant",
    content: text,
    options: chipOptions,
    form,
    sources,
    citations,
    searchSuggestions,
    reasoning,
    toolCalls,
    clientToolCall,
    grounding,
    secondOpinion,
  };
}

/**
 * Options for {@link postPersonaChat}. A persona chat turn is deliberately
 * stateless (Block AI / §XXXII.1) — there is no conversation/flow/variant/skill
 * knob, only the streaming callbacks, an abort signal and optional attachments.
 */
export interface PostPersonaChatOptions {
  readonly onToken?: (token: string) => void;
  readonly onOptions?: (options: string[]) => void;
  /** Fired when the engine emits a native multi-field form schema (T107). */
  readonly onForm?: (form: TurChatForm) => void;
  /** Fired when the engine emits RAG provenance for the answer (T292). */
  readonly onSources?: (sources: TurChatSource[]) => void;
  /** Fired when the engine emits per-sentence Anthropic citations (T152). */
  readonly onCitations?: (citations: TurChatCitation[]) => void;
  /** Fired when the answer-grounding guardrail flags the answer (T516). */
  readonly onGrounding?: (grounding: TurChatGrounding) => void;
  /** Fired when the cross-vendor second-opinion check returns a verdict (T522). */
  readonly onSecondOpinion?: (secondOpinion: TurChatSecondOpinion) => void;
  /** Fired on each live tool-call lifecycle event (T436). */
  readonly onToolCall?: (call: TurChatToolCall, all: TurChatToolCall[]) => void;
  /** Fired when an OpenAI reasoning model returns its "Why this answer" summary (T178). */
  readonly onReasoning?: (reasoning: string) => void;
  readonly signal?: AbortSignal;
  /** Optional file attachments — switches the request to multipart/form-data. */
  readonly files?: ReadonlyArray<File>;
}

/**
 * Block AI / §XXXII.2 (T579) — talk directly to a persona
 * (`POST /v2/persona/{personaId}/chat`). Mirrors {@link postAgentChat} exactly;
 * only the URL and the (leaner, stateless) request payload differ. The whole
 * SSE-consume path is shared.
 */
export async function postPersonaChat(
  client: TuringClient,
  personaId: string,
  llmInstanceId: string,
  messages: TurChatConversationMessage[],
  options?: PostPersonaChatOptions,
): Promise<TurChatConversationResponse> {
  const requestPayload = { llmInstanceId, messages };

  const headers: Record<string, string> = {
    Accept: "text/event-stream",
    ...browserTimezoneHeaders(),
  };
  let body: BodyInit;
  if (options?.files && options.files.length > 0) {
    const form = new FormData();
    form.append(
      "request",
      new Blob([JSON.stringify(requestPayload)], { type: "application/json" }),
    );
    for (const file of options.files) form.append("files", file);
    body = form;
    // FormData → browser sets multipart Content-Type + boundary.
  } else {
    headers["Content-Type"] = "application/json";
    body = JSON.stringify(requestPayload);
  }

  const response = await client.fetchRaw(`/v2/persona/${personaId}/chat`, {
    method: "POST",
    headers,
    body,
    signal: options?.signal,
  });

  await assertOk(response);

  const {
    text,
    options: chipOptions,
    form,
    sources,
    citations,
    searchSuggestions,
    reasoning,
    toolCalls,
    clientToolCall,
    grounding,
    secondOpinion,
  } = await consumeAssistantStream(
    response,
    options?.onToken,
    options?.onOptions,
    options?.onForm,
    options?.onSources,
    options?.onCitations,
    options?.onToolCall,
    options?.onReasoning,
    options?.onGrounding,
    options?.onSecondOpinion,
  );
  return {
    role: "assistant",
    content: text,
    options: chipOptions,
    form,
    sources,
    citations,
    searchSuggestions,
    reasoning,
    toolCalls,
    clientToolCall,
    grounding,
    secondOpinion,
  };
}

export interface PostClientToolResultOptions {
  readonly onToken?: (token: string) => void;
  readonly onOptions?: (options: string[]) => void;
  readonly onForm?: (form: TurChatForm) => void;
  readonly onSources?: (sources: TurChatSource[]) => void;
  readonly onCitations?: (citations: TurChatCitation[]) => void;
  /** Fired when the answer-grounding guardrail flags the answer (T516). */
  readonly onGrounding?: (grounding: TurChatGrounding) => void;
  /** Fired when the cross-vendor second-opinion check returns a verdict (T522). */
  readonly onSecondOpinion?: (secondOpinion: TurChatSecondOpinion) => void;
  readonly onToolCall?: (call: TurChatToolCall, all: TurChatToolCall[]) => void;
  /** Fired when an OpenAI reasoning model returns its "Why this answer" summary (T178). */
  readonly onReasoning?: (reasoning: string) => void;
  readonly signal?: AbortSignal;
}

export interface ClientToolResultBody {
  readonly conversationId: string;
  readonly callId: string;
  /** The tool's return value (any JSON). Omit when reporting an `error`. */
  readonly result?: unknown;
  /** Client-side failure message fed back to the agent as the tool result. */
  readonly error?: string;
}

/**
 * T438 — resumes a turn parked on a frontend ("client") tool by POSTing the
 * browser's result to `POST /v2/chat/client-tool-result` and consuming the
 * continuation SSE. Returns the same shape as a chat turn, so the continuation
 * may itself park again on another client tool (chained round-trips).
 */
export async function postClientToolResult(
  client: TuringClient,
  body: ClientToolResultBody,
  options?: PostClientToolResultOptions,
): Promise<TurChatConversationResponse> {
  const response = await client.fetchRaw(`/v2/chat/client-tool-result`, {
    method: "POST",
    headers: {
      Accept: "text/event-stream",
      "Content-Type": "application/json",
    },
    body: JSON.stringify(body),
    signal: options?.signal,
  });

  await assertOk(response);

  const {
    text,
    options: chipOptions,
    form,
    sources,
    citations,
    searchSuggestions,
    reasoning,
    toolCalls,
    clientToolCall,
    grounding,
    secondOpinion,
  } = await consumeAssistantStream(
    response,
    options?.onToken,
    options?.onOptions,
    options?.onForm,
    options?.onSources,
    options?.onCitations,
    options?.onToolCall,
    options?.onReasoning,
    options?.onGrounding,
    options?.onSecondOpinion,
  );
  return {
    role: "assistant",
    content: text,
    options: chipOptions,
    form,
    sources,
    citations,
    searchSuggestions,
    reasoning,
    toolCalls,
    clientToolCall,
    grounding,
    secondOpinion,
  };
}

/**
 * T107 — submit a native multi-field {@code formCapture} form. Writes every
 * `values` entry to its named slot and advances the conversation past the
 * satisfied form node. Server endpoint: `POST /sn/{site}/chat/form-submit`.
 */
export function postSiteFormSubmit(
  client: TuringClient,
  site: string,
  conversationId: string,
  values: Record<string, string>,
  nodeId?: string,
  options: TuringCallOptions = {},
): Promise<TurChatFormSubmitResponse> {
  return client.post<TurChatFormSubmitResponse>(`/sn/${site}/chat/form-submit`, {
    conversationId,
    nodeId,
    values,
  }, { signal: options.signal });
}

export interface PostLlmChatOptions {
  readonly onToken?: (token: string) => void;
  readonly signal?: AbortSignal;
  readonly files?: ReadonlyArray<File>;
}

/**
 * Streams a turn against an explicit {@code TurLLMInstance} with no agent, no
 * site, and no chat-flow context — {@code POST /v2/llm/{id}/chat}.
 */
export async function postLlmChat(
  client: TuringClient,
  llmInstanceId: string,
  messages: TurChatConversationMessage[],
  options?: PostLlmChatOptions,
): Promise<TurChatConversationResponse> {
  const headers: Record<string, string> = { Accept: "text/event-stream" };
  let body: BodyInit;
  if (options?.files && options.files.length > 0) {
    const form = new FormData();
    form.append(
      "request",
      new Blob([JSON.stringify({ messages })], { type: "application/json" }),
    );
    for (const file of options.files) form.append("files", file);
    body = form;
  } else {
    headers["Content-Type"] = "application/json";
    body = JSON.stringify({ messages });
  }

  const response = await client.fetchRaw(`/v2/llm/${llmInstanceId}/chat`, {
    method: "POST",
    headers,
    body,
    signal: options?.signal,
  });

  await assertOk(response);

  const { text } = await consumeAssistantStream(response, options?.onToken);
  return { role: "assistant", content: text, options: [] };
}

export interface PostSemanticChatOptions {
  readonly onToken?: (token: string) => void;
  readonly signal?: AbortSignal;
}

/**
 * T404 — streams a turn against an explicit {@code TurLLMInstance} running the
 * Semantic Navigation tool set (list_sites / get_site_fields / search_site /
 * catalog_search + any MCP tools) — "talk to the index" without configuring a
 * full AI Agent. Server endpoint: {@code POST /v2/llm/{id}/semantic-chat}.
 *
 * <p>Unlike {@link postLlmChat} this endpoint consumes JSON only (no multipart
 * attachments) — the model reaches content through tool calls, not uploads.
 * The SSE stream reuses the same `data:` envelope, so {@link
 * consumeAssistantStream} parses it unchanged.
 */
export async function postSemanticChat(
  client: TuringClient,
  llmInstanceId: string,
  messages: TurChatConversationMessage[],
  options?: PostSemanticChatOptions,
): Promise<TurChatConversationResponse> {
  const response = await client.fetchRaw(`/v2/llm/${llmInstanceId}/semantic-chat`, {
    method: "POST",
    headers: {
      Accept: "text/event-stream",
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ messages }),
    signal: options?.signal,
  });

  await assertOk(response);

  const { text } = await consumeAssistantStream(response, options?.onToken);
  return { role: "assistant", content: text, options: [] };
}

/**
 * Drops every chat-flow runtime state for {@code conversationId} on the site's
 * agent. Use to wire a "New chat" button on public search UIs.
 *
 * @returns number of state rows the server deleted (0 when nothing matched).
 */
export async function deleteSiteConversationState(
  client: TuringClient,
  site: string,
  conversationId: string,
  options: TuringCallOptions = {},
): Promise<number> {
  const params = new URLSearchParams({ conversationId });
  const data = await client.del<number>(
    `/sn/${site}/chat/conversation-state?${params}`,
    { signal: options.signal },
  );
  return typeof data === "number" ? data : 0;
}

/**
 * Drops the runtime state of {@code (conversationId, flowId)} on the agent
 * endpoint.
 */
export async function deleteAgentFlowState(
  client: TuringClient,
  agentId: string,
  flowId: string,
  conversationId: string,
  options: TuringCallOptions = {},
): Promise<boolean> {
  const params = new URLSearchParams({ flowId, conversationId });
  const data = await client.del<boolean>(
    `/v2/ai-agent/${agentId}/chat-flow-state?${params}`,
    { signal: options.signal },
  );
  return data === true;
}

/**
 * Fetches the curated list of enabled Intents for the site's AI agent.
 * Returns an empty array when the site has no agent or no enabled intents.
 */
export function fetchIntents(
  client: TuringClient,
  site: string,
  options: TuringCallOptions = {},
): Promise<TurIntent[]> {
  return client.get<TurIntent[]>(`/sn/${site}/chat/intents`, { signal: options.signal });
}

/**
 * Slots captured during a chat session, returned as a single flat map keyed
 * by slot name.
 */
export interface TurChatSessionSlots {
  readonly conversationId: string;
  readonly slots: Readonly<Record<string, string>>;
}

/**
 * T63 — a slot-stream delta from {@code GET /chat/slots/stream/delta}. The
 * first event is a {@code snapshot:true} carrying the whole map in
 * {@code added}; subsequent events are incremental ({@code added}/{@code updated}
 * upserts, {@code removed} deletes). The SSE multiplexer applies these to a
 * running map so consumers still receive full {@link TurChatSessionSlots}
 * snapshots.
 */
export interface TurChatSessionSlotsDelta {
  readonly conversationId: string;
  readonly snapshot: boolean;
  readonly added: Readonly<Record<string, string>>;
  readonly updated: Readonly<Record<string, string>>;
  readonly removed: readonly string[];
}

/**
 * T113 — a single artifact in an agent's per-conversation workspace, as
 * advertised on the workspace SSE bus. Carries <b>metadata only</b>: follow
 * {@link signedUrl} to download the bytes (a time-limited, HMAC-signed
 * {@code /api/v2/workspace/file} link). {@code contentType} / {@code signedUrl}
 * are {@code null} only transiently, never for a {@code put}.
 */
export interface TurWorkspaceArtifact {
  readonly key: string;
  readonly contentType: string | null;
  readonly size: number;
  readonly signedUrl: string | null;
}

/**
 * T113 — one workspace mutation from {@code GET /chat/workspace/stream}. The
 * server emits one per blob write/delete; the SSE multiplexer folds these into
 * a running artifact map and surfaces full {@link TurWorkspaceArtifacts}
 * snapshots to consumers (so a sidebar just renders {@code artifacts}).
 */
export interface TurWorkspaceEvent {
  readonly conversationId: string;
  readonly event: "put" | "delete";
  readonly key: string;
  readonly contentType: string | null;
  readonly size: number;
  readonly signedUrl: string | null;
}

/**
 * T113 — the reconstructed full list of artifacts in a conversation's
 * workspace, surfaced by the workspace SSE multiplexer after applying each
 * {@link TurWorkspaceEvent}. Sorted by key for stable rendering.
 */
export interface TurWorkspaceArtifacts {
  readonly conversationId: string;
  readonly artifacts: readonly TurWorkspaceArtifact[];
}

/**
 * Reads the slots captured during the conversation from the site's RAG
 * endpoint.
 *
 * Server endpoint: {@code GET /api/sn/{site}/chat/slots?conversationId=...}.
 */
export function fetchSiteChatSlots(
  client: TuringClient,
  site: string,
  conversationId: string,
  options: TuringCallOptions = {},
): Promise<TurChatSessionSlots> {
  const qs = new URLSearchParams({ conversationId });
  return client.get<TurChatSessionSlots>(`/sn/${site}/chat/slots?${qs}`, {
    signal: options.signal,
  });
}

/**
 * Reads the slots captured during the conversation from the agent endpoint.
 *
 * Server endpoint: {@code GET /api/v2/ai-agent/{agentId}/chat-slots?conversationId=...}.
 */
export function fetchAgentChatSlots(
  client: TuringClient,
  agentId: string,
  conversationId: string,
  options: TuringCallOptions = {},
): Promise<TurChatSessionSlots> {
  const qs = new URLSearchParams({ conversationId });
  return client.get<TurChatSessionSlots>(`/v2/ai-agent/${agentId}/chat-slots?${qs}`, {
    signal: options.signal,
  });
}

export interface TurChatSlotWriteResponse {
  readonly updatedStates: number;
}

/**
 * Writes a single slot on the current conversation through the site's GenAI
 * endpoint.
 *
 * Server endpoint: {@code POST /api/sn/{site}/chat/slots}.
 */
export async function postSiteChatSlot(
  client: TuringClient,
  site: string,
  conversationId: string,
  name: string,
  value: string,
  options: TuringCallOptions = {},
): Promise<TurChatSlotWriteResponse> {
  const data = await client.post<TurChatSlotWriteResponse>(
    `/sn/${site}/chat/slots`,
    { conversationId, name, value },
    { signal: options.signal },
  );
  return data ?? { updatedStates: 0 };
}

export interface TurChatSlotExtractResponse {
  readonly extracted: Readonly<Record<string, string | null>>;
  readonly slotsWritten: number;
  readonly extractedTextChars: number;
  /**
   * T102 — per-slot model confidence in `[0,1]`, present only when the request
   * passed `confidence: true`. Slots below {@link LOW_CONFIDENCE_THRESHOLD}
   * are worth flagging for human review.
   */
  readonly confidences?: Readonly<Record<string, number>>;
  /** Set when the server short-circuited (site/agent missing). */
  readonly error?: string | null;
}

/**
 * T102 — UI convention: a per-field confidence below this is "low" and should
 * be surfaced to the user (e.g. an inline warning to double-check the value).
 */
export const LOW_CONFIDENCE_THRESHOLD = 0.7;

/** Optional toggles for the slot-extract endpoints. */
export interface SlotExtractOptions extends TuringCallOptions {
  /** T102 — ask the model for a `{value, confidence}` per slot (populates `confidences`). */
  readonly confidence?: boolean;
  /**
   * T103 — send PDF/DOCX as a raw binary to the agent's LLM (native file
   * understanding, preserves tables/layout) instead of server-side Tika text
   * extraction. Requires the agent's provider to support document input
   * (Anthropic / Gemini / OpenAI); falls back to Tika on failure.
   */
  readonly nativeBinary?: boolean;
}

/**
 * Uploads a document (PDF / DOCX / TXT / RTF / HTML) or an image of a document
 * (PNG / JPEG / GIF / WebP — e.g. a phone-photo of a CV) and asks the server to
 * extract values for the requested slots using the agent's configured LLM.
 * Image uploads are routed to the agent's vision model server-side; no client
 * change is needed beyond passing the image File.
 *
 * Server endpoint: {@code POST /api/sn/{site}/chat/slot-extract}.
 */
export async function postSiteSlotExtract(
  client: TuringClient,
  site: string,
  file: File,
  conversationId: string,
  slotNames?: ReadonlyArray<string>,
  options?: SlotExtractOptions,
): Promise<TurChatSlotExtractResponse> {
  const form = new FormData();
  form.append("file", file);
  form.append("conversationId", conversationId);
  if (slotNames && slotNames.length > 0) {
    form.append("slotNames", slotNames.join(","));
  }
  if (options?.confidence) {
    form.append("confidence", "true");
  }
  if (options?.nativeBinary) {
    form.append("nativeBinary", "true");
  }
  const data = await client.post<TurChatSlotExtractResponse>(
    `/sn/${site}/chat/slot-extract`,
    form,
    { signal: options?.signal },
  );
  return data ?? { extracted: {}, slotsWritten: 0, extractedTextChars: 0 };
}

/**
 * Uploads several documents at once and asks the server to reason ACROSS them
 * to fill the requested slots — e.g. a CV + a job description producing a
 * synthesised `skill_gap` slot. Text and image documents may be mixed. A single
 * file behaves exactly like {@link postSiteSlotExtract}.
 *
 * Server endpoint: {@code POST /api/sn/{site}/chat/slot-extract-multi}.
 */
export async function postSiteSlotExtractMulti(
  client: TuringClient,
  site: string,
  files: ReadonlyArray<File>,
  conversationId: string,
  slotNames?: ReadonlyArray<string>,
  options?: SlotExtractOptions,
): Promise<TurChatSlotExtractResponse> {
  const form = new FormData();
  for (const file of files) {
    form.append("files", file);
  }
  form.append("conversationId", conversationId);
  if (slotNames && slotNames.length > 0) {
    form.append("slotNames", slotNames.join(","));
  }
  if (options?.confidence) {
    form.append("confidence", "true");
  }
  if (options?.nativeBinary) {
    form.append("nativeBinary", "true");
  }
  const data = await client.post<TurChatSlotExtractResponse>(
    `/sn/${site}/chat/slot-extract-multi`,
    form,
    { signal: options?.signal },
  );
  return data ?? { extracted: {}, slotsWritten: 0, extractedTextChars: 0 };
}

export interface TurChatConversationState {
  readonly conversationId: string;
  readonly flowId: string | null;
  readonly flowName: string | null;
  readonly currentNodeId: string | null;
  readonly guardrailMethod: string | null;
  readonly experimentKey: string | null;
  readonly variantLabel: string | null;
  /** T121 — parked-reason label when the leaf cursor sits on a suspend node. */
  readonly suspendedReason?: string | null;
  /**
   * T461 — the active persona id resolved for this conversation (the
   * `__activePersonaId` flow variable), or `null` when none is active. Used by
   * the analytics bus to stamp `persona_id` for GA4 A/B attribution.
   */
  readonly personaId?: string | null;
}

/**
 * Lightweight read of the conversation's flow state.
 *
 * Server endpoint: {@code GET /api/sn/{site}/chat/state?conversationId=...}.
 */
export function fetchSiteChatState(
  client: TuringClient,
  site: string,
  conversationId: string,
  options: TuringCallOptions = {},
): Promise<TurChatConversationState> {
  const qs = new URLSearchParams({ conversationId });
  return client.get<TurChatConversationState>(`/sn/${site}/chat/state?${qs}`, {
    signal: options.signal,
  });
}

export type TurChatHandoffChannel =
  | "whatsapp"
  | "email"
  | "sms"
  | "telegram"
  | "slack";

export interface TurChatHandoffResponse {
  readonly url: string | null;
  readonly transcript: string | null;
  readonly slotsIncluded: number;
  readonly error?: string | null;
}

/**
 * Builds a channel-specific handoff deep link carrying the conversation
 * context.
 *
 * Server endpoint: {@code POST /api/sn/{site}/chat/handoff}.
 */
export async function postSiteHandoff(
  client: TuringClient,
  site: string,
  params: {
    readonly conversationId: string;
    readonly channel: TurChatHandoffChannel;
    readonly destination: string;
    readonly intro?: string;
    readonly slotsToInclude?: ReadonlyArray<string>;
  },
  options: TuringCallOptions = {},
): Promise<TurChatHandoffResponse> {
  const data = await client.post<TurChatHandoffResponse>(
    `/sn/${site}/chat/handoff`,
    {
      conversationId: params.conversationId,
      channel: params.channel,
      destination: params.destination,
      intro: params.intro,
      slotsToInclude: params.slotsToInclude,
    },
    { signal: options.signal },
  );
  return data ?? { url: null, transcript: null, slotsIncluded: 0 };
}

export interface TurChatFlowSelectResponse {
  readonly success: boolean;
  readonly pinnedFlowId: string | null;
  readonly pinnedFlowName: string | null;
  readonly reason: string | null;
}

/**
 * Pins a specific chat-flow for the conversation, overriding the LLM trigger
 * router. {@code flow} resolves by UUID first, then by case-insensitive name.
 *
 * Server endpoint: {@code POST /api/sn/{site}/chat/flow-select}.
 */
export async function postSiteFlowSelect(
  client: TuringClient,
  site: string,
  conversationId: string,
  flow: string,
  personaId?: string,
  options: TuringCallOptions = {},
): Promise<TurChatFlowSelectResponse> {
  const data = await client.post<TurChatFlowSelectResponse>(
    `/sn/${site}/chat/flow-select`,
    // T635 — an optional persona is seeded into the pinned flow (validated
    // against the site agent's catalog server-side).
    { conversationId, flow, personaId },
    { signal: options.signal },
  );
  return (
    data ?? {
      success: false,
      pinnedFlowId: null,
      pinnedFlowName: null,
      reason: "empty response",
    }
  );
}

/**
 * T635 / §XXVII.4 — "validate this content as persona X". Evaluates arbitrary
 * text against a persona from the site agent's catalog and returns a structured
 * content-fit verdict (fit %, what does/doesn't fit, flagged spans + rewrites).
 *
 * The persona must be an <em>audience</em>-usable member of the site's effective
 * agent catalog; anything else is a 404 server-side. The text is hard-capped
 * (12 000 chars → 413) — it's an LLM-cost surface — and rate-limited on the demo
 * host, so keep submissions short.
 *
 * Server endpoint: {@code POST /api/sn/{site}/persona/{personaId}/content-fit}.
 */
export async function fetchPersonaContentFit(
  client: TuringClient,
  site: string,
  personaId: string,
  content: string,
  sourceName?: string,
  options: TuringCallOptions = {},
): Promise<TurContentFit> {
  const path = `/sn/${site}/persona/${personaId}/content-fit`;
  const data = await client.post<TurContentFit>(path, { content, sourceName }, {
    signal: options.signal,
  });
  if (!data) {
    // T1005 — a 2xx with an empty body is the same decision for a caller as a
    // stream with no readable body, so it throws the same type rather than a
    // plain Error whose only signal is its wording.
    throw emptyBody(`${client.baseURL}${path}`, "Content-fit response");
  }
  return data;
}

/**
 * T1143 — the audience personas the site's content-fit endpoint accepts, ordered
 * by name, so a client can offer them (e.g. through `TuringPersonaPicker`). Every
 * id returned is one {@link fetchPersonaContentFit} accepts: the server reads both
 * from the same resolution of the site's effective agent. A site with no agent
 * answers an empty list. No model is called.
 *
 * Server endpoint: {@code GET /api/sn/{site}/personas}.
 */
export async function fetchSitePersonas(
  client: TuringClient,
  site: string,
  options: TuringCallOptions = {},
): Promise<TurPersonaOption[]> {
  const data = await client.get<TurPersonaOption[]>(`/sn/${site}/personas`, { signal: options.signal });
  return data ?? [];
}

/**
 * Lists the LLM instances visible to the current session. Secured behind
 * {@code ROLE_ADMIN}/{@code LLM_VIEW} — anonymous callers get 401/403.
 *
 * Server endpoint: {@code GET /api/llm}.
 */
export function fetchLlmInstances(
  client: TuringClient,
  options: TuringCallOptions = {},
): Promise<TurLlmInstance[]> {
  return client.get<TurLlmInstance[]>(`/llm`, { signal: options.signal });
}

/**
 * Probes the configured context window for a given LLM instance.
 *
 * Server endpoint: {@code GET /api/v2/llm/{id}/chat/context-info}.
 */
export function fetchLlmContextInfo(
  client: TuringClient,
  llmInstanceId: string,
  options: TuringCallOptions = {},
): Promise<TurLlmContextInfo> {
  return client.get<TurLlmContextInfo>(`/v2/llm/${llmInstanceId}/chat/context-info`, {
    signal: options.signal,
  });
}

/**
 * Like {@link fetchLlmContextInfo} but scoped to an AI Agent.
 *
 * Server endpoint:
 * {@code GET /api/v2/ai-agent/{agentId}/chat/context-info?llmInstanceId=...}.
 */
export function fetchAgentContextInfo(
  client: TuringClient,
  agentId: string,
  llmInstanceId: string,
  options: TuringCallOptions = {},
): Promise<TurLlmContextInfo> {
  const qs = new URLSearchParams({ llmInstanceId });
  return client.get<TurLlmContextInfo>(
    `/v2/ai-agent/${agentId}/chat/context-info?${qs}`,
    { signal: options.signal },
  );
}

export function fetchAutoComplete(
  client: TuringClient,
  site: string,
  params: SearchParams,
  options: TuringCallOptions = {},
): Promise<string[]> {
  return client.get<string[]>(`/sn/${site}/ac?${buildQueryString(params)}`, {
    signal: options.signal,
  });
}

export function fetchSortOptions(
  client: TuringClient,
  site: string,
  options: TuringCallOptions = {},
): Promise<TurSortOption[]> {
  return client.get<TurSortOption[]>(`/sn/${site}/search/sort-options`, { signal: options.signal });
}

// ── T1123: AI capabilities ─────────────────────────────────────────────────

/**
 * Which AI features the site can use (chat, answer, natural-language filters,
 * copilot, vector similarity, summaries), each with `enabled` and a `reason`.
 * Read from configuration: no model is called, so it is cheap to ask on every
 * page load before showing an AI block.
 *
 * Server endpoint: {@code GET /api/sn/{site}/ai/capabilities}.
 */
export function fetchAiCapabilities(
  client: TuringClient,
  site: string,
  options: TuringCallOptions = {},
): Promise<TurAiCapabilities> {
  return client.get<TurAiCapabilities>(`/sn/${site}/ai/capabilities`, { signal: options.signal });
}

// ── T1119: Search insights ─────────────────────────────────────────────────

function insightQuery(window: TurClickThroughWindow & { origin?: string }): string {
  const params = new URLSearchParams();
  if (window.origin) params.set("origin", window.origin);
  if (window.period) params.set("period", window.period);
  if (window.from) params.set("from", window.from);
  if (window.to) params.set("to", window.to);
  if (window.locale) params.set("locale", window.locale);
  if (window.rows !== undefined) params.set("rows", String(window.rows));
  const qs = params.toString();
  return qs ? `?${qs}` : "";
}

/**
 * The queries that found nothing every time they ran, most searched first.
 * An admin call: the client needs an `apiKey` (or a session). Takes the
 * site's **id**, like the other metrics endpoints.
 *
 * Server endpoint: {@code GET /api/sn/{siteId}/metrics/failed-searches}.
 */
export function fetchFailedSearches(
  client: TuringClient,
  siteId: string,
  window: TurSearchOriginWindow = {},
  options: TuringCallOptions = {},
): Promise<TurSearchInsightReport> {
  return client.get<TurSearchInsightReport>(
    `/sn/${encodeURIComponent(siteId)}/metrics/failed-searches` + insightQuery(window),
    { signal: options.signal },
  );
}

/**
 * The queries searched often that find little (an average under 3 results):
 * what to write next. Same window and key as {@link fetchFailedSearches}.
 *
 * Server endpoint: {@code GET /api/sn/{siteId}/metrics/content-gaps}.
 */
export function fetchContentGaps(
  client: TuringClient,
  siteId: string,
  window: TurSearchOriginWindow = {},
  options: TuringCallOptions = {},
): Promise<TurSearchInsightReport> {
  return client.get<TurSearchInsightReport>(
    `/sn/${encodeURIComponent(siteId)}/metrics/content-gaps` + insightQuery(window),
    { signal: options.signal },
  );
}

/**
 * T1388 — every query searched in the window, how often and what it found on
 * average, most searched first. With `origin`, only the searches a page started
 * with that tag: a 404 page's, with and without results, are the redirects a site
 * still needs. Same key as {@link fetchFailedSearches}; Turing 2026.3.8 or later.
 *
 * Server endpoint: {@code GET /api/sn/{siteId}/metrics/searched-terms}.
 */
export function fetchSearchedTerms(
  client: TuringClient,
  siteId: string,
  window: TurSearchOriginWindow = {},
  options: TuringCallOptions = {},
): Promise<TurSearchInsightReport> {
  return client.get<TurSearchInsightReport>(
    `/sn/${encodeURIComponent(siteId)}/metrics/searched-terms` + insightQuery(window),
    { signal: options.signal },
  );
}

/**
 * T1131 — click-through rates read back from the clicks {@link postClick}
 * records: per term, searches, clicks, clicks per search and the mean clicked
 * position, plus the terms whose results were found but never opened. Same
 * window and key as {@link fetchFailedSearches}, with an optional `locale`.
 *
 * Server endpoint: {@code GET /api/sn/{siteId}/metrics/clicks}.
 */
export function fetchClickThrough(
  client: TuringClient,
  siteId: string,
  window: TurClickThroughWindow = {},
  options: TuringCallOptions = {},
): Promise<TurClickThroughReport> {
  return client.get<TurClickThroughReport>(
    `/sn/${encodeURIComponent(siteId)}/metrics/clicks` + insightQuery(window),
    { signal: options.signal },
  );
}

// ── T400: Similar documents ────────────────────────────────────────────────

/**
 * Strategy for {@link fetchSimilar}: {@code VECTOR} (semantic / embedding
 * neighbours) or {@code MLT} (lexical "more like this"). Omit to let the server
 * auto-select based on the site's configured engine.
 */
export type TurSimilarMode = "VECTOR" | "MLT";

/**
 * T384 — one related document returned by {@link fetchSimilar} (server
 * {@code TurSESimilarResult}). Lightweight by design: render the link directly
 * or hydrate the full document via a follow-up search if needed.
 */
export interface TurSimilarResult {
  readonly id: string;
  readonly title: string;
  readonly type: string;
  readonly url: string;
  /**
   * T1409: the document's image, from the site's default image field (`image` when it names
   * none). Absent when the document has none, or from a Turing before 2026.3.8.
   */
  readonly image?: string | null;
  /** T1409: the document's summary, from the site's default description field (`abstract`). */
  readonly excerpt?: string | null;
}

export interface FetchSimilarParams {
  /** Seed document id to find neighbours for. */
  readonly id: string;
  /** Max results to return (server caps at 50; default 10). */
  readonly rows?: number;
  /** Locale override (e.g. {@code "en_US"}); omit to use the site default. */
  readonly locale?: string;
  /** Force {@code VECTOR} or {@code MLT}; omit for server auto-selection. */
  readonly mode?: TurSimilarMode;
  /**
   * T1132 — filter queries ({@code field:value}) the neighbours must match, with
   * the search's semantics: e.g. {@code ["type:post"]} keeps a post's related
   * posts. Applied inside the similarity query, so {@code rows} counts what
   * passes; a filtered request is answered by the lexical (MLT) query.
   */
  readonly fq?: readonly string[];
  /** T1235 — filter queries every neighbour must match (`fq.and[]`). */
  readonly fqAnd?: readonly string[];
  /** T1235 — filter queries of which a neighbour must match one (`fq.or[]`). */
  readonly fqOr?: readonly string[];
  /** T1235 — how filters on different fields combine (`fq.op`). */
  readonly fqOperator?: "AND" | "OR" | "NONE";
  /**
   * T1235 — how the values of one field combine (`fqi.op`): `"OR"` with
   * `fq: ["site_key:a", "site_key:b"]` asks for neighbours from either site.
   */
  readonly fqItemOperator?: "AND" | "OR" | "NONE";
}

/**
 * T1239 — the JSON body {@link fetchSimilar} sends: the params with every
 * absent field left out, so the server applies its own defaults.
 */
export function similarRequestBody(params: FetchSimilarParams): Record<string, unknown> {
  const body: Record<string, unknown> = { id: params.id };
  if (params.rows != null) body.rows = params.rows;
  if (params.locale) body.locale = params.locale;
  if (params.mode) body.mode = params.mode;
  if (params.fq?.length) body.fq = [...params.fq];
  if (params.fqAnd?.length) body.fqAnd = [...params.fqAnd];
  if (params.fqOr?.length) body.fqOr = [...params.fqOr];
  if (params.fqOperator) body.fqOperator = params.fqOperator;
  if (params.fqItemOperator) body.fqItemOperator = params.fqItemOperator;
  return body;
}

/**
 * T400 — fetches documents similar to a seed document. Powers a "related" /
 * "you may also like" rail next to a result or detail page with one call.
 *
 * T1239 — sent as `POST /sn/{site}/search/similar/query` with a JSON body, the
 * way {@link postSearch} sends a search, so a scope of several sites and filters
 * never has to survive a query string. Like search, the POST needs no CSRF token.
 */
export function fetchSimilar(
  client: TuringClient,
  site: string,
  params: FetchSimilarParams,
  options: TuringCallOptions = {},
): Promise<TurSimilarResult[]> {
  return client.post<TurSimilarResult[]>(
    `/sn/${site}/search/similar/query`,
    similarRequestBody(params),
    { csrf: false, signal: options.signal },
  );
}

/**
 * T1077 — reads stored documents by id, whole: every stored field, not
 * highlighted or shortened, in the order asked (ids the site does not hold are
 * dropped). Several ids fetch several candidates in one call; the server answers
 * 404 (a {@link TuringHttpError}) when none of them is on the site.
 *
 * Server endpoint: {@code GET /api/sn/{site}/search/document?id=...}.
 */
export function fetchStoredDocuments(
  client: TuringClient,
  site: string,
  ids: readonly string[],
  locale?: string,
  options: TuringCallOptions = {},
): Promise<Record<string, unknown>[]> {
  const qs = new URLSearchParams();
  for (const id of ids) qs.append("id", id);
  if (locale) qs.append("_setlocale", locale);
  return client.get<Record<string, unknown>[]>(`/sn/${site}/search/document?${qs}`, {
    signal: options.signal,
  });
}

// ── T1085: natural-language filters ─────────────────────────────────────────

/** T1085 — one field's filter read from a natural-language request. */
export interface TurNLFilter {
  readonly field: string;
  /** Values as the site indexes them; empty for a range. */
  readonly values: readonly string[];
  readonly rangeStart: string | null;
  readonly rangeEnd: string | null;
  /** The words of the request each value or bound was read from. */
  readonly sourceWords: readonly string[];
  /** 1 when every value appears in the request, lower when it was inferred. */
  readonly confidence: number;
  /** False when the engine could not list the field's values to check them. */
  readonly grounded: boolean;
}

/**
 * T1085 — a value the parser proposed that is not a filter. T1421 — `EMPTIES_PERIOD`
 * arrives only in the chat's filters event: a grounded value the answer left out
 * because, with it, the question's period held no document.
 */
export interface TurNLDroppedFilter {
  readonly field: string;
  readonly value: string;
  readonly reason: "UNKNOWN_FIELD" | "NOT_IN_SITE" | "EMPTIES_PERIOD";
}

/** T1085 — response of {@link postNlFilters}. */
export interface TurNLFilters {
  /** False when no LLM can parse; `q` is then the request itself. */
  readonly available: boolean;
  readonly text: string;
  /** What is left to match as free text. */
  readonly q: string;
  readonly filters: readonly TurNLFilter[];
  /** Filter queries as the search API takes them (`fq`). */
  readonly fq: readonly string[];
  readonly dropped: readonly TurNLDroppedFilter[];
}

/**
 * T1085 — turns a visitor's description ("part-time near the subway in Sao
 * Paulo") into the `q` and `fq` of the site's own search, each value checked
 * against the values the site holds. Pass the result to {@link postSearch} to
 * show the ranked, faceted page for it.
 *
 * Server endpoint: {@code POST /api/sn/{site}/nl-filters}.
 */
export function postNlFilters(
  client: TuringClient,
  site: string,
  text: string,
  locale?: string,
  options: TurNLFiltersOptions = {},
): Promise<TurNLFilters> {
  const body = options.filters ? { text, locale, filters: options.filters } : { text, locale };
  return client.post<TurNLFilters>(`/sn/${site}/nl-filters`, body, {
    csrf: false,
    signal: options.signal,
  });
}

/** T1213 — the options of {@link postNlFilters}. */
export interface TurNLFiltersOptions extends TuringCallOptions {
  /**
   * T1213 — field → accepted values: each filter is checked only against the
   * values these documents hold (e.g. `{ site_key: ["a"] }` on a shared SN site).
   */
  readonly filters?: Readonly<Record<string, readonly string[]>>;
}

// ── T1159: Plan-to-kit copilot ──────────────────────────────────────────────

/** T1159 — what to do with a product whose availability field reads unavailable. */
export type TurCatalogKitAvailability = "MARK" | "DROP";

/** T1159 — the request of {@link postCopilotKit}; every field but `plan` is optional. */
export interface TurCatalogKitRequest {
  /** The shopper's plan, in their words ("two days crossing the mountains in July"). */
  readonly plan: string;
  readonly locale?: string;
  /** How many needs to name (1-8, default 5). */
  readonly maxGaps?: number;
  /** Products per need (1-6, default 3). */
  readonly perGap?: number;
  /** The product field that says whether it can be bought. */
  readonly availabilityField?: string;
  /** `MARK` (default) keeps an unavailable product with `available: false`; `DROP` leaves it out. */
  readonly availability?: TurCatalogKitAvailability;
  /** T1167 — the document types that count as a guide on this site; none, no guides. */
  readonly guideTypes?: readonly string[];
  /**
   * T1175 — the document types that count as a product on this site: when given,
   * only a document of one of them is staged. None, any document not a guide is.
   */
  readonly productTypes?: readonly string[];
  /**
   * T1213 — field → accepted values every read of the kit stays inside, e.g.
   * `{ site_key: ["a"] }` on an SN site several sites share.
   */
  readonly filters?: Readonly<Record<string, readonly string[]>>;
}

/** T1167 — a guide the plan retrieved: the site's own advice, cited beside the stages. */
export interface TurCatalogKitGuide {
  readonly rank: number;
  readonly id: string;
  readonly title: string;
  readonly url?: string | null;
  readonly score?: number | null;
}

/** T1159 — a staged product: a catalog result, never one the model named. */
export interface TurCatalogKitProduct {
  readonly rank: number;
  readonly id: string;
  readonly title: string;
  readonly url?: string | null;
  readonly score?: number | null;
  /** This product's own attributes (`key: value; …`), the ones matching the need first. */
  readonly reason?: string | null;
  /** Set only when an availability field was named and the product has it. */
  readonly available?: boolean | null;
}

/** T1159 — one need the plan implies, with the products that fill it. */
export interface TurCatalogKitStage {
  readonly gap: string;
  readonly reason?: string | null;
  readonly query: string;
  readonly products: readonly TurCatalogKitProduct[];
}

/** T1159 — response of {@link postCopilotKit}. */
export interface TurCatalogKitResult {
  readonly summary?: string | null;
  readonly stages: readonly TurCatalogKitStage[];
  /** Needs the catalog had no product for. */
  readonly unfilled: readonly string[];
  /** T1167 — up to two guides of a requested type; empty without `guideTypes`. */
  readonly guides?: readonly TurCatalogKitGuide[];
  /** Set when no kit could be built (no default LLM, unknown site, empty plan). */
  readonly error?: string | null;
}

/**
 * T1159 — turns a described plan into a staged kit: the needs it implies, each
 * with the catalog products retrieval found for it. One LLM call names the
 * needs; every product comes from the site's own search, so no id or price is
 * the model's. Its availability is the copilot's (`GET /sn/{site}/copilot/available`).
 *
 * Server endpoint: {@code POST /api/sn/{site}/copilot/kit}.
 */
export function postCopilotKit(
  client: TuringClient,
  site: string,
  request: TurCatalogKitRequest,
  options: TuringCallOptions = {},
): Promise<TurCatalogKitResult> {
  return client.post<TurCatalogKitResult>(`/sn/${site}/copilot/kit`, request, {
    csrf: false,
    signal: options.signal,
  });
}

// ── T1178: Catalog copilot ──────────────────────────────────────────────────

/**
 * T1178 — one cited catalog result from the copilot: `rank` is the `[n]` the
 * answer cites, `url` links the source when present.
 */
export interface TurCatalogCitation {
  readonly rank: number;
  readonly id: string;
  readonly title?: string | null;
  readonly url?: string | null;
  readonly score?: number | null;
  readonly rankingExplanation?: Record<string, unknown> | null;
  /** T1212 — the document's indexed `type` (a product, a guide), `null` when it has none. */
  readonly type?: string | null;
}

/** T1178 — the request of {@link postCopilot}; only `messages` is required. */
export interface TurCatalogCopilotRequest {
  /** The conversation so far; the latest user turn drives retrieval. */
  readonly messages: readonly TurChatConversationMessage[];
  readonly locale?: string;
  /**
   * The indexed id of the document the question is about (the product on the
   * page): answered about first and always cited, never a filter. An id the site
   * does not hold is ignored.
   */
  readonly documentId?: string;
  /**
   * T1213 — field → accepted values every read of the answer stays inside (the
   * pinned document included), e.g. `{ site_key: ["a"] }` on a shared SN site.
   */
  readonly filters?: Readonly<Record<string, readonly string[]>>;
}

/**
 * T1178 — response of {@link postCopilot}: a grounded `answer` and the
 * `citations` it is built from. `available` is `false` (with `error`) when the
 * copilot cannot run.
 */
export interface TurCatalogCopilotResult {
  readonly available: boolean;
  readonly answer?: string | null;
  readonly citations: readonly TurCatalogCitation[];
  readonly groundedQuerySummary?: string | null;
  readonly totalHits: number;
  readonly error?: string | null;
}

/**
 * T1178 — answers a (possibly multi-turn) catalog conversation grounded in the
 * site's index, every claim cited. Gate it on `GET /sn/{site}/copilot/available`.
 *
 * Server endpoint: {@code POST /api/sn/{site}/copilot}.
 */
export function postCopilot(
  client: TuringClient,
  site: string,
  request: TurCatalogCopilotRequest,
  options: TuringCallOptions = {},
): Promise<TurCatalogCopilotResult> {
  return client.post<TurCatalogCopilotResult>(`/sn/${site}/copilot`, request, {
    csrf: false,
    signal: options.signal,
  });
}

// ── T401: Multimodal slot-upload + flow resume ──────────────────────────────

/**
 * T64 — response of {@link postSiteSlotUpload}. The uploaded artifact is stored
 * via the configured storage backend; {@link url} is a signed link to download
 * it. When {@code vision} was requested, {@link visionExtracted} carries the
 * scalar slots the vision LLM filled.
 */
export interface TurChatSlotUploadResponse {
  readonly slotName: string;
  readonly slotType: string;
  readonly objectName: string;
  readonly url: string;
  readonly contentType: string;
  readonly size: number;
  readonly visionExtracted: Readonly<Record<string, string>>;
  readonly visionSlotsWritten: number;
  readonly error?: string | null;
}

export interface PostSlotUploadOptions extends TuringCallOptions {
  /** Run a vision LLM over an image to fill scalar slots (T64). */
  readonly vision?: boolean;
  /** Scalar slot names to fill via vision when {@link vision} is on. */
  readonly visionSlotNames?: ReadonlyArray<string>;
}

/**
 * T401 — uploads an IMAGE / AUDIO / FILE to a multimodal slot (T64's
 * {@code POST /sn/{site}/chat/slot-upload}). The slot holds the storage URL;
 * with {@code vision} the server also runs a vision LLM to extract scalar
 * values into the named slots.
 */
export async function postSiteSlotUpload(
  client: TuringClient,
  site: string,
  conversationId: string,
  slotName: string,
  file: File,
  options?: PostSlotUploadOptions,
): Promise<TurChatSlotUploadResponse> {
  const form = new FormData();
  form.append("file", file);
  form.append("conversationId", conversationId);
  form.append("slotName", slotName);
  if (options?.vision) form.append("vision", "true");
  if (options?.visionSlotNames && options.visionSlotNames.length > 0) {
    form.append("visionSlotNames", options.visionSlotNames.join(","));
  }
  const data = await client.post<TurChatSlotUploadResponse>(
    `/sn/${site}/chat/slot-upload`,
    form,
    { signal: options?.signal },
  );
  return (
    data ?? {
      slotName,
      slotType: "",
      objectName: "",
      url: "",
      contentType: "",
      size: 0,
      visionExtracted: {},
      visionSlotsWritten: 0,
      error: "empty response",
    }
  );
}

/**
 * T121 — response of {@link postSiteChatResume}. {@link wasParked} is
 * {@code false} when the conversation had no suspended flow to resume.
 */
export interface TurChatResumeResponse {
  readonly resumed: number;
  readonly wasParked: boolean;
  readonly error?: string | null;
}

/**
 * T401 — resumes a conversation parked at a suspend node
 * ({@code POST /sn/{site}/chat/resume}), optionally applying {@code slotUpdates}
 * before advancing past the suspend point.
 */
export async function postSiteChatResume(
  client: TuringClient,
  site: string,
  conversationId: string,
  slotUpdates?: Readonly<Record<string, string>>,
  resumeReason?: string,
  options: TuringCallOptions = {},
): Promise<TurChatResumeResponse> {
  const data = await client.post<TurChatResumeResponse>(`/sn/${site}/chat/resume`, {
    conversationId,
    slotUpdates,
    resumeReason,
  }, { signal: options.signal });
  return data ?? { resumed: 0, wasParked: false, error: "empty response" };
}

// ── T402: Spell-check ───────────────────────────────────────────────────────

/**
 * T402 — fetches "did you mean" corrections for a query
 * ({@code GET /sn/{site}/{locale}/spell-check?q=...}). Returns the same
 * {@link TurSpellCheck} shape the search bean embeds, so a search box can render
 * a correction prompt without parsing the full search response.
 */
export function fetchSpellCheck(
  client: TuringClient,
  site: string,
  locale: string,
  q: string,
  options: TuringCallOptions = {},
): Promise<TurSpellCheck> {
  const qs = new URLSearchParams({ q });
  return client.get<TurSpellCheck>(`/sn/${site}/${locale}/spell-check?${qs}`, {
    signal: options.signal,
  });
}

// ── T678: Related-concept suggestions (microthesaurus RT links) ─────────────

/**
 * T678 — fetches controlled-vocabulary "related concepts" for a query
 * ({@code GET /sn/{site}/{locale}/related-terms?q=...}). For each thesaurus term
 * recognised in the query it returns the labels of its {@code RELATED} (RT)
 * neighbours, so a search box can offer "you may also be interested in" chips
 * alongside the spell-check "did you mean" prompt. Empty for an opted-out site or
 * a query that mentions no thesaurus term.
 */
export function fetchRelatedTerms(
  client: TuringClient,
  site: string,
  locale: string,
  q: string,
  options: TuringCallOptions = {},
): Promise<TurRelatedTermSuggestion[]> {
  const qs = new URLSearchParams({ q });
  return client.get<TurRelatedTermSuggestion[]>(
    `/sn/${site}/${locale}/related-terms?${qs}`,
    { signal: options.signal },
  );
}

// ── T403: Elasticsearch-compatible DSL search ───────────────────────────────

/**
 * T403 — a structured Elasticsearch-compatible query body for {@link dslSearch}
 * ({@code POST /sn/{site}/_search}). Mirrors the server {@code TurDslQueryRequest}:
 * {@code query} (match / bool / term / range …), pagination ({@code from} /
 * {@code size}), {@code sort}, {@code _source} projection, {@code highlight},
 * {@code aggs}, {@code post_filter}, and {@code min_score}. Extra ES keys pass
 * through unchanged.
 */
export interface TurDslSearchRequest {
  query?: Record<string, unknown>;
  from?: number;
  size?: number;
  sort?: unknown[];
  _source?: unknown;
  highlight?: Record<string, unknown>;
  aggs?: Record<string, unknown>;
  post_filter?: Record<string, unknown>;
  min_score?: number;
  [key: string]: unknown;
}

/** One document hit in a {@link TurDslSearchResponse}. */
export interface TurDslSearchHit {
  readonly _id: string;
  readonly _score?: number | null;
  readonly _source: Record<string, unknown>;
  readonly highlight?: Record<string, string[]>;
  readonly fields?: Record<string, unknown>;
}

/**
 * T403 — Elasticsearch-compatible response of {@link dslSearch} (server
 * {@code TurDslSearchResponse}). {@code aggregations} / {@code suggest} are left
 * loosely typed because their shape depends on the aggregation/suggester used.
 */
export interface TurDslSearchResponse {
  readonly took: number;
  readonly timed_out: boolean;
  readonly hits: {
    readonly total: { value: number; relation: string };
    readonly max_score?: number | null;
    readonly hits: TurDslSearchHit[];
  };
  readonly aggregations?: Record<string, unknown>;
  readonly suggest?: Record<string, unknown>;
}

/**
 * T403 — runs a structured Elasticsearch-compatible query against a site
 * ({@code POST /sn/{site}/_search}). For power users building bool/filter/aggs
 * queries from JS without the facet-param layer.
 */
export function dslSearch(
  client: TuringClient,
  site: string,
  request: TurDslSearchRequest,
  locale = "en",
  options: TuringCallOptions = {},
): Promise<TurDslSearchResponse> {
  const qs = new URLSearchParams({ locale });
  return client.post<TurDslSearchResponse>(`/sn/${site}/_search?${qs}`, request, {
    signal: options.signal,
  });
}

/**
 * T403 — runs a raw Solr-style DSL query ({@code POST /sn/{site}/query}) and
 * returns the parsed JSON response verbatim. Lower-level than {@link dslSearch};
 * the {@code locale} is required by this endpoint.
 */
export function dslQuery(
  client: TuringClient,
  site: string,
  query: Record<string, unknown> | string,
  locale: string,
  options: TuringCallOptions = {},
): Promise<unknown> {
  const qs = new URLSearchParams({ locale });
  const body = typeof query === "string" ? query : JSON.stringify(query);
  return client.post<unknown>(`/sn/${site}/query?${qs}`, body, {
    headers: { "Content-Type": "application/json" },
    signal: options.signal,
  });
}

// ── T405: Platform discovery helpers ────────────────────────────────────────

/**
 * T405 — public platform identity from {@code GET /discovery} (server
 * {@code TurAPIBean}): product name, multi-tenancy / auth topology, and the
 * available OAuth providers. Lets a generic embed discover its environment.
 */
export interface TurDiscoveryInfo {
  readonly product: string;
  readonly multiTenant: boolean;
  readonly keycloak: boolean;
  readonly authThirdparty: boolean;
  readonly selfRegistration: boolean;
  readonly oauth2Providers: string[];
}

/**
 * T405 — which platform capabilities are on, from {@code GET /features} (server
 * {@code FeaturesResponse}). A widget reads this to hide features the backend
 * has disabled (e.g. storage-backed assets, RAG, skills).
 */
export interface TurFeaturesInfo {
  readonly storageEnabled: boolean;
  readonly ragEnabled: boolean;
  readonly gitServerEnabled: boolean;
  readonly marketplaceEnabled: boolean;
  readonly seInstanceReadOnly: boolean;
  readonly skillsEnabled: boolean;
  readonly tenancyEnabled: boolean;
  readonly platformAdmin: boolean;
  readonly loggingEngine: string;
}

/** T405 — a supported system locale from {@code GET /locale} (server {@code TurLocale}). */
export interface TurSystemLocale {
  readonly initials: string;
  readonly en: string;
  readonly pt: string;
}

/**
 * T405 — result of {@link postSummary} (server
 * {@code TurLlmSummaryService.SummaryResult}). The cached AI summary plus
 * whether the caller may force a regenerate.
 */
export interface TurSummaryResult {
  readonly success: boolean;
  readonly error: string | null;
  readonly content: string;
  readonly canRegenerate: boolean;
}

/** T405 — platform identity / auth topology. Server: {@code GET /api/discovery}. */
export function fetchDiscovery(
  client: TuringClient,
  options: TuringCallOptions = {},
): Promise<TurDiscoveryInfo> {
  return client.get<TurDiscoveryInfo>(`/discovery`, { signal: options.signal });
}

/** T405 — enabled platform capabilities. Server: {@code GET /api/features}. */
export function fetchFeatures(
  client: TuringClient,
  options: TuringCallOptions = {},
): Promise<TurFeaturesInfo> {
  return client.get<TurFeaturesInfo>(`/features`, { signal: options.signal });
}

/** T405 — supported system locales. Server: {@code GET /api/locale}. */
export function fetchSystemLocales(
  client: TuringClient,
  options: TuringCallOptions = {},
): Promise<TurSystemLocale[]> {
  return client.get<TurSystemLocale[]>(`/locale`, { signal: options.signal });
}

/** T405 — configured LLM vendors. Server: {@code GET /api/llm/vendor}. */
export function fetchLlmVendors(
  client: TuringClient,
  options: TuringCallOptions = {},
): Promise<TurLlmVendor[]> {
  return client.get<TurLlmVendor[]>(`/llm/vendor`, { signal: options.signal });
}

/**
 * T405 — generates (or returns a cached) LLM summary for arbitrary data
 * ({@code POST /api/v2/summary}). {@code regenerate} bypasses the cache;
 * {@code site} (T1150) is the SN site name the call's spend is recorded against.
 */
export async function postSummary(
  client: TuringClient,
  params: {
    readonly cacheKey: string;
    readonly data: string;
    readonly systemPrompt?: string;
    readonly regenerate?: boolean;
    readonly site?: string;
  },
  options: TuringCallOptions = {},
): Promise<TurSummaryResult> {
  const path = params.regenerate ? `/v2/summary?regenerate=true` : `/v2/summary`;
  const data = await client.post<TurSummaryResult>(path, {
    cacheKey: params.cacheKey,
    data: params.data,
    systemPrompt: params.systemPrompt,
    site: params.site,
  }, { signal: options.signal });
  return data ?? { success: false, error: "empty response", content: "", canRegenerate: false };
}

/**
 * Parses an href link from the Turing API (e.g. facet link, pagination link)
 * into a SearchParams object that can be used to re-execute a search.
 *
 * @deprecated T713 / §XLV — this is the query-string round-trip Block AV exists
 *   to remove: the server serializes a URL, this parses it back, and the caller
 *   re-serializes it, so a value containing `&`, `=`, `+`, `#`, `%` or a space
 *   survives only because every hop encodes correctly. Request
 *   `responseFormat: "STRUCTURED"` and drive the next request from
 *   {@link applyFacetAction} / `toggleFacet` / `goToPage` / `applySpellCheck`
 *   instead — a JSON body has no query-string grammar, so the bug class is
 *   impossible rather than merely handled. **Scheduled for removal in the next
 *   major.** The server-rendered links themselves are *not* deprecated: they
 *   stay for deep-linkable, SEO-crawlable and no-JS pages.
 */
export function parseHrefToParams(href: string): SearchParams {
  warnDeprecated(
    "parseHrefToParams",
    "parseHrefToParams / navigate(href) parse a server URL back into params; removed in the " +
      "next major. Use the STRUCTURED response: toggleFacet, goToPage, applySpellCheck.",
  );
  return parseHrefToParamsInternal(href);
}

/** The actual parse, with no notice — the deprecated entry points share it. */
function parseHrefToParamsInternal(href: string): SearchParams {
  const qs = href.includes("?") ? href.split("?")[1] : href;
  const usp = new URLSearchParams(qs);

  const fq: string[] = [];
  const tr: string[] = [];

  usp.getAll("fq").forEach((v) => fq.push(v));
  usp.getAll("fq[]").forEach((v) => fq.push(v));
  usp.getAll("tr").forEach((v) => tr.push(v));
  usp.getAll("tr[]").forEach((v) => tr.push(v));

  return {
    q: usp.get("q") || "*",
    p: usp.get("p") || "1",
    _setlocale: usp.get("_setlocale") || undefined,
    sort: usp.get("sort") || undefined,
    fq: fq.length ? fq : undefined,
    tr: tr.length ? tr : undefined,
    nfpr: usp.get("nfpr") || undefined,
    group: usp.get("group") || undefined,
    rows: usp.get("rows") || undefined,
  };
}

/**
 * Binds every API function above to a {@link TuringClient}, returning an
 * object whose methods drop the leading `client` argument. Ergonomic for
 * EDS blocks that prefer an object over passing the client to each call.
 *
 * @example
 * ```js
 * const api = createTuringApi(client);
 * const res = await api.fetchSearch("my-site", { q: "hello" });
 * ```
 */
// ─────────────────────────── Answer engine (T837) ───────────────────────────

/** Streaming callbacks for the `GET /sn/{site}/answer` answer stream. */
export interface AnswerStreamHandlers {
  onSources?: (sources: TurChatSource[]) => void;
  onToken?: (token: string) => void;
  onCitations?: (citations: TurAnswerCitation[]) => void;
  onFollowups?: (followups: string[]) => void;
  onTrace?: (trace: TurAnswerTrace) => void;
  onArtifact?: (artifact: TurAnswerArtifact) => void;
  onTraceStep?: (step: TurChatToolCall) => void;
  onError?: (message: string) => void;
}

/** Final aggregate of one answer stream. */
export interface AnswerResult {
  answer: string;
  sources: TurChatSource[];
  citations: TurAnswerCitation[];
  followups: string[];
  artifacts: TurAnswerArtifact[];
  /** T843 — the live research-trace steps (tool-call start/end events). */
  traceSteps: TurChatToolCall[];
  trace?: TurAnswerTrace;
  error?: string;
}

/**
 * Consumes the answer stream's REAL named SSE frames (`event: <name>\ndata: …`)
 * — distinct from the chat stream's data-only `{role,content,type}` frames. Data
 * lines are accumulated per frame (joined with `\n`) so a multi-line token is
 * preserved; `token` data is raw text, everything else is JSON.
 */
export async function consumeAnswerStream(
  response: Response,
  handlers: AnswerStreamHandlers = {},
): Promise<AnswerResult> {
  if (!response.body) {
    throw emptyBody(response.url, "Answer response");
  }
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let answer = "";
  let sources: TurChatSource[] = [];
  let citations: TurAnswerCitation[] = [];
  let followups: string[] = [];
  let artifacts: TurAnswerArtifact[] = [];
  let traceSteps: TurChatToolCall[] = [];
  let trace: TurAnswerTrace | undefined;
  let error: string | undefined;

  let currentEvent = "";
  let dataLines: string[] = [];

  function dispatch(eventName: string, data: string): void {
    switch (eventName) {
      case "artifact": {
        const parsed = parseJson<TurAnswerArtifact>(data);
        if (parsed && parsed.name) {
          artifacts = [...artifacts, parsed];
          handlers.onArtifact?.(parsed);
        }
        return;
      }
      case "trace_step": {
        const parsed = parseJson<TurChatToolCall>(data);
        if (parsed && parsed.name) {
          traceSteps = [...traceSteps, parsed];
          handlers.onTraceStep?.(parsed);
        }
        return;
      }
      case "token": {
        if (data) {
          answer += data;
          handlers.onToken?.(data);
        }
        return;
      }
      case "sources": {
        const parsed = parseJson<TurChatSource[]>(data);
        if (parsed) {
          sources = parsed;
          handlers.onSources?.(parsed);
        }
        return;
      }
      case "citations": {
        const parsed = parseJson<TurAnswerCitation[]>(data);
        if (parsed) {
          citations = parsed;
          handlers.onCitations?.(parsed);
        }
        return;
      }
      case "followups": {
        const parsed = parseJson<string[]>(data);
        if (parsed) {
          followups = parsed;
          handlers.onFollowups?.(parsed);
        }
        return;
      }
      case "trace": {
        const parsed = parseJson<TurAnswerTrace>(data);
        if (parsed) {
          trace = parsed;
          handlers.onTrace?.(parsed);
        }
        return;
      }
      case "error": {
        const parsed = parseJson<{ message?: string }>(data);
        error = parsed?.message ?? data;
        handlers.onError?.(error);
        return;
      }
      default:
        // Unknown event name — ignore (forward-compatible).
        return;
    }
  }

  function flushFrame(): void {
    if (dataLines.length === 0 && !currentEvent) return;
    dispatch(currentEvent || "message", dataLines.join("\n"));
    currentEvent = "";
    dataLines = [];
  }

  function consumeLine(line: string): void {
    if (line === "") {
      flushFrame();
      return;
    }
    if (line.startsWith(":")) return; // heartbeat / comment
    if (line.startsWith("event:")) {
      currentEvent = line.slice(6).trim();
    } else if (line.startsWith("data:")) {
      // SSE strips one leading space after the colon; keep the rest verbatim so
      // a token's internal whitespace survives.
      const raw = line.slice(5);
      dataLines.push(raw.startsWith(" ") ? raw.slice(1) : raw);
    }
  }

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const lines = buffer.split("\n");
      buffer = lines.pop() ?? "";
      for (const line of lines) consumeLine(line);
    }
    if (buffer) consumeLine(buffer);
    flushFrame(); // dispatch a trailing frame with no terminating blank line
  } finally {
    reader.releaseLock();
  }

  return { answer, sources, citations, followups, artifacts, traceSteps, trace, error };
}

function parseJson<T>(data: string): T | undefined {
  if (!data) return undefined;
  try {
    return JSON.parse(data) as T;
  } catch {
    return undefined;
  }
}

/**
 * T838 — the active facet filters the answer is synthesized <em>within</em>
 * (`field → values`); serialized as repeated `fq=field:value` query params.
 */
export type AnswerFilters = Record<string, string[]>;

/** Options for {@link postAnswer}: the streaming callbacks, filters and signal. */
export interface PostAnswerOptions extends AnswerStreamHandlers {
  signal?: AbortSignal;
  /** T838 — steerable answers: synthesize within this active filter set. */
  filters?: AnswerFilters;
}

/** Appends the active facet filters as repeated `fq=field:value` params. */
function appendFilterParams(params: URLSearchParams, filters?: AnswerFilters): void {
  if (!filters) return;
  for (const [field, values] of Object.entries(filters)) {
    for (const value of values ?? []) {
      if (field && value) params.append("fq", `${field}:${value}`);
    }
  }
}

/**
 * Opens the streaming answer for {@code query} over {@code site}'s knowledge base
 * (`GET /sn/{site}/answer`) and resolves with the aggregate once the stream ends.
 * A safe GET — no CSRF token needed.
 */
export async function postAnswer(
  client: TuringClient,
  site: string,
  query: string,
  locale?: string,
  options?: PostAnswerOptions,
): Promise<AnswerResult> {
  const params = new URLSearchParams({ q: query });
  if (locale) params.set("locale", locale);
  appendFilterParams(params, options?.filters);
  const response = await client.fetchRaw(
    `/sn/${encodeURIComponent(site)}/answer?${params.toString()}`,
    { method: "GET", headers: { Accept: "text/event-stream" }, signal: options?.signal },
    false,
  );
  await assertOk(response);
  return consumeAnswerStream(response, options);
}

// ─────────────────────────── Deep-dive research (T1220) ───────────────────────────

/** T1220 — one planned sub-question of a deep dive. */
export interface TurResearchStep {
  index: number;
  question: string;
  query: string;
  /** Hits retrieval found; absent until the step has run, `0` when it found nothing. */
  hits?: number;
  /** The overview-wide source numbers this step brought. */
  sources?: number[];
  /** The facet value (`field=value`) a thin step searched again inside. */
  widenedBy?: string;
}

/** T1220 — one dated, cited source on the overview's timeline. */
export interface TurResearchTimelineEntry {
  /** `yyyy-MM-dd`. */
  date: string;
  title: string;
  url: string;
  /** The `[n]` the sections cite. */
  source: number;
}

/** T1220 — one composed section: every number in `citations` is a listed source. */
export interface TurResearchSection {
  title: string;
  text: string;
  citations: number[];
}

/** T1220 — one cited document; `rank` is the `[n]` the sections cite. */
export interface TurResearchSource {
  rank: number;
  id: string | null;
  title: string | null;
  url: string | null;
  score: number | null;
  type: string | null;
}

/** Callbacks for {@link postResearch}, each fired as its event arrives. */
export interface ResearchStreamHandlers {
  onPlan?: (summary: string, steps: TurResearchStep[]) => void;
  onStep?: (step: TurResearchStep) => void;
  onSection?: (section: TurResearchSection) => void;
  onUncovered?: (items: string[]) => void;
  onTimeline?: (entries: TurResearchTimelineEntry[]) => void;
  onSources?: (groups: Record<string, TurResearchSource[]>) => void;
  /** T1404 — no document answers the question: the site agent's decline words. */
  onDeclined?: (message: string) => void;
  onError?: (message: string) => void;
}

/** Final aggregate of one research stream. */
export interface ResearchResult {
  summary: string;
  steps: TurResearchStep[];
  sections: TurResearchSection[];
  uncovered: string[];
  /** The cited sources that carry a date, oldest first; empty under two. */
  timeline: TurResearchTimelineEntry[];
  /** The sources by document type (`other` when a document has none). */
  sourceGroups: Record<string, TurResearchSource[]>;
  /**
   * T1404 — the decline, in the site agent's words, when no document answers the
   * question. The stream still ends with `error` carrying the same message.
   */
  declined?: string;
  error?: string;
}

/** Options for {@link postResearch}. */
export interface PostResearchOptions extends ResearchStreamHandlers {
  signal?: AbortSignal;
  /** Every read stays inside these filters (field → accepted values). */
  filters?: AnswerFilters;
  /** How many sub-questions to plan, 3 to 6 (server default 5). */
  maxSteps?: number;
}

/**
 * T1220 — streams a deep dive over {@code site} (`POST /sn/{site}/research`):
 * planned sub-questions, the sources each one found, cited sections, what the
 * index does not cover and the sources grouped by type. Resolves with the
 * aggregate once the stream ends; a refusal arrives as `error`, never a throw.
 */
export async function postResearch(
  client: TuringClient,
  site: string,
  question: string,
  locale?: string,
  options?: PostResearchOptions,
): Promise<ResearchResult> {
  const response = await client.fetchRaw(`/sn/${encodeURIComponent(site)}/research`, {
    method: "POST",
    headers: { Accept: "text/event-stream", "Content-Type": "application/json" },
    body: JSON.stringify({ question, locale, filters: options?.filters, maxSteps: options?.maxSteps }),
    signal: options?.signal,
  });
  await assertOk(response);
  if (!response.body) {
    throw emptyBody(response.url, "Research response");
  }
  const result: ResearchResult = {
    summary: "",
    steps: [],
    sections: [],
    uncovered: [],
    timeline: [],
    sourceGroups: {},
  };
  const handlers = options ?? {};

  function dispatch(eventName: string, data: string): void {
    const parsed = parseJson<Record<string, unknown>>(data);
    if (!parsed) return;
    switch (eventName) {
      case "plan": {
        result.summary = typeof parsed.summary === "string" ? parsed.summary : "";
        result.steps = Array.isArray(parsed.steps) ? (parsed.steps as TurResearchStep[]) : [];
        handlers.onPlan?.(result.summary, result.steps);
        return;
      }
      case "step": {
        const step = parsed as unknown as TurResearchStep;
        result.steps = result.steps.some((s) => s.index === step.index)
          ? result.steps.map((s) => (s.index === step.index ? { ...s, ...step } : s))
          : [...result.steps, step];
        handlers.onStep?.(step);
        return;
      }
      case "section": {
        const section = parsed as unknown as TurResearchSection;
        result.sections = [...result.sections, section];
        handlers.onSection?.(section);
        return;
      }
      case "uncovered": {
        result.uncovered = Array.isArray(parsed.items) ? (parsed.items as string[]) : [];
        handlers.onUncovered?.(result.uncovered);
        return;
      }
      case "timeline": {
        result.timeline = Array.isArray(parsed.entries) ? (parsed.entries as TurResearchTimelineEntry[]) : [];
        handlers.onTimeline?.(result.timeline);
        return;
      }
      case "sources": {
        result.sourceGroups = (parsed.groups as Record<string, TurResearchSource[]>) ?? {};
        handlers.onSources?.(result.sourceGroups);
        return;
      }
      case "declined": {
        result.declined = typeof parsed.message === "string" ? parsed.message : data;
        handlers.onDeclined?.(result.declined);
        return;
      }
      case "error": {
        result.error = typeof parsed.message === "string" ? parsed.message : data;
        handlers.onError?.(result.error);
        return;
      }
      default:
        return; // `done` and unknown events carry nothing the aggregate needs
    }
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let currentEvent = "";
  let dataLines: string[] = [];
  const flush = () => {
    if (dataLines.length > 0) dispatch(currentEvent || "message", dataLines.join("\n"));
    currentEvent = "";
    dataLines = [];
  };
  const consume = (line: string) => {
    if (line === "") return flush();
    if (line.startsWith(":")) return;
    if (line.startsWith("event:")) currentEvent = line.slice(6).trim();
    else if (line.startsWith("data:")) {
      const raw = line.slice(5);
      dataLines.push(raw.startsWith(" ") ? raw.slice(1) : raw);
    }
  };
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const lines = buffer.split("\n");
      buffer = lines.pop() ?? "";
      for (const line of lines) consume(line.replace(/\r$/, ""));
    }
    if (buffer) consume(buffer);
    flush();
  } finally {
    reader.releaseLock();
  }
  return result;
}

/**
 * T840 — re-check whether a produced answer's cited sources have drifted (a source
 * re-indexed after the answer, or its cited passage gone). Returns the per-source
 * verdicts, or an empty list when drift detection is off. Safe read.
 */
export async function postAnswerFreshness(
  client: TuringClient,
  site: string,
  question: string,
  answeredAt: string,
  sources: TurAnswerFreshnessSource[],
  topK?: number,
  options: TuringCallOptions = {},
): Promise<TurAnswerFreshnessVerdict[]> {
  const verdicts = await client.post<TurAnswerFreshnessVerdict[]>(
    `/sn/${encodeURIComponent(site)}/answer/freshness`,
    { q: question, answeredAt, topK, sources },
    { signal: options.signal },
  );
  return verdicts ?? [];
}

/** The answer snapshot to persist as a permalink (T844). */
export interface AnswerShareSnapshot {
  query: string;
  filters?: AnswerFilters;
  answer: string;
  sources?: unknown[];
  citations?: unknown[];
  answeredAt?: string | null;
}

/**
 * T844 — persist an answer snapshot and return its stable permalink id. The
 * sources / citations / filters are serialized to opaque JSON server-side.
 */
export async function createAnswerShare(
  client: TuringClient,
  site: string,
  snapshot: AnswerShareSnapshot,
  options: TuringCallOptions = {},
): Promise<string> {
  const response = await client.post<{ id: string }>(
    `/sn/${encodeURIComponent(site)}/answer/share`,
    {
      q: snapshot.query,
      filtersJson: snapshot.filters ? JSON.stringify(snapshot.filters) : null,
      answerText: snapshot.answer,
      sourcesJson: snapshot.sources ? JSON.stringify(snapshot.sources) : null,
      citationsJson: snapshot.citations ? JSON.stringify(snapshot.citations) : null,
      answeredAt: snapshot.answeredAt ?? null,
    },
    { signal: options.signal },
  );
  return response?.id ?? "";
}

/** T844 — read a shared answer snapshot back by its permalink id (or `null`). */
export async function fetchAnswerShare(
  client: TuringClient,
  site: string,
  id: string,
  options: TuringCallOptions = {},
): Promise<TurAnswerShareView | null> {
  try {
    const view = await client.get<TurAnswerShareView>(
      `/sn/${encodeURIComponent(site)}/answer/share/${encodeURIComponent(id)}`,
      { signal: options.signal },
    );
    return view ?? null;
  } catch {
    return null;
  }
}

/**
 * T845 — the answer-level interaction signals the answer surface emits after an
 * answer is produced, fed to the self-tuning loop. `FACET_REFINED_AFTER_ANSWER`
 * and `THUMBS_DOWN` are relevance-misses server-side.
 */
export type TurAnswerSignalKind =
  | "CITATION_CLICKED"
  | "FOLLOW_UP_TAKEN"
  | "RE_ANSWER_REQUESTED"
  | "FACET_REFINED_AFTER_ANSWER"
  | "THUMBS_UP"
  | "THUMBS_DOWN";

/**
 * T845 — record one answer-level interaction signal (fire-and-forget, fail-open).
 * The server keys it by the site's effective agent so the self-tuning miner can
 * consume it; a network failure is swallowed so a signal never disturbs the UI.
 */
export async function recordAnswerSignal(
  client: TuringClient,
  site: string,
  payload: { signal: TurAnswerSignalKind; conversationId?: string | null; query?: string | null },
  options: TuringCallOptions = {},
): Promise<void> {
  try {
    await client.post(`/sn/${encodeURIComponent(site)}/answer/signal`, {
      signal: payload.signal,
      conversationId: payload.conversationId ?? null,
      query: payload.query ?? null,
    }, { signal: options.signal });
  } catch {
    // Fail-open: a dropped signal must never surface as a UI error.
  }
}

export function createTuringApi(client: TuringClient) {
  // T1079 - every argument after the client is forwarded, the trailing
  // { signal } included, so the bound form cannot fall behind the function.
  const bind =
    <A extends unknown[], R>(fn: (client: TuringClient, ...args: A) => R) =>
    (...args: A): R =>
      fn(client, ...args);
  return {
    fetchSearch: bind(fetchSearch),
    postClick: bind(postClick),
    fetchChat: bind(fetchChat),
    fetchChatEnabled: bind(fetchChatEnabled),
    postChatConversation: bind(postChatConversation),
    postAgentChat: bind(postAgentChat),
    postPersonaChat: bind(postPersonaChat),
    postLlmChat: bind(postLlmChat),
    postSemanticChat: bind(postSemanticChat),
    postAnswer: bind(postAnswer),
    deleteSiteConversationState: bind(deleteSiteConversationState),
    deleteAgentFlowState: bind(deleteAgentFlowState),
    fetchIntents: bind(fetchIntents),
    fetchSiteChatSlots: bind(fetchSiteChatSlots),
    fetchAgentChatSlots: bind(fetchAgentChatSlots),
    postSiteChatSlot: bind(postSiteChatSlot),
    postSiteSlotExtract: bind(postSiteSlotExtract),
    fetchSiteChatState: bind(fetchSiteChatState),
    postSiteHandoff: bind(postSiteHandoff),
    postSiteFlowSelect: bind(postSiteFlowSelect),
    fetchPersonaContentFit: bind(fetchPersonaContentFit),
    fetchSitePersonas: bind(fetchSitePersonas),
    fetchLlmInstances: bind(fetchLlmInstances),
    fetchLlmContextInfo: bind(fetchLlmContextInfo),
    fetchAgentContextInfo: bind(fetchAgentContextInfo),
    fetchAutoComplete: bind(fetchAutoComplete),
    fetchSortOptions: bind(fetchSortOptions),
    fetchSimilar: bind(fetchSimilar),
    fetchStoredDocuments: bind(fetchStoredDocuments),
    postNlFilters: bind(postNlFilters),
    postCopilotKit: bind(postCopilotKit),
    postCopilot: bind(postCopilot),
    postSiteSlotUpload: bind(postSiteSlotUpload),
    postSiteChatResume: bind(postSiteChatResume),
    fetchSpellCheck: bind(fetchSpellCheck),
    fetchRelatedTerms: bind(fetchRelatedTerms),
    dslSearch: bind(dslSearch),
    dslQuery: bind(dslQuery),
    fetchDiscovery: bind(fetchDiscovery),
    fetchFeatures: bind(fetchFeatures),
    fetchSystemLocales: bind(fetchSystemLocales),
    fetchLlmVendors: bind(fetchLlmVendors),
    postSummary: bind(postSummary),
  };
}

export type TuringApi = ReturnType<typeof createTuringApi>;
