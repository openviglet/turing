# Turing — Roadmap (active backlog)

> **Written by [roadkeep](../roadkeep.toml), never by hand.** Open work only, one line per
> task; the `→ §` pointer is that task's design in [IMPROVEMENTS.md](IMPROVEMENTS.md).
> Shipped work lives in [CHANGELOG.md](CHANGELOG.md) and positioning in
> [STRATEGY.md](STRATEGY.md); the markers and limits are `roadkeep.toml`'s. Blocks are
> reused, not minted — `roadkeep brief` picks the next task and states why.

## Block CD — turing.viglet.org relevance pass (2026-10)

- 📋 **T1093** (deps: —) **The AEM page ranks 36th to 44th for the AEM queries, and almost nothing links to it** — Measure the four AEM queries for /aem-search/ in Search Console against the 2026-10 baseline once Google has recrawled the page. → §CXV.1
- 📋 **T1095** (deps: —) **Compare, migrate, persona and the four features pages had no impression in 90 days** — Re-read Search Console for the seven pages a month after the deploy and merge any feature page still without impressions. → §CXV.3

## Block BV — The quality gate stops at the package boundary

## Block CJ — Releases ship from the repository the README names

- 📋 **T1184** (deps: —) **An evaluator cannot see the admin console without installing, and the README never links the live playground** — Turn turing.guest-console on at the demo host. → §CLXI.5

## Block AR — Live-demo search & chat quality (Lucene parity gaps, §XLI)

## Block CL — SN sites for research and memory archives

- 📋 **T1221** (deps: —) **Turing was never read end to end as an education and memory site uses it: pt_BR, OCR, images, audio, flows** — A school client uses nearly every visitor feature at once; one analysis finds its gaps cheaper than production. → §CLXVII.2

## Block CT — The WordPress plugin (Viglet Turing Search)

- 📋 **T1260** (deps: T1253 ✅, T1255 📋, T1398 ✅, first manual SVN commit) **The release job publishes the zip on GitHub only, so the plugin cannot be found or updated from wp-admin** — Sites update from the directory; a manual SVN commit per release gets skipped (ex-Dumont D227). → §CLXXXII.6
- 📋 **T1255** (deps: T1252 ✅) **No workflow in this repository checks, tests or releases the WordPress plugin** — Dispatch wordpress-plugin.yml once on GitHub with every job on, and fix what a real runner finds. → §CLXXXII.4
- 📋 **T1256** (deps: T1252 ✅) **The Playground demo store loads its blueprint and zips from dumont.viglet.org/playground** — Deploy Pages once, check /wp-demo boots the store and searches, then remove Dumont's copy. → §CLXXXII.5
- 📋 **T1257** (deps: T1251 ✅, T1254 ✅, T1255 📋) **The plugin video is not on the plugin docs, the README or the release, and no page carries its transcript** — Left: the README player, via GitHub's editor, and the videos and captions on the release. → §CLXXXII.7
- 📋 **T1259** (deps: T1252 ✅) **The plugin's Site assistant renders only text and citations, so chat flow choices, forms and slots cannot run in it** — A Playwright flow case against the demo store, once its Turing has a chat flow. → §CLXXXII.9
- 📋 **T1400** (deps: —) **A site in Portuguese gets the directory's plugin in English: its pt_BR strings are not on translate.wordpress.org** — The --wporg zip drops the bundled pt_BR. → §CLXXXII.42
- 📋 **T1463** (deps: T1461 ✅) **A field's Thesaurus fold cannot be declared in the manifest, only set in the console** — A site provisioning fields from a source still marks each folding field by hand. → §CLXXXII.84

## Block CY — Filters from a sentence say what visitors say

- 📋 **T1478** (deps: —) **A topic word that matches a facet value becomes a chat filter, and the pages without that field drop out of the answer** — A question about a published notice is declined because a repository subject with the same words fences retrieval to one unrelated item. → §CXCII.15
- 📋 **T1370** (deps: —) **The answer finds no source for a question whose answer is a sentence of a long indexed page, though search finds it** — The fix is unproven end to end: no IT asks a long page's sentence. → §CXCII.7

## Block DF — Hybrid search answers about as fast as lexical

- 📋 **T1450** (deps: —) **A HYBRID_RRF search takes about 10 s where LEGACY takes 60 ms, and responseTime still reports under 100 ms** — Bound the stage the new WARN names; Lucene KNN alone is 2-49 ms. → §CXCVI.1

## Block DD — Spotlights reach search on every engine and every new site

## Block DG — Lucene search answers any query a visitor types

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
