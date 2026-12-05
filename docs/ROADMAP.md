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
- 📋 **T1422** (deps: —) **deep-dive research on a pt_BR site always ends in 'Could not plan the research', and the model's raw plan is not logged** — Go deeper fails for every question in the search block, overlay and assistant of a Portuguese site, and nothing says why. → §CLXXXII.61
- 📋 **T1423** (deps: —) **the assistant shows a bare web address in an answer as plain text: only a markdown link becomes clickable** — A chat-flow branch that exists to hand the visitor one link hands them text to copy, whenever the model writes the address plainly. → §CLXXXII.62
- 📋 **T1424** (deps: —) **a rate-limited visitor's question gets no answer in the assistant: no message, no retry hint, the stream just hangs** — Visitors behind one shared IP (a school lab, a library) see the assistant go silent and cannot tell why. → §CLXXXII.63

## Block CY — Filters from a sentence say what visitors say

- 📋 **T1420** (deps: —) **the site chat answers a this-week question from an old post outside the period, though nl-filters resolves the week** — Visitors are told an April event is happening now, while the event dated this week is never read. → §CXCII.9
- 📋 **T1421** (deps: —) **nl-filters takes the site's own name as a location, so 'esta semana na FESPSP' empties the period and the chat declines** — The most natural way to ask a site about itself turns into a filter on one room, and the answer refuses. → §CXCII.10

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
