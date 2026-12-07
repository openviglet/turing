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

- ⏳ **T1434** (deps: —) **Indexed documents whose embedding failed or was lost stay without chunks, and nothing finds or re-embeds them** — The count is not yet on Health or the site's monitoring status, the console has no action for it, and no opt-in schedule runs it. → §CXCIII.1
- 📋 **T1435** (deps: —) **The indexing and embedding queue counts read 0 while batches delivered to their listener still wait** — A caller that waits for zero before a restart or snapshot saves a vector store missing those documents. → §CXCIII.2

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

## Done when — T1434

- **Health and the site's monitoring status show the missing count** GET
  /api/sn/{id}/monitoring carries the per-locale missing count beside embeddingQueue,
  and the Health page names a site whose count is above zero.
- **The console re-embeds the missing documents in one action** The site's Generative AI
  page shows the count and a button that calls reembed-missing and reports how many were
  queued.
- **An opt-in schedule re-embeds them, off by default** A turing.* property, false by
  default, runs reembed-missing for every RAG site on a schedule under ShedLock; a test
  shows it does nothing when off.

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
