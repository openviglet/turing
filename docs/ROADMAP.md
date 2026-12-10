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
- 📋 **T1456** (deps: —) **The assistant widget shows the server's [n] rank, so an answer cites [7] with one source listed and no way to match them** — A marker naming no visible source reads as a broken citation, and T1440 fixed this everywhere but the chat widget. → §CLXXXII.80

## Block CY — Filters from a sentence say what visitors say

## Block DF — Hybrid search answers about as fast as lexical

- ⏳ **T1453** (deps: —) **On an MLT site in a hybrid mode every search re-embeds each result's text to cluster duplicates, seconds per query** — Duplicate clustering still rides on the site's mlt flag: it needs its own switch, off on new sites and copied from mlt on existing ones, settable from the manifest. → §CXCVI.3
- 📋 **T1454** (deps: —) **Hybrid fusion reorders only the requested page, so rows changes what comes first, for expressions and vector rank alike** — An upcoming event the expression should lift is first with rows=200 and absent with rows=12, so a ranking rule depends on page size. → §CXCVI.4
- 📋 **T1458** (deps: —) **On the PgVector, Chroma and Milvus stores a neighbour lookup still embeds every seed, so clustering pays per result** — Only the embedded Lucene store reads a stored vector back (T1453), so a hybrid site on any other store keeps an embed per result on every page. → §CXCVI.5

## Block DD — Spotlights reach search on every engine and every new site

- 📋 **T1455** (deps: —) **The search block draws a spotlit document twice, as the featured card and again as the first result** — The reader sees the same page twice at the top of every spotlit search, though the API returns it once. → §CXCVIII.1

## Block DG — Lucene search answers any query a visitor types

- 📋 **T1457** (deps: —) **A long sentence on a site with synonyms fails /search/query with 500: the facet drill-down hits Lucene's clause limit** — One sentence a visitor types turns the whole results page into an error, though the main path already falls back without synonyms (T1304). → §CXCIX.1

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

## Done when — T1453

- **Duplicate clustering has its own site switch, apart from mlt** A new site starts
  with clustering off; the migration copies mlt into the switch on existing sites; the
  manifest, console and exchange set it; turning MLT on leaves clustering off. Checked
  by a test per path and the Liquibase changeset on a site with mlt = 1.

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
