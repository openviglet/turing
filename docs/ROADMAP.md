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
- 📋 **T1395** (deps: —) **The Site assistant shows a declined answer's link as raw markdown, so the official link a route sends cannot be clicked** — A routed decline is the answer to the most asked questions, and brackets instead of a link turn it back into a dead end. → §CLXXXII.38
- 📋 **T1396** (deps: —) **The 404 report averages a term at zero results that the 404 page drew results for, so it reads as an owed redirect** — The 404 report exists to tell found pages from owed redirects, and a term found but recorded at zero reads as a redirect still owed. → §CLXXXII.39
- 📋 **T1399** (deps: —) **The directory page has no icon, banner or screenshots, and readme.txt has no Screenshots section** — The directory shows a generic icon and a bare page beside listed search plugins, and T1260 can only send assets that exist. → §CLXXXII.41
- 📋 **T1400** (deps: —) **A site in Portuguese gets the directory's plugin in English: its pt_BR strings are not on translate.wordpress.org** — The --wporg package drops the bundled translations, so the pt_BR work the plugin already has reaches nobody until a language pack exists. → §CLXXXII.42

## Block BU — The search cache is off by a thousand and never evicted on write

- 📋 **T1397** (deps: —) **A search answered from the search cache records no metric, so the insights undercount the most searched terms** — With the cache on, each distinct request is counted once per cache lifetime, so the reports a site reads silently miss its most frequent searches. → §LXVIII.20

## Block CY — Filters from a sentence say what visitors say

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

## Done when — T1375

- **A browser spec drives AI mode end to end** A Playwright spec in tests/e2e opens a
  search, switches to AI mode, sees an answer with sources, asks a follow-up, reloads
  and finds the thread, and sees no tab with chat off.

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
