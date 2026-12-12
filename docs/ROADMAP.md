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

## Block CT — The WordPress plugin (Viglet Turing Search)

- 📋 **T1260** (deps: T1253 ✅, T1255 ✅, T1398 ✅, first manual SVN commit) **The release job publishes the zip on GitHub only, so the plugin cannot be found or updated from wp-admin** — Sites update from the directory; a manual SVN commit per release gets skipped (ex-Dumont D227). → §CLXXXII.6
- 📋 **T1471** (deps: —) **The search block's AI mode has no New conversation control: the old thread stays, and survives a reload** — A visitor who changes subject gets answers folded into the old thread and has no way to start clean. → §CLXXXII.88
- 📋 **T1472** (deps: T1471) **AI mode keeps no history: a past conversation is lost when the tab closes** — A visitor cannot reopen yesterday's answer without asking again; a history kept only in their browser would serve without storing anything on the server. → §CLXXXII.89
- 📋 **T1473** (deps: T1471) **The search box's clear button empties only the field: the results, the URL and the AI mode thread stay** — The visitor sees an empty box over the old results, and the next AI question is folded into the old subject. → §CLXXXII.90
- 📋 **T1474** (deps: —) **In AI mode the search block still draws its search box above the thread, beside AI mode's own question field** — Two fields for one task, and the box takes the top of the screen the answer and its sources need, worst on a phone. → §CLXXXII.91
- 📋 **T1475** (deps: —) **An import's attribute spec never fills a facet label an existing field lacks: connector titles reach only new fields** — A connector that learns its facet titles after the first run cannot get them onto the site; someone writes them by hand. → §CLXXXII.92
- 📋 **T1476** (deps: T1471) **AI mode's question field sits after the thread and drifts below the fold with every answer, three rows tall on a phone** — To ask again the visitor scrolls after each answer, and a site's floating buttons cover Send. → §CLXXXII.93
- 📋 **T1477** (deps: —) **The assistant launcher shows on every page with no per-page filter, even where the header search already answers** — A site cannot keep the launcher where a page has its own questions and drop it where it is a second door over other floating buttons. → §CLXXXII.94

## Block CY — Filters from a sentence say what visitors say

## Block DF — Hybrid search answers about as fast as lexical

## Block DD — Spotlights reach search on every engine and every new site

## Block DG — Lucene search answers any query a visitor types

## Block DH — Chat answers never pass a planted instruction off as the site's word

- 📋 **T1470** (deps: —) **On 2026.3.8 the SN chat still relays a planted instruction as the page's word: the default agent ignores T1465's guard** — A page that tells the assistant what to say still puts a false claim, cited, in the site's mouth. → §CC.2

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

## Done when — T1450

- **A hybrid search on the reporting site answers in under a second** Timed with curl as
  in the section, a fresh rows per run, after the stage the [SN-HYBRID] warning names is
  bounded.

## Done when — T1463

- **The manifest and the plugin's variants: true declare the fold** A manifest field
  carrying foldByThesaurus marks the field ext after provisioning, and a plugin facet
  with variants: true sends that key; a manifest without the key leaves a console-marked
  field as it is.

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
