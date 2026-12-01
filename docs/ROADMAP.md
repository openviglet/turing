# Turing — Roadmap (active backlog)

> **Written by [roadkeep](../roadkeep.toml), never by hand.** Open work only, one line per
> task; the `→ §` pointer is that task's design in [IMPROVEMENTS.md](IMPROVEMENTS.md).
> Shipped work lives in [CHANGELOG.md](CHANGELOG.md) and positioning in
> [STRATEGY.md](STRATEGY.md); the markers and limits are `roadkeep.toml`'s. Blocks are
> reused, not minted — `roadkeep brief` picks the next task and states why.

## Block CD — turing.viglet.org relevance pass (2026-10)

- ⏳ **T1382** (deps: T1378 ✅, T1381 ✅) **The solution pages exist only in English, so a /br/ visitor following the menu falls back to it** — The wordpress page has no Portuguese twin yet, with its pt-BR video and transcript first. → §CXV.16
- 📋 **T1383** (deps: T1376 ✅, T1379 ✅) **The education page lives at /educacao/, outside the /br/ tree every other Portuguese page will share** — One Portuguese tree keeps switcher and hreflang rules uniform; published links must keep working. → §CXV.17
- 📋 **T1384** (deps: T1381 ✅) **Link previews of a /br/ page show the English share image and title card** — A Portuguese page shared on WhatsApp or LinkedIn should preview in Portuguese. → §CXV.18
- 📋 **T1385** (deps: T1381 ✅) **The /br/ playground suggests English queries and its search box speaks English** — The corpus stays the English docs, but the invitation and the UI should be Portuguese. → §CXV.19
- 📋 **T1386** (deps: T1377 ✅, T1379 ✅) **Nothing stops a new page or string from shipping in English only** — A bilingual site drifts the first time a page ships in one language; the build must say so. → §CXV.20

## Block BV — The quality gate stops at the package boundary

## Block CJ — Releases ship from the repository the README names

## Block AR — Live-demo search & chat quality (Lucene parity gaps, §XLI)

## Block CL — SN sites for research and memory archives

## Block CF — What the SN site manifest cannot declare

## Block CT — The WordPress plugin (Viglet Turing Search)

- 📋 **T1260** (deps: T1253 ✅, T1255 ✅, WordPress.org: first review approved and SVN access granted) **A release tag publishes the zip on GitHub only, so the plugin cannot be found or updated from wp-admin** — Sites update from the directory; a manual SVN commit per release gets skipped (ex-Dumont D227). → §CLXXXII.6
- 🛠 **T1375** (deps: T1390) **The search block has no AI mode: asking the site opens a modal, never turns the results page into a chat** — AI mode lacks the question's filters as chips, which wait on T1390, and a browser e2e spec. → §CLXXXII.32
- 📋 **T1387** (deps: —) **A search box that sends its query to the search page has no form action or scope field, so it fails without JavaScript** — A scoped section box falls back to its own page with no results and drops the scope when the script is off or still loading. → §CLXXXII.33
- 📋 **T1388** (deps: —) **A search the site starts itself, like a 404's, cannot say where it came from, so Insights mixes it with typed ones** — A 404 searching the broken URL is the list of missing redirects, and without an origin it cannot be read apart. → §CLXXXII.34
- 📋 **T1389** (deps: —) **The instant-search overlay dims its hint, result count and result address with opacity, which fails WCAG AA contrast** — axe flags the open overlay as serious on every site that uses it, and a theme colour cannot fix it without also resetting the opacity. → §CLXXXII.35

## Block CY — Filters from a sentence say what visitors say

- 📋 **T1390** (deps: —) **A chat turn sent with only the site's scope filters never has the filters its question names read** — The WordPress plugin scopes every turn to its site key, so its assistant and AI mode never get the question's filters as chips. → §CXCII.8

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
- **AI mode shows the filters a question names as chips** The filters Turing reads from
  a question (T1359/T1360) show as chips over the thread, and removing one asks again
  without it.

## Done when — T1382

- **Every solution page has a Portuguese twin under /br/** aem-search, persona,
  wordpress, compare and migrate have pt-BR pieces and meta and are in BR_ROUTES;
  /br/wordpress/ plays the pt-BR video first with its transcript; FAQ structured data is
  in the page language.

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
