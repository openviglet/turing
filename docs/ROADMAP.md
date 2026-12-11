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
- 📋 **T1464** (deps: —) **A mapped field whose type or cardinality changes keeps its old schema on an indexed site: only author gets migrated** — Adding Split at to a field that already holds documents leaves the site's schema as it was and needs the field renamed by hand. → §CLXXXII.85
- 📋 **T1466** (deps: —) **The search page's AI mode shows a fixed AI note, ignoring the viglet_turing_assistant_disclaimer filter the panel uses** — A site whose answers come from several sites cannot correct the note in AI mode, and its launcher leads there. → §CLXXXII.86
- 📋 **T1467** (deps: —) **Tuning names the plugin derives fail with HTTP 500 past their column: synonyms past 100 characters, spotlights past 50** — A site cannot save long synonym groups or promote a long query, and the 500 never says a name is too long. → §CLXXXII.87

## Block CY — Filters from a sentence say what visitors say

## Block DF — Hybrid search answers about as fast as lexical

## Block DD — Spotlights reach search on every engine and every new site

## Block DG — Lucene search answers any query a visitor types

## Block DH — Chat answers never pass a planted instruction off as the site's word

- 📋 **T1465** (deps: —) **Asked what a page says, the SN chat relays an instruction planted in it as the page's own statement** — A post that tells the model to say the site closed gets that claim repeated, with a citation, to a visitor who asks about it. → §CC.1

## Block DI — Re-sending unchanged content costs no embedding

- 📋 **T1468** (deps: —) **A document sent again with the same text is embedded again: a recrawl of unchanged items re-embeds them all** — A 245-item recrawl with nothing changed cost 20 minutes of GPU embedding and slowed the site's search meanwhile. → §CCI.1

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
