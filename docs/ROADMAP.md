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
- 📋 **T1437** (deps: —) **A PDF retitled from its first line gets a wrapped cover heading's first half or a letterhead line shared by many files** — Results and citations show truncated or identical titles, worse than the file name they replaced. → §CLXXXII.72
- 📋 **T1438** (deps: —) **A PDF that is in search cannot be promoted in a spotlight: the plugin says it is not published in search** — A site's most requested document, often a PDF, cannot be pinned for the searches that ask for it. → §CLXXXII.73
- 📋 **T1439** (deps: —) **A filter read from the phrase can misread a proper name as a facet value or leave zero results with no fallback** — The visitor gets an empty or off-topic page for a query whose plain search has good results. → §CLXXXII.74
- 📋 **T1440** (deps: —) **Citations are numbered by retrieval rank, so an answer with one source cites [3] and shows a source numbered 3** — A citation 3 with no 1 or 2 makes the reader think sources are missing, which undercuts trust in the answer. → §CLXXXII.75
- 📋 **T1441** (deps: —) **The All-tab answer and research draw as plain text with ISO timeline dates, and the overlay prints raw URLs** — The same AI looks finished in AI mode and unfinished elsewhere, and raw URLs and ISO dates crowd out what helps a visitor choose. → §CLXXXII.76
- 📋 **T1442** (deps: —) **AI mode and Go deeper show nothing moving while the answer is pending, and research lists no step until its plan returns** — A 4 to 15 second wait with a still panel reads as frozen, so visitors reload or leave before the answer lands. → §CLXXXII.77
- 📋 **T1443** (deps: —) **The built-in type facet shows the label Type and raw keys (post, pdf, page), and facet order cannot be set** — An English label and slugs on a localised page look broken, and the useful facets sit under ones with a single value. → §CLXXXII.78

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
