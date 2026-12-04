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
- 📋 **T1402** (deps: —) **A search block whose first page came from the server searches again without the OR across site keys and finds nothing** — With sibling sites the three keys are ANDed: the 404 page loses the results it showed and the origin report logs zero for every term. → §CLXXXII.40
- 📋 **T1403** (deps: —) **The same question to a STRICT_RAG agent is declined in 1s on some runs and answered with sources on others** — A decline that depends on the run cannot be tested or trusted: the site's AI suite never passes twice in a row. → §CLXXXII.44
- 📋 **T1404** (deps: —) **The WordPress plugin has no Go deeper action or research view, so a site cannot offer the engine's deep-dive research** — Research streams cited sections from the engine, yet a site would have to build its own front end while search, answer and assistant come ready. → §CLXXXII.45
- 📋 **T1405** (deps: —) **On a STRICT_RAG agent a chat flow cannot start from its trigger: the grounding gate declines the triggering message** — Orientation flows are what a strict site assistant needs most, and the gate only lets flows through once they are already active. → §CLXXXII.46
- 📋 **T1406** (deps: —) **Chat Flow Vibe Coding is documented at a path that answers 405 and drafts graphs that cannot run** — An operator who follows the docs gets an error, and one who reaches the real endpoint gets prose conditions and empty branches to redo by hand. → §CLXXXII.47
- 📋 **T1407** (deps: —) **PUT /api/sn/{id} answers 200 but drops turSNSiteGenAi.followupQueryMode and other GenAI fields** — The console's own GenAI form saves through it too: follow-up rewrite, ranking lexicon and copilot planning never stick, so STRICT_RAG follow-ups are declined. → §CLXXXII.48
- 📋 **T1408** (deps: —) **The search block's AI mode tab asks the interpreted query without its filters, or the raw words before interpretation** — A dated or typed question never answers about what the results show: wrong period or a decline. → §CLXXXII.49
- 📋 **T1409** (deps: —) **Related content from a sibling site comes without image or summary, only title, address and type** — A sibling's card is a grey box and a title beside local cards with photo and lead, so the federation looks broken. → §CLXXXII.50
- 📋 **T1410** (deps: —) **The search API takes no per-request boost, so results cannot favour the site a visitor came from** — A visitor arriving from a sibling site sees that site's results mixed in by score alone, though ties should go to where they started. → §CLXXXII.51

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
