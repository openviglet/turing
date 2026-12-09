# Turing — Roadmap (active backlog)

> **Written by [roadkeep](../roadkeep.toml), never by hand.** Open work only, one line per
> task; the `→ §` pointer is that task's design in [IMPROVEMENTS.md](IMPROVEMENTS.md).
> Shipped work lives in [CHANGELOG.md](CHANGELOG.md) and positioning in
> [STRATEGY.md](STRATEGY.md); the markers and limits are `roadkeep.toml`'s. Blocks are
> reused, not minted — `roadkeep brief` picks the next task and states why.

## Block CD — turing.viglet.org relevance pass (2026-10)

## Block BV — The quality gate stops at the package boundary

## Block CJ — Releases ship from the repository the README names

## Block AR — Live-demo search & chat quality (Lucene parity gaps, §XLI)

## Block CL — SN sites for research and memory archives

## Block CF — What the SN site manifest cannot declare

## Block CT — The WordPress plugin (Viglet Turing Search)

- 📋 **T1260** (deps: T1253 ✅, T1255 ✅, T1398 ✅, first manual SVN commit) **A release tag publishes the zip on GitHub only, so the plugin cannot be found or updated from wp-admin** — Sites update from the directory; a manual SVN commit per release gets skipped (ex-Dumont D227). → §CLXXXII.6

## Block CY — Filters from a sentence say what visitors say

## Block CW — Chat retrieval recalls what the site's search finds

- 📋 **T1446** (deps: —) **The STRICT_RAG judge declines a question that matches a spotlight, on wording, though the pinned document answers it** — A loosely worded request for a pinned document gets the generic decline, though the decline could link the document the editors pinned. → §CXCIII.5

## Block DD — Spotlights reach search on every engine and every new site

- 📋 **T1447** (deps: —) **On Lucene and Elasticsearch a spotlit document comes back twice: a stored-fields copy on top and its organic hit** — findById is Solr-only, so a pinned page loses its indexed fields and title, and T1444 cannot drop the duplicate. → §CXCIV.1
- 📋 **T1448** (deps: —) **A new site, from the manifest or the console, has spotlightWithResults null, so its spotlights never reach search** — Nothing warns that the flag is off, so an operator tunes spotlights that no visitor ever sees. → §CXCIV.2

## Block DE — Ranking expressions keep their effect on hybrid sites

- 📋 **T1449** (deps: —) **On a hybrid site a ranking expression moves only the lexical rank, so an upcoming event loses to old posts** — Fusion and rerank order by position alone, so a boost past lexical first does nothing on any engine and the weight field misleads. → §CXCV.1

## Block DF — Hybrid search answers about as fast as lexical

- 📋 **T1450** (deps: —) **A HYBRID_RRF search takes about 10 s where LEGACY takes 60 ms, and responseTime still reports under 100 ms** — Visitors wait ten seconds for a result, and the response hides which stage cost it. → §CXCVI.1

## Block CG — Search-engine plugin parity (Solr, Lucene, Elasticsearch)

- 📋 **T1451** (deps: —) **On Lucene and Elasticsearch a merge provider never merges: both providers' copies of an item stay in search** — findByFieldValues is Solr-only, so the join finds nothing and the console saves a merge provider that has no effect. → §CXCVII.1

## Done when — T1184

- **An evaluator sees the admin console without installing** A read-only guest console
  on the demo host (browse, no save, reset on a schedule) or a recorded walk-through on
  the site, linked from the README.

## Done when — T1370

- **The answer's metadata names what each retrieval pass returned** An /answer response
  carries the vector documents, lexical ids and lexical chunks counts, so a report names
  the failing pass; a unit test asserts them for a vector-thin question.
- **An IT finds a long page as the source of a question about one sentence** An IT
  indexes a 5,500-character page and asks about one sentence deep in it; the answer
  lists that page as a source.

## Non-goals (do NOT add as tasks)

Binding constraints — see [IMPROVEMENTS.md](IMPROVEMENTS.md) §I.6 (What NOT to
refactor) and §I.7 (Restrictions) for the full text. Summary:

- Don't refactor the auto-trigger router, continuation logic, A/B assignment,
  sub-flow descent/ascent, SSE bus, defense-in-depth checks, silent telemetry,
  anti-injection / CPF-CNPJ / yes-no normalization, `TurToolCallbackPipeline.decorate`,
  or `summarizeVariables` cap — these are product, not patches.
- Structured output (LLM → JSON) is **not** a path — use provider-side tool-calling schemas.
- Don't rewrite the chat-flow DSL (`ChatFlowGraph` / `ChatFlowNode` shape) — only execution.
- Keep Spring AI `ChatModel.call()` + `internalToolExecutionEnabled(true)` (no framework swap).
- Heuristic and LlmJudge strategies coexist.
- No "auto-detect" middleware guessing node intent (toolFree, captureMode) — that's authorship.
- No in-process ONNX/DJL Whisper transcription runtime (the retired `LOCAL_ONNX` backend, ex-T694). The supported fully-local path is `OPENAI_COMPATIBLE` pointed at a self-hosted server (e.g. faster-whisper-server) — the platform won't bundle a fragile in-process Whisper dependency (T193 Jlama discipline).
