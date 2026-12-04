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

## Block DB — Changing the embedding model carries every agent and collection along

- ⏳ **T1414** (deps: —) **An agent resolves its embedding model only from the legacy table, and a null model disables RAG instead of the default** — A null model still disables RAG instead of following the default, and a default change does not list the agents pinned to another model. → §CLXXXII.56

## Block DC — Indexing runs beside query serving, never in front of it

- 📋 **T1416** (deps: —) **A reindex holds each import request while it embeds the batch, and the queue indexes on one thread** — A slow embedder holds the client's request past its timeout, so a batch still being processed reads as failed; serial indexing adds time a CPU embedder mostly sets. → §CLXXXII.57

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

## Done when — T1414

- **A null embedding model chats on the global default and reports ready** A test where
  an agent with no model of its own builds a RAG context on the default model, and the
  route resolver, vector probe and isRagReady report it ready instead of
  MISSING_EMBEDDING.
- **Changing the default names the agents pinned to another model** A test where PUT
  /api/system/global-settings with a new defaultEmbeddingModelId answers the ids of the
  agents still pinned to a different model, through an SPI system declares and agent
  implements.
- **Instance ids resolve on every agent-side read** Landed in the first part:
  TurAIAgentAPITest, TurAgentRagInfraTest, TurDefaultRagInfraOnStartupTest and
  TurEmbeddingModelListUnificationTest cover save, chat-time read, startup adoption and
  the embedding-model create.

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
