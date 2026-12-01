import {
  Bot,
  Boxes,
  EyeOff,
  FlaskConical,
  Globe,
  KeyRound,
  LayoutGrid,
  LineChart,
  Lock,
  MessagesSquare,
  MessageSquare,
  Mic,
  Search,
  Server,
  ServerCog,
  ShieldCheck,
  Sparkles,
  Users,
  Workflow,
  type LucideIcon,
} from "lucide-react";
import { withBase } from "@/lib/site-url";

/** T1378: the words of the home's hero. */
export const HERO = {
  eyebrow: "Open source · Apache 2.0 · Self-hosted",
  title: "Enterprise search, cited RAG and AI agents over your own content.",
  lead: "AI search and grounded answers you can trace back to the source, on the LLM you choose, with the index in your own infrastructure. An open, self-hosted alternative to Algolia, with AI built in.",
  audience: "For engineering teams who need production search and RAG without shipping their data to someone else's cloud.",
  demoHint: "Try it: type to search.",
  getStartedCta: "Get started",
  liveCta: "See it answer, live",
  points: [
    "Your data stays in your infra",
    "Choice of LLM provider",
    "Cited answers you can audit",
  ],
};

/** T1378: the words of the home's self-host section. */
export const SELF_HOST = {
  title: "Self-host the whole platform in one command",
  lead: "No account, no sales call, no data leaving your infrastructure. There is nothing to clone or build: the container image is already published to a public registry. Pull it, run it, then open the console and index your first site. Want the full stack (Solr, MariaDB, monitoring)? A ready",
  leadEnd: "file ships in the repo too.",
  points: [
    "Prebuilt container image: nothing to clone, nothing to build",
    "Your content and embeddings are stored on your network. No SaaS tier, no telemetry",
    "Point it at a supported LLM provider (or a local model) and your own Solr, Elasticsearch or embedded Lucene",
  ],
  eyebrow: "Run it yourself",
  quickStartCta: "Quick start",
  demoCta: "Try the live demo",
  securityCta: "Data residency for regulated industries",
};

/** T1378: the words of the home's live playground. */
export const PLAYGROUND = {
  searchTab: "Search it",
  askTab: "Ask it",
  validateTab: "Validate it",
  srAsk: "Example: ask the assistant “Does Viglet Turing support self-hosting?”. Viglet Turing searches its own documentation, then answers with a retrieval-augmented (RAG) response that cites the documentation pages it used.",
  srSearch: "The Search tab runs a faceted keyword search over the same documentation, and each result offers “Ask about this” to continue in the cited chat. The Validate tab checks whether a piece of copy fits a chosen reader persona.",
  askAbout: "Tell me about:",
  corpus: "Viglet Turing docs",
  live: "live",
  sample: "sample",
  exitFullscreen: "Exit fullscreen",
  expand: "Expand to fullscreen",
  exitFullscreenEsc: "Exit fullscreen (Esc)",
  close: "Close",
  eyebrow: "Try it live",
  title: "Search it, ask it, validate it, on the same content",
  description: "All three run on Viglet Turing's own zero-dependency SDK, over the exact same corpus (Viglet Turing's documentation). Search finds the page; the assistant answers with a cited RAG response. You can switch personas to hear the same answer through different eyes, or validate whether your own copy lands for a given reader. Try a result's “Ask about this”.",
};

/** T1378: the words of the search demo on the home, the solution pages and the playground. */
export const SEARCH_DEMO = {
  all: "All",
  clearFilters: "Clear filters",
  relatedByAi: "Related by AI",
  relatedFailed: "Couldn’t load related documents.",
  related: "Related",
  placeholder: "Search your content…  (try “SSO”, “RAG”, “API”)",
  searchLabel: "Search demo",
  filters: "Filters",
  closeRelated: "Close related documents",
  searching: "Searching…",
  noResults: "No results. Try a different term.",
  askAbout: "Ask about this",
  builtWith: "Built with @viglet/turing-sdk",
  result: "Result",
};

/** A scripted, keyword-matched exchange for the offline (sample-data) fallback. */
export interface ChatScriptEntry {
  match: RegExp;
  answer: string;
  sources: string[];
}

/** T1378: the words of the chat demo: its greeting, suggestions and offline script. */
export const CHAT_DEMO = {
  greeting: "Hi! I'm the Viglet Turing assistant. Ask me anything about the platform.",
  // T638: the "default voice" option has no entry in the persona list, so it gets
  // its own one-line hint for the active-persona caption below the picker.
  personaHint: "The agent's own voice, with no persona applied.",
  suggestions: [
    "Does Viglet Turing support self-hosting?",
    "Which LLM providers work?",
    "What can the agents do?",
  ],
  // Scripted fallback answers (keyword-matched) for the offline demo.
  script: [
    {
      match: /self.?host|host|infra|data/i,
      answer:
        "Yes. Viglet Turing is open source (Apache 2.0) and runs entirely on your own infrastructure. Your content and embeddings are stored on your own infrastructure.\n\n```bash\ndocker compose up -d --wait\n```",
      sources: ["Self-hosting guide", "Security & data residency"],
    },
    {
      match: /llm|model|openai|anthropic|gemini|ollama|provider/i,
      answer:
        "Viglet Turing is provider-agnostic: **OpenAI**, **Anthropic Claude**, **Google Gemini**, Mistral, AWS Bedrock, Google Vertex AI and local **Ollama** models all plug in; pick one per agent.",
      sources: ["LLM providers"],
    },
    {
      match: /agent|tool|mcp|skill/i,
      answer:
        "Agents call tools, run Anthropic-standard skills in a Docker sandbox, and reach MCP servers (with cross-vendor federation), all configurable per agent.",
      sources: ["AI agents", "MCP server"],
    },
  ] as ChatScriptEntry[],
  fallback: {
    answer:
      "Viglet Turing unifies enterprise search, RAG and AI agents in one self-hosted platform. Ask about self-hosting, LLM providers, or agents & tools.",
    sources: ["Platform overview"],
  },
  personaLead: "Hear the same answer through different eyes. Pick a persona to answer as.",
  findingRelated: "Finding related pages…",
  relatedPages: "Related pages",
  placeholder: "Ask about Viglet Turing…",
  inputLabel: "Ask the assistant",
  send: "Send",
};

/** T1378: the words of the home's four-jobs section. */
export const PILLARS_SECTION = {
  learnMore: "Learn more",
  eyebrow: "One platform, four jobs",
  title: "Search it. Ask it. Automate it. Run it.",
  description: "Most teams stitch a search engine, a RAG pipeline and an agent framework together. Viglet Turing is all three, open source and self-hosted.",
};

/** T1378: the words of the native provider tools section. */
export const NATIVE_TOOLS_SECTION = {
  note: "Strictly opt-in via a two-level capability gate, so your existing agents stay unchanged. Provider availability as of 2026.3.",
  eyebrow: "Native provider tools",
  title: "Turn on the tools your model already has",
  description: "OpenAI, Anthropic and Gemini ship tools that run in their own infrastructure. Viglet Turing wires them into the agent loop (opt-in per agent, no glue code, no extra crawler) and routes their citations into the same source-chip UI as your own search.",
  agentsCta: "See how agents use these",
};

/** T1378: the words of the home's comparison section. */
export const COMPARISON_SECTION = {
  note: "High-level comparison as of 2026; verify current vendor capabilities. “DIY” = assembling LangChain/LlamaIndex with a vector database yourself.",
  migrateCta: "Switching from Algolia or Elasticsearch?",
  compareCta: "See the full comparison & FAQ",
  eyebrow: "Why Viglet Turing",
  title: "The open-source way to do AI search",
  description: "A hosted SaaS locks your data in someone else's cloud. A DIY stack is months of glue code. Viglet Turing gives you both halves, self-hosted.",
};

/** T1378: the words of the home's audiences section. */
export const AUDIENCES_SECTION = {
  eyebrow: "Who it's for",
  title: "One platform, two ways in",
  description: "Adopt it bottom-up as a developer, or bring it in as a governed enterprise search layer. The open-source core is the same.",
};

/** T1378: the words every feature page shares around its own copy. */
export const FEATURE_PAGE = {
  faqTitle: "Questions teams ask",
  goDeeper: "Go deeper",
  exploreTitle: "Explore the rest of the platform",
  learnMore: "Learn more",
};

/** T1378: the copy button's label. */
export const COPY_COMMAND = {
  copy: "Copy command",
};

/** T1378: the words of the AEM page's WKND playground, its offline script included. */
export const WKND_PLAYGROUND = {
  searchPlaceholder: "Search WKND…  (try “surf”, “ski”, “Bali”, “Yosemite”)",
  greeting: "Hi! Ask about WKND adventures, travel and magazine stories. Answers are grounded in the WKND content Viglet Turing indexed from AEM.",
  suggestions: [
    "Where can I go surfing?",
    "Recommend a ski adventure",
    "What is WKND about?",
  ],
  // Offline scripted answers (keyword-matched), only used when the live
  // `wknd-publish` site isn't reachable, so the widget still demonstrates the flow.
  script: [
    {
      match: /surf|bali|wave|beach|costa rica/i,
      answer:
        "Try the **Bali Surf Camp**: Nusa Dua's right-handers are famous for big-wave surfing (best for advanced surfers). For cold-water swells, **Arctic Surfing** chases waves inside the Arctic Circle.",
      sources: ["Bali Surf Camp", "Arctic Surfing"],
    },
    {
      match: /ski|snow|mountain|winter|slope|touring/i,
      answer:
        "**Ski Touring Mont Blanc** is backcountry touring across the Chamonix valley, beneath Western Europe's highest peak.",
      sources: ["Ski Touring Mont Blanc"],
    },
    {
      match: /wine|napa|food|beer|portland/i,
      answer:
        "For food & drink, **Napa Wine Tasting** runs cellar-door tastings through California wine country, and **Beervana in Portland** tours Oregon's craft-beer scene.",
      sources: ["Napa Wine Tasting", "Beervana in Portland"],
    },
    {
      match: /wknd|about|who|brand|company/i,
      answer:
        "WKND is a collective of outdoors, music, crafts, adventure-sports and travel enthusiasts who share their experiences.",
      sources: ["About WKND"],
    },
  ] as ChatScriptEntry[],
  fallback: {
    answer:
      "WKND covers surf, ski, cycling, camping and travel adventures worldwide. Ask about a destination or activity (surfing, skiing, wine country) or what WKND is.",
    sources: ["WKND Adventures & Travel"],
  },
  askAbout: "Tell me about:",
  searchTab: "Search WKND",
  askTab: "Ask WKND",
  provenance: "Adobe WKND content · indexed from AEM via the Viglet Dumont connector",
  corpus: "WKND on AEM",
  live: "live",
  sample: "sample",
};

/**
 * T1391: the reader personas the playground offers when the live demo is unreachable. The
 * scripted mode shows them; their ids never reach a backend. Live, the demo site's own
 * personas replace them, named as the backend names them.
 */
export const PLAYGROUND_PERSONAS: { id: string; name: string; description: string }[] = [
  {
    id: "sample-skeptical-developer",
    name: "Skeptical Developer",
    description: "Senior engineer. Wants precise, verifiable answers and distrusts hype.",
  },
  {
    id: "sample-enterprise-buyer",
    name: "Enterprise Buyer",
    description: "Decision-maker scanning for business value, security and compliance.",
  },
  {
    id: "sample-first-time-user",
    name: "First-time User",
    description: "New to the product. Needs plain, jargon-free explanations.",
  },
];

/** T1378: the words of the content-fit demo, its offline sample verdict included. */
export const CONTENT_FIT_DEMO = {
  // Scripted offline verdict (keeps the tab alive without a backend), for its sample text.
  sample: {
    content:
      "Our platform leverages best-in-class synergies to operationalize a paradigm-shifting, " +
      "cloud-native fabric that unlocks turnkey, mission-critical value at scale.",
    summary: "Dense with buzzwords and abstract claims; this reader wants concrete, verifiable specifics.",
    fits: ["Signals ambition and scale"],
    misfits: [
      { span: "leverages best-in-class synergies", reason: "jargon", suggestion: "works well together" },
      { span: "paradigm-shifting", reason: "jargon", suggestion: "a genuinely new approach" },
      { span: "turnkey, mission-critical value", reason: "too-complex", suggestion: "ready-to-use, important results" },
    ],
  },
  noPersonas: "This demo site offers no personas to validate as.",
  failed: "Couldn't validate this content right now. Try again.",
  validateAs: "Validate as",
  contentLabel: "Content to validate",
  placeholder: "Paste a paragraph and see if it lands for this reader…",
  validate: "Validate content",
  fitsHeading: "What lands",
  misfitsHeading: "What doesn't",
  fallbackNote: "Readability-only score (live AI verdict unavailable).",
  liveHint: "See the same content through a persona's eyes: a fit score, what lands, and the exact phrases that miss.",
  offlineHint: "Sample verdict shown offline. Connect the live demo for a real AI content-fit check.",
};

/** T1378: the words of the home's "go deeper" cards; their links stay in the component. */
export const DEPTH_LINKS = {
  eyebrow: "Go deeper",
  title: "The detail lives on its own page",
  description: "Each of these has a page of its own. Pick the one that answers your next question.",
  cards: {
    how: {
      title: "How it answers a question",
      body: "Retrieve from your sites, rerank, answer with inline citations, and refuse when the sources do not support an answer.",
      links: ["RAG, step by step"],
    },
    developers: {
      title: "Build it into your front end",
      body: "The playground above runs on @viglet/turing-sdk, the zero-dependency JavaScript SDK. React hooks and components are in @viglet/turing-react-sdk.",
      links: ["JavaScript SDK", "React SDK"],
    },
    nativeTools: {
      title: "Agents, tools, skills and MCP",
      body: "Agents call your tools, run skills in a sandbox, use the tools your model provider ships, and speak the Model Context Protocol.",
      links: ["Automate it"],
    },
    cli: {
      title: "Ship agents from your terminal",
      body: "The turing CLI scaffolds a project, runs a local stack, deploys agents, flows and tools, and runs eval suites in CI.",
      links: ["CLI reference"],
    },
    marketplace: {
      title: "Start from a working example",
      body: "Three example search sites, each with its own data and front end.",
    },
  },
};

/** T1378: the words of the home's closing call to action. */
export const CTA_SECTION = {
  title: "Own your AI search stack",
  body: "Open source, self-hosted, and works with the LLM provider you choose, local models included. Stand up the full platform in one command and ship cited AI answers over your own content, with the index stored on your own infrastructure.",
  docsCta: "Read the docs",
  tryCta: "Try it live",
};

/** T1381: the home's proof strip: real, verifiable capability facts, not vanity metrics. */
export const STATS: { value: string; label: string }[] = [
  { value: "Apache 2.0", label: "Open source, no license fee" },
  { value: "8 LLM providers", label: "Plus any OpenAI-compatible endpoint" },
  { value: "3 engines", label: "Solr · Elasticsearch · Lucene" },
  { value: "Agents + RAG", label: "Tools · Skills · MCP" },
];

/** T1378: the heading of the home's providers strip. */
export const PROVIDERS_SECTION = {
  heading: "Pluggable LLM providers & search engines",
};

export interface Pillar {
  icon: LucideIcon;
  iconClass: string;
  step: string;
  title: string;
  description: string;
  tags: string[];
  /** Detail-page slug under /features/. */
  slug: string;
}

/** The platform in four outcomes: Search it → Ask it → Automate it → Run it. */
export const PILLARS: Pillar[] = [
  {
    icon: Search,
    iconClass: "from-[#d97706] to-[#f59e0b]",
    step: "Search it",
    title: "Production search over your content",
    description:
      "Faceted, multilingual, typo-tolerant search on Solr, Elasticsearch or Lucene, with field manifests as code, currency/number localization and coverage observability.",
    tags: ["Facets", "Hybrid RRF", "Autocomplete", "i18n"],
    slug: "search",
  },
  {
    icon: Sparkles,
    iconClass: "from-[#059669] to-[#10b981]",
    step: "Ask it",
    title: "RAG & chat with answers you can audit",
    description:
      "Retrieval-augmented generation with a pluggable reranker (LLM, cross-encoder or Cohere) and an embedded vector store. Answers stream token-by-token with inline citations that trace back to the source passage, plus an optional groundedness check and a deterministic “not in this site” refusal.",
    tags: ["RAG", "Reranker", "Citations", "Groundedness"],
    slug: "ask",
  },
  {
    icon: Bot,
    iconClass: "from-[#1a3a9e] to-[#4169E1]",
    step: "Automate it",
    title: "Agents with tools, skills & MCP",
    description:
      "Configurable AI agents that call your tools, run Anthropic-standard skills in a Docker sandbox and federate across MCP servers. Each provider's own server-side tools (web search, code execution, computer use, image generation) are opt-in per agent.",
    tags: ["Tool calling", "Skills", "MCP", "Native tools"],
    slug: "automate",
  },
  {
    icon: ServerCog,
    iconClass: "from-[#4f46e5] to-[#6366f1]",
    step: "Run it",
    title: "Self-hosted, your choice of LLM, your data",
    description:
      "Open source under Apache 2.0. Pick the LLM per agent (OpenAI, Anthropic, Google Gemini, AWS Bedrock, local Ollama, any OpenAI-compatible endpoint and more), run on Solr, Elasticsearch or embedded Lucene, and keep your own storage. Multi-tenant and observable, on your infrastructure.",
    tags: ["Apache 2.0", "Self-host", "Multi-tenant", "Pluggable LLMs"],
    slug: "run",
  },
];

export interface NativeTool {
  name: string;
  description: string;
  /** Provider names that expose this tool server-side. */
  providers: string[];
}

/**
 * Server-side built-in tools each provider runs in its own infrastructure.
 * Turing wires them into the agent loop with per-agent opt-in (no glue code,
 * no extra crawler). Verify provider availability (as of 2026.3).
 */
export const NATIVE_TOOLS: NativeTool[] = [
  {
    name: "Web search & grounding",
    description:
      "The model searches the live web (and Google grounding on Gemini) and grounds its answer. Citations flow into the same source-chip UI as your own RAG.",
    providers: ["OpenAI", "Anthropic", "Gemini"],
  },
  {
    name: "Code execution",
    description:
      "A managed Python sandbox runs alongside your own code interpreter for charts, data wrangling and computed answers, rendered inline.",
    providers: ["OpenAI", "Anthropic", "Gemini"],
  },
  {
    name: "Computer use",
    description:
      "A multi-turn screenshot/action loop behind a pluggable driver seam. The model browses and operates a UI to complete a task, with the same contract across all three vendors.",
    providers: ["OpenAI", "Anthropic", "Gemini"],
  },
  {
    name: "URL / web fetch",
    description:
      "The model pulls a URL or PDF named in the prompt directly in the provider's infrastructure, with no Viglet Turing crawler in the path.",
    providers: ["Anthropic", "Gemini"],
  },
  {
    name: "Image generation",
    description:
      "Images are generated inline in the answer as self-contained data URIs, with no separate artifact endpoint to host.",
    providers: ["OpenAI", "Gemini"],
  },
  {
    name: "File search",
    description:
      "Retrieval over a provider-hosted vector store, available as a built-in tool next to Viglet Turing's own search.",
    providers: ["OpenAI"],
  },
];

export interface ComparisonRow {
  feature: string;
  /** "yes" | "partial" | "no" | freeform short text */
  turing: string;
  saas: string;
  diy: string;
}

/** Honest, high-level comparison. Verify current vendor capabilities (as of 2026). */
export const COMPARISON_COLUMNS = {
  turing: "Viglet Turing",
  saas: "Hosted search SaaS",
  diy: "DIY (LangChain + vector DB)",
};

export const COMPARISON: ComparisonRow[] = [
  { feature: "Open source (Apache 2.0)", turing: "yes", saas: "no", diy: "partial" },
  { feature: "Self-host: data stays in your infra", turing: "yes", saas: "no", diy: "yes" },
  { feature: "Faceted enterprise search", turing: "yes", saas: "yes", diy: "build it" },
  { feature: "RAG + pluggable reranker", turing: "yes", saas: "partial", diy: "build it" },
  { feature: "Cited answers you can audit", turing: "yes", saas: "partial", diy: "build it" },
  { feature: "AI agents, tools & skills built in", turing: "yes", saas: "partial", diy: "build it" },
  { feature: "Native provider tools (web search, code, computer use)", turing: "yes", saas: "no", diy: "build it" },
  { feature: "Choice of LLM provider per agent", turing: "yes", saas: "partial", diy: "yes" },
  { feature: "Bring your own search engine", turing: "yes", saas: "no", diy: "partial" },
];

export interface SearchDoc {
  title: string;
  type: string;
  snippet: string;
}

/**
 * Sample corpus for the in-page interactive demo (client-side filtering).
 * Goes live once pointed at a public Turing instance (see ROADMAP T477/T478).
 */
export const SEARCH_DOCS: SearchDoc[] = [
  { title: "Reset your account password", type: "Help", snippet: "Step-by-step guide to recover access via the self-service portal and SSO." },
  { title: "Enterprise plan: SSO & audit logs", type: "Pricing", snippet: "SAML/OIDC single sign-on, SCIM provisioning and exportable audit trails." },
  { title: "REST API: search endpoint", type: "Docs", snippet: "POST /api/sn/{site}/search with facets, pagination and locale support." },
  { title: "Connecting Adobe AEM content", type: "Guide", snippet: "Crawl and index AEM pages and assets into a semantic navigation site." },
  { title: "Data residency & compliance", type: "Security", snippet: "Self-hosted deployment keeps all content and embeddings inside your network." },
  { title: "Build a chat agent over your docs", type: "Tutorial", snippet: "Wire useTuringChat to an agent with search tools and stream cited answers." },
  { title: "Hybrid ranking (RRF) explained", type: "Docs", snippet: "Combine BM25 and vector scores with reciprocal rank fusion for relevance." },
  { title: "Importing a product catalog", type: "Guide", snippet: "Provision fields from a manifest and bulk-index a structured catalog." },
  { title: "Webhooks for human handoff", type: "Docs", snippet: "Forward a conversation to a human channel when a slot is captured." },
  { title: "Self-host with Docker Compose", type: "Ops", snippet: "Run the full Viglet Turing stack locally with turing dev in one command." },
];

/**
 * The SN site the AEM page's live demo pins on the public demo instance. Must
 * match the seeded site name in `viglet/cloud → docker/demo-seed-src/wknd/`
 * (`wknd-publish_content.json`). Until that seed is deployed the demo falls
 * back to WKND_SEARCH_DOCS below.
 */
export const WKND_DEMO_SITE = "wknd-publish";

/**
 * Offline fallback corpus for the AEM page's WKND demo: a slice of the Adobe
 * WKND reference site (indexed live via the Dumont AEM connector). Mirrors the
 * kind of content the live `wknd-publish` site returns; URLs resolve on the
 * public WKND publish site, wknd.site.
 */
export const WKND_SEARCH_DOCS: SearchDoc[] = [
  { title: "Bali Surf Camp", type: "Adventure", snippet: "Home to the best right-handers in Bali: big-wave surfing at Nusa Dua for advanced surfers." },
  { title: "Beervana in Portland", type: "Adventure", snippet: "A craft-beer tour through Oregon's Willamette Valley, from taprooms to hop farms." },
  { title: "Yosemite Backpacking", type: "Adventure", snippet: "A guided multi-day trek across granite domes, alpine meadows and giant sequoias." },
  { title: "Ski Touring Mont Blanc", type: "Adventure", snippet: "Backcountry ski touring across the Chamonix valley beneath Western Europe's highest peak." },
  { title: "Napa Wine Tasting", type: "Adventure", snippet: "A weekend of cellar-door tastings and vineyard tours through California wine country." },
  { title: "Arctic Surfing", type: "Magazine", snippet: "Chasing cold-water swells inside the Arctic Circle: wetsuits, aurora and empty line-ups." },
  { title: "Western Australia Road Trip", type: "Magazine", snippet: "Coast-to-outback across WA: quokkas, karri forests and the Coral Coast." },
  { title: "Guide to LA Skateparks", type: "Magazine", snippet: "The bowls, ledges and DIY spots that shaped Southern California skate culture." },
  { title: "About WKND", type: "Page", snippet: "A collective of outdoors, music, crafts, adventure-sports and travel enthusiasts sharing experiences." },
  { title: "WKND Adventures & Travel", type: "Page", snippet: "Browse curated surf, ski, cycling and camping adventures around the world." },
];

export interface Provider {
  name: string;
  color: string;
}

export const PROVIDERS: Provider[] = [
  { name: "OpenAI", color: "#10a37f" },
  { name: "Anthropic Claude", color: "#d9774f" },
  { name: "Google Gemini", color: "#4285f4" },
  { name: "AWS Bedrock", color: "#ff9900" },
  { name: "Ollama", color: "#64748b" },
  { name: "Apache Solr", color: "#d9411e" },
  { name: "Elasticsearch", color: "#f59e0b" },
  { name: "Lucene + Vectors", color: "#8b5cf6" },
  { name: "MCP Server", color: "#4169E1" },
];

export interface LinkCard {
  title: string;
  description: string;
  href: string;
  tag: string;
}

export const MARKETPLACE: LinkCard[] = [
  {
    title: "Mythical Creatures",
    description:
      "A fantasy bestiary search site with dragons, griffins and phoenixes. Faceted search plus a React SPA template.",
    href: withBase("/marketplace/mythical-creatures/"),
    tag: "Faceted · React",
  },
  {
    title: "Space Missions",
    description:
      "Historic and fictional space missions with semantic search over mission data, crews and launch details.",
    href: withBase("/marketplace/space-missions/"),
    tag: "Semantic · Data",
  },
  {
    title: "Vinyl Records",
    description:
      "A vinyl records catalog: browse albums by artist, genre, year and label with a retro template.",
    href: withBase("/marketplace/vinyl-records/"),
    tag: "Catalog · Retro",
  },
];

/* -------------------------------------------------------------------------- */
/* Audience split: one path for developers, one for enterprise buyers         */
/* -------------------------------------------------------------------------- */

export interface Audience {
  eyebrow: string;
  title: string;
  body: string;
  points: string[];
  primary: { label: string; href: string };
  secondary: { label: string; href: string };
}

export const AUDIENCES: Audience[] = [
  {
    eyebrow: "For developers",
    title: "Own your search stack, from npx to prod",
    body: "Open source and self-hosted, with SDKs that drop into your app.",
    points: [
      "Local stack in one command: npx @viglet/turing-cli init",
      "React SDK + zero-dependency vanilla-JS SDK (headless)",
      "Bring your own LLM and search engine",
      "Vendor-neutral funnel analytics to your own GA4, GTM, Segment or Matomo, zero-config",
      "Self-host with one docker run. No account, no telemetry",
    ],
    primary: { label: "Get started", href: withBase("/docs/") },
    secondary: { label: "Try it live", href: withBase("/#playground") },
  },
  {
    eyebrow: "For enterprises",
    title: "Production AI search on your own infrastructure",
    body: "For regulated, content-heavy organizations that need control over their data.",
    points: [
      "Your content, embeddings and query logs are stored on your own infrastructure",
      "Index Adobe Experience Manager (AEM 6.5 and AEM as a Cloud Service) pages, Content Fragments and DAM assets on publish, plus WordPress, databases and files",
      "SSO, encrypted secrets, your choice of LLM provider (including fully local models)",
      "Cited, auditable answers you can trace to the source",
    ],
    primary: { label: "AEM AI Search", href: withBase("/aem-search/") },
    secondary: { label: "Security & data residency", href: withBase("/security/") },
  },
];

/* -------------------------------------------------------------------------- */
/* WordPress and WooCommerce page (/wordpress) · T1251                         */
/* -------------------------------------------------------------------------- */

/**
 * The /wordpress page, told as the demo store's story: each chapter is one step the
 * recorded story plays live against Turing, and its picture is a still from that
 * recording (public/wordpress/chapter-N.webp). A capability the story does not play
 * is not a chapter here.
 */
export interface StoryChapter {
  title: string;
  feature: string;
  body: string;
  alt: string;
}

export const WORDPRESS_STORY: StoryChapter[] = [
  {
    title: "Arrives",
    feature: "Popular searches",
    body: "Before she types, the week's searches that found something sit under the box as chips, so the catalog shows at a glance. A search that found nothing never becomes a chip.",
    alt: "The demo store's search page with popular-search chips under the box.",
  },
  {
    title: "Says what she needs",
    feature: "A sentence becomes filters",
    body: "“light rain jacket under $400” sets the price filter, says back Understood: Price ≤ 400, and keeps the words that are left in the box. A misspelt name is offered its correction.",
    alt: "Search results for a sentence, with the price filter it set shown as understood.",
  },
  {
    title: "Asks",
    feature: "Answers with their sources",
    body: "The Site assistant answers from the shop's own guides and products and lists what it read. Asked what size of backpack a night in a hut needs, it cites the backpack guide.",
    alt: "The Site assistant's answer to a question, with the guide it cites below it.",
  },
  {
    title: "Compares",
    feature: "Side by side, with a summary",
    body: "Compare, ticked on the search results, opens the products together: the rows that differ are marked, and a summary written by AI from the table sits above it, labelled as such.",
    alt: "A rain jacket, gloves and trousers compared in a table, with an AI summary above it.",
  },
  {
    title: "Builds the kit",
    feature: "A plan becomes a kit",
    body: "She describes the trip, and the catalog copilot stages products by need, each priced and stocked by WooCommerce, with the journal guides that cover the plan. One click puts the kit in the cart.",
    alt: "A kit staged by need for a two-day trip, each product with its price.",
  },
  {
    title: "Checks one item",
    feature: "Related, by meaning",
    body: "On a product's page, Related shows the products and guides most like it, and the copilot under the product answers her question with the products it cites.",
    alt: "A product page with Related products and guides and the catalog copilot.",
  },
  {
    title: "Buys",
    feature: "WooCommerce's own checkout",
    body: "The cart and checkout are the store's own: prices and the total come from WooCommerce, never from the model. The demo pays with an offline method, so an order is placed and nothing is charged.",
    alt: "The WooCommerce checkout with the kit in the order summary.",
  },
  {
    title: "Backstage",
    feature: "What the owner sees",
    body: "WordPress's own search finds nothing for “raincoat”; Viglet Turing finds the rain jackets through a synonym. Search insights list what was searched and what found nothing, and one click turns a miss into a synonym.",
    alt: "Search tuning in wp-admin with the synonym just added from Search insights.",
  },
];

/** A language the plugin video was cut in. */
export type WordPressVideoLang = "pt-BR" | "en";

/**
 * The plugin video, one YouTube id per cut. The pt-BR cut is published first; until the
 * English id is filled in, every visitor gets pt-BR. The poster is
 * public/wordpress/video-<lang>.jpg, the thumbnail the video was published with.
 */
export const WORDPRESS_VIDEOS: Record<WordPressVideoLang, { id: string | null; label: string; title: string }> = {
  "pt-BR": {
    id: "UVoQXGcd-aI",
    label: "Português",
    title: "Viglet Turing para WordPress e WooCommerce: a loja de demonstração",
  },
  en: {
    id: null,
    label: "English",
    title: "Viglet Turing for WordPress and WooCommerce: the demo store",
  },
};

export const WORDPRESS_FAQ: { q: string; a: string }[] = [
  {
    q: "Does the plugin need Viglet Dumont?",
    a: "No. The plugin talks to Viglet Turing directly: it indexes posts, pages, custom post types and WooCommerce products into a Viglet Turing site and searches it from WordPress. Viglet Dumont is the connector platform for the sources WordPress is not, such as AEM, databases and file shares.",
  },
  {
    q: "What does it index?",
    a: "Posts, pages, custom post types and WooCommerce products, with their taxonomies and product fields provisioned as facets. It keeps the index in step as content is published, updated and deleted.",
  },
  {
    q: "Do the answers need a language model?",
    a: "The cited answers, the shopping copilot and the Site assistant use the language model configured in Viglet Turing, and stay hidden on a Viglet Turing that has none. Search as you type, filters, related products and search insights work without one.",
  },
  {
    q: "Can the model change a price?",
    a: "No. Prices, stock and the cart total always come from WooCommerce. The copilot stages products the catalog holds; it never writes a price.",
  },
  {
    q: "Can I try it without installing anything?",
    a: "Yes. The demo store opens in WordPress Playground, in your browser, with the plugin installed and pointed at a Viglet Turing that holds the demo catalog.",
  },
];

/* -------------------------------------------------------------------------- */
/* Security & data residency page (/security)                                 */
/* -------------------------------------------------------------------------- */

/** T1378: the words of /wordpress/ around its story, video and questions. */
export const WORDPRESS_PAGE = {
  demoCta: "Try the demo store in your browser",
  storyEyebrow: "One shopper, one visit",
  storyTitle: "Her first two days on the fells, in eight steps",
  storyLead: "Tarnfell is a demo outdoor shop: every product and guide is invented, and everything else is the plugin and Viglet Turing running. Each picture is taken from the recorded story.",
  installEyebrow: "On your own store",
  installTitle: "Install it, point it at Viglet Turing, reindex",
  installBody: "The plugin indexes posts, pages, custom post types and WooCommerce products, provisions their fields as facets, and keeps the index in step as content changes. The answers, the copilot and the assistant use the language model configured in Viglet Turing, and stay hidden on a Viglet Turing that has none.",
  faqTitle: "WordPress teams ask us",
  beyondBody: "Search more than one site? Viglet Dumont indexes Adobe Experience Manager, databases, file shares and any REST source into the same Viglet Turing, so one answer can cite a product, a policy PDF and a page together.",
  eyebrow: "Viglet Turing for WordPress and WooCommerce",
  title: "Search that understands what a shopper means, answered from your own catalog",
  description: "A WordPress plugin that indexes posts, pages and WooCommerce products into Viglet Turing, then puts search as you type, filters, cited answers, a shopping copilot and search insights on the site. Open source, Apache 2.0.",
  installCta: "Install the plugin",
  docsCta: "Read the plugin's docs",
  runCta: "Run Viglet Turing",
  dumontCta: "Viglet Dumont",
  aemCta: "AEM AI Search",
  chapter: "Chapter",
  beyondTitle: "Beyond WordPress",
};

/** T1378: the words around /wordpress/'s video. */
export const WORDPRESS_VIDEO = {
  privacy: "Plays from YouTube (youtube-nocookie.com) after you press play.",
  play: "Play the video:",
  languages: "Video language",
};

export interface SecurityPoint {
  icon: LucideIcon;
  iconClass: string;
  title: string;
  body: string;
}

export const SECURITY_POINTS: SecurityPoint[] = [
  {
    icon: Server,
    iconClass: "from-[#1a3a9e] to-[#4169E1]",
    title: "Your data is stored on your own infrastructure",
    body: "Viglet Turing is self-hosted. Indexed content, embeddings and query logs live on your own infrastructure. No SaaS tier collects them and no telemetry phones home. Prompts and retrieved passages go only to the model provider you configure, or nowhere with a local model.",
  },
  {
    icon: Globe,
    iconClass: "from-[#059669] to-[#10b981]",
    title: "Data residency by construction",
    body: "You run it, so your data stays in the region and account you already control. There is no data-processing addendum to negotiate and no cross-border transfer to reason about.",
  },
  {
    icon: KeyRound,
    iconClass: "from-[#4f46e5] to-[#6366f1]",
    title: "SSO & encrypted secrets",
    body: "Put the admin console behind your identity provider over OIDC single sign-on (Keycloak-based). Provider API keys and credentials are stored encrypted at rest.",
  },
  {
    icon: EyeOff,
    iconClass: "from-[#d97706] to-[#f59e0b]",
    title: "Keep even the LLM in-house",
    body: "Run fully local models (Ollama) or an OpenAI-compatible endpoint inside your network, so prompts and content never reach a third-party model provider.",
  },
  {
    icon: ShieldCheck,
    iconClass: "from-[#0ea5e9] to-[#4169E1]",
    title: "Auditable, open source",
    body: "Every line is Apache 2.0. Your security team can read what it does, pin a version and build it themselves.",
  },
  {
    icon: Lock,
    iconClass: "from-[#8b5cf6] to-[#6366f1]",
    title: "Small attack surface",
    body: "CSRF protection, a read-only public search/chat surface with every write and admin endpoint behind authentication, and sandboxed (Docker) code execution and skills.",
  },
];

/** T1378: the words of /security/ around its points and questions. */
export const SECURITY_PAGE = {
  eyebrow: "Data residency for regulated industries",
  title: "Self-hosted AI search and RAG: your content stays on your own infrastructure",
  description:
    "A search SaaS asks you to trust its compliance badges with your content and your users' queries. Viglet Turing is self-hosted: the index and its data are stored on your infrastructure, so security inherits the controls you already run. Open source, your choice of LLM (local models included), your region.",
  docsCta: "Deployment & security docs",
  selfHostCta: "Self-host in one command",
  boundaryTitle: "Don't trust a vendor's boundary. Remove it",
  boundaryBody:
    "SOC 2 and GDPR paperwork exist because a hosted vendor holds your data. When you self-host, that boundary disappears: your content, embeddings and query logs stay inside the account, region and controls you already operate. Nothing is transferred, and nothing has to be audited on someone else's word.",
  pointsTitle: "How Viglet Turing keeps you in control",
  pointsLead: "What the software does, and what you can check in its source.",
  faqTitle: "Data residency questions",
  faqLead: "What regulated teams ask before they put AI search over their content.",
  scopeTitle: "What self-hosting means for your compliance",
  scopeBody:
    "Viglet Turing is software you run, not a service we operate, so it has no SOC 2 report of its own to hand you, and it doesn't need one. Deployed inside your environment, it runs under the certifications, network controls, logging and data-residency guarantees your infrastructure already carries. You keep the audit trail; we keep the source open so your team can verify every claim on this page.",
  scopeList: [
    "Self-hosted under Apache 2.0",
    "Content, embeddings & query logs stay on-prem",
    "Bring your own LLM, or run fully local",
    "No telemetry, no phone-home",
  ],
  aemCta: "See it for AEM",
  compareCta: "Compare the alternatives",
};

export interface SecurityFaqItem {
  q: string;
  a: string;
}

/**
 * Data-residency questions, phrased the way a buyer (or an assistant on their
 * behalf) asks them. Emitted as FAQPage JSON-LD too. Claims only what the
 * software does.
 */
export const SECURITY_FAQ: SecurityFaqItem[] = [
  {
    q: "Is there an AI agent platform that preserves data residency?",
    a: "Yes. Viglet Turing is self-hosted, so its search index, embeddings, agent conversations and query logs live in the infrastructure and region you deploy it to. Agents, tools, skills and MCP servers run inside that deployment, and an agent only reaches an outside service you configure it to call.",
  },
  {
    q: "Which LLM should a regulated industry use when data residency is required?",
    a: "Viglet Turing is not an inference provider; it lets you pick one per agent. Keep prompts in-house with a local model through Ollama or any OpenAI-compatible endpoint you host, or use a cloud provider you can pin to a region, such as AWS Bedrock or Google Vertex AI. Switching providers does not change where your content and index live.",
  },
  {
    q: "Can I run RAG and AI search without sending content to a vendor's cloud?",
    a: "Yes. Connectors index your content into Solr, Elasticsearch or an embedded Lucene index on your own servers, and retrieval, ranking and citations happen there. With a local model, nothing in the answer path leaves your network.",
  },
  {
    q: "Does Viglet Turing send telemetry or usage data back to Viglet?",
    a: "No. There is no telemetry and no phone-home. The code is Apache 2.0, so your security team can read it, pin a version and build it themselves.",
  },
  {
    q: "Does Viglet Turing have SOC 2 or GDPR certification?",
    a: "Viglet Turing is software you run, not a service we operate, so there is no hosted environment to certify. Deployed in your environment, it runs under the certifications, network controls and data-processing terms your infrastructure already carries.",
  },
];

/* -------------------------------------------------------------------------- */
/* Feature detail pages (/features/{slug})                                    */
/* -------------------------------------------------------------------------- */

export interface FeatureSection {
  title: string;
  body: string;
}

export interface FeatureCode {
  caption: string;
  lang: string;
  code: string;
}

export interface FeatureLink {
  label: string;
  href: string;
}

export interface FeatureFaqItem {
  q: string;
  a: string;
}

/** The deeper page that owns this feature's subject, linked as "Go deeper". */
export interface FeatureRelated extends FeatureLink {
  body: string;
}

export interface FeatureDetail {
  slug: string;
  /** Reuses the pillar's step label as the eyebrow ("Search it", …). */
  eyebrow: string;
  /** Page H1. */
  title: string;
  /** Hero paragraph. */
  lede: string;
  sections: FeatureSection[];
  code?: FeatureCode;
  docs: FeatureLink;
  demo?: FeatureLink;
  /** When true, the page renders the full native-provider-tools grid. */
  showNativeTools?: boolean;
  /** T1095: questions only this page answers (also emitted as FAQPage JSON-LD). */
  faq: FeatureFaqItem[];
  /** T1095: the deeper page on this subject. */
  related: FeatureRelated;
  /** SEO. */
  metaTitle: string;
  metaDescription: string;
}

/** Keyed by slug: the single source of truth for the four deep-dive pages. */
export const FEATURE_DETAILS: Record<string, FeatureDetail> = {
  search: {
    slug: "search",
    eyebrow: "Search it",
    title: "Production enterprise search over your own content",
    lede: "Faceted, multilingual, typo-tolerant search on the engine you already run (Apache Solr, Elasticsearch or an embedded Lucene index) behind one query API. The index and the query logs stay on your infrastructure.",
    sections: [
      {
        title: "One query API, three engines",
        body: "Point each search site at Solr, Elasticsearch or the built-in Lucene index and query them all through the same REST API. Swap engines per site without touching your front-end; the search-engine plugin layer abstracts the difference.",
      },
      {
        title: "Faceted, multilingual & typo-tolerant",
        body: "Facets, locale-aware analyzers (English, Portuguese, Spanish, Catalan), autocomplete, spell-check and currency/number localization ship in the box.",
      },
      {
        title: "Schema as code",
        body: "Describe a site's fields in a versioned manifest and POST it. Viglet Turing converges the live schema to match, with a diff planner that flags breaking changes before they run. No schema yet? Derive a draft from sample documents.",
      },
      {
        title: "Hybrid ranking that fuses keyword + vector",
        body: "Opt into hybrid ranking and Viglet Turing reorders results with Reciprocal Rank Fusion over BM25 and per-site vector scores, so semantic matches rank well and exact matches still count.",
      },
      {
        title: "Coverage you can see",
        body: "A field-coverage view shows what percentage of your documents actually populate each field, so you catch a half-indexed catalog before your users do.",
      },
    ],
    code: {
      caption: "Search a site with facets, pagination and locale",
      lang: "bash",
      code: String.raw`curl -X POST https://your-host/api/sn/products/search \
  -H "Content-Type: application/json" \
  -d '{
    "q": "wireless headphones",
    "rows": 20,
    "fq": ["brand:Acme", "price:[100 TO 300]"],
    "_setlocale": "en_US"
  }'`,
    },
    docs: { label: "Search & connectors docs", href: withBase("/docs/enterprise-search/") },
    demo: { label: "Try a live faceted demo", href: withBase("/marketplace/mythical-creatures/") },
    faq: [
      {
        q: "Do I need Solr or Elasticsearch to start?",
        a: "No. A site can use the embedded Lucene index that runs inside Viglet Turing, so a single container is a working search stack. Move the site to Solr or Elasticsearch later; the query API and your front end stay the same.",
      },
      {
        q: "How does hybrid keyword and vector ranking work?",
        a: "It is opt-in per site. With hybrid ranking on, Viglet Turing runs the keyword query and a vector query over the site's own embeddings, then merges the two lists with Reciprocal Rank Fusion. Sites that leave it off keep plain keyword ranking.",
      },
      {
        q: "Can I keep my synonyms when I move from Algolia?",
        a: "Yes. Synonyms are native, query-time and need no reindex, and the admin can import an Algolia synonym export. Multi-word synonyms such as \"home office\" expand as phrases.",
      },
      {
        q: "How do I define a site's fields?",
        a: "Write them in a versioned manifest and POST it. Viglet Turing plans the change, shows what would break, and converges the live schema. With no schema yet, it can draft a manifest from sample documents for you to review.",
      },
    ],
    related: {
      label: "Switching from Algolia or Elasticsearch?",
      href: withBase("/migrate/"),
      body: "Concept mapping, a three-step import path and what changes in your front end.",
    },
    metaTitle: "Enterprise Search on Solr, Elasticsearch & Lucene | Viglet Turing",
    metaDescription:
      "Faceted, multilingual, typo-tolerant enterprise search on Solr, Elasticsearch or embedded Lucene: one query API, schema as code, hybrid keyword + vector ranking, all self-hosted.",
  },

  ask: {
    slug: "ask",
    eyebrow: "Ask it",
    title: "RAG & chat with answers you can audit",
    lede: "Retrieval-augmented generation grounded in your content. Every answer streams back with inline citations to the exact source passage. Relevance gates, an optional groundedness check and a deterministic refusal cover the case where the answer isn't in your data.",
    sections: [
      {
        title: "Grounded answers with real citations",
        body: "Retrieval metadata flows end-to-end: every cited chunk carries its source, title, URL and score out to the UI as source chips, so a reader can click through to the passage the model used. It is provider-agnostic, because the citations come from your retrieval and not from a vendor's citation API.",
      },
      {
        title: "Pluggable reranker",
        body: "Pick the reranker that fits your budget: an LLM reranker, a local cross-encoder or a managed service like Cohere. All of them sit behind a fail-open interface, so a reranker outage does not break search.",
      },
      {
        title: "Relevance gate & honest refusal",
        body: "A configurable similarity floor drops weak matches. When nothing clears the bar, the chat short-circuits to a localized “this isn't covered here” answer without calling the LLM.",
      },
      {
        title: "Optional groundedness check",
        body: "Turn on a post-generation faithfulness audit, and any answer the check can't support gets a low-confidence caveat appended.",
      },
      {
        title: "Embedded vector store, streamed responses",
        body: "Use the built-in Lucene KNN vector store or your engine's own vectors, fused with keyword search via RRF. Answers stream token-by-token over SSE.",
      },
    ],
    code: {
      caption: "Stream a grounded, cited answer with the React SDK",
      lang: "tsx",
      code: `import { useTuringChat } from "@viglet/turing-react-sdk";

function Assistant() {
  const { messages, send } = useTuringChat({ agent: "support" });
  // each assistant message carries .sources[] (the cited passages)
  return <ChatThread messages={messages} onSend={send} />;
}`,
    },
    docs: { label: "RAG & chat docs", href: withBase("/docs/rag-chat/") },
    faq: [
      {
        q: "Where do the citations come from?",
        a: "From your own retrieval, not from a model vendor's citation feature. Each passage the answer used carries its source, title, URL and score to the UI, so citations work the same with every supported LLM provider.",
      },
      {
        q: "What happens when the answer is not in my content?",
        a: "If no passage clears the similarity floor, the chat answers that the topic is not covered here, in the visitor's language, without calling the LLM. A strict grounding mode keeps an agent from answering outside the retrieved content at all.",
      },
      {
        q: "Can I do RAG without embeddings?",
        a: "Yes, for structured content. In vectorless mode, a question is turned into filters over the fields you declared and answered with citations from the matching records, with no embeddings to compute or store.",
      },
      {
        q: "Which rerankers can I use?",
        a: "An LLM reranker, a local cross-encoder or Cohere's managed reranker. They sit behind a fail-open interface: if the reranker is down, results come back in retrieval order instead of failing.",
      },
    ],
    related: {
      label: "Viglet Turing vs a DIY LangChain RAG stack",
      href: withBase("/compare/"),
      body: "What you would otherwise build and run yourself, side by side with Algolia, Coveo and Elasticsearch.",
    },
    metaTitle: "RAG & Cited AI Chat over Your Content | Viglet Turing",
    metaDescription:
      "Retrieval-augmented generation with inline citations, a pluggable reranker (LLM, cross-encoder or Cohere), relevance gating, groundedness checks and SSE streaming. Self-hosted RAG you can audit.",
  },

  automate: {
    slug: "automate",
    eyebrow: "Automate it",
    title: "Agents with tools, skills, MCP & native provider tools",
    lede: "Configurable AI agents that call your tools, run Anthropic-standard skills in a Docker sandbox and federate across MCP servers. Each provider's own server-side tools can be switched on per agent.",
    sections: [
      {
        title: "Your tools, your logic",
        body: "Define custom tools in Groovy with helpers for HTTP calls, in-process Viglet Turing search and conversation slots. Tools hot-reload and can be tested from the admin without a restart.",
      },
      {
        title: "Anthropic-standard skills in a sandbox",
        body: "Drop in a skill folder (SKILL.md + scripts) and Viglet Turing runs it in an isolated Docker sandbox with progressive disclosure. It is the same skill format Claude uses, executed against a per-conversation workspace.",
      },
      {
        title: "MCP in both directions",
        body: "Connect agents to Model Context Protocol servers (with cross-vendor federation), and expose Viglet Turing's search as an MCP server so any MCP-aware client can query your content.",
      },
      {
        title: "Built-in code interpreter & chat flows",
        body: "Run Python in a hardened sandbox (native or Docker), and orchestrate multi-step conversations with a declarative flow DSL that includes slots, form capture, A/B testing and human handoff.",
      },
    ],
    showNativeTools: true,
    code: {
      caption: "Scaffold, run and deploy an agent with the CLI",
      lang: "bash",
      code: `npx @viglet/turing-cli init my-search
cd my-search
npx @viglet/turing-cli dev      # local stack
npx @viglet/turing-cli deploy   # push agents, flows, tools & skills`,
    },
    docs: { label: "Agents, tools & skills docs", href: withBase("/docs/agents/") },
    faq: [
      {
        q: "What is the difference between a tool and a skill?",
        a: "A tool is a function the agent calls, written in Groovy and run in-process. A skill is a folder (a SKILL.md plus scripts) that the agent discovers and runs in an isolated Docker sandbox, in the same format Claude uses.",
      },
      {
        q: "Can an existing OpenAI app talk to a Viglet Turing agent?",
        a: "Yes, through the OpenAI-compatible gateway once it is enabled. Point the app's base URL at Viglet Turing and ask for the model turing-agent:<id>; the agent answers with its own prompt, tools and grounding.",
      },
      {
        q: "Can an agent keep our brand voice across LLM providers?",
        a: "Attach a persona. It carries the required and forbidden vocabulary and the brand facts, and it stays with the agent when you change its LLM.",
      },
      {
        q: "Do the provider's server-side tools need code?",
        a: "No. Web search, web fetch, code execution and computer use are switched on per agent, once an admin has enabled them on the model instance.",
      },
    ],
    related: {
      label: "AI Personas: give your agents a brand voice",
      href: withBase("/persona/"),
      body: "Governed vocabulary, live brand facts over MCP and audience content-fit scoring.",
    },
    metaTitle: "AI Agents with Tools, Skills, MCP & Native Tools | Viglet Turing",
    metaDescription:
      "Build AI agents that call custom tools, run Anthropic-standard skills in a Docker sandbox, federate over MCP, and use OpenAI/Anthropic/Gemini native server-side tools, opt-in per agent. Self-hosted.",
  },

  run: {
    slug: "run",
    eyebrow: "Run it",
    title: "Self-hosted, your choice of LLM, your data",
    lede: "Open source under Apache 2.0. Choose the LLM provider per agent, run on Solr, Elasticsearch or embedded Lucene, and keep your own storage. Multi-tenant and observable, running on your own infrastructure.",
    sections: [
      {
        title: "Bring your LLM provider",
        body: "OpenAI, Anthropic Claude, Google Gemini (native SDK or OpenAI-compatible), Mistral, Cohere, AWS Bedrock, Google Vertex AI, local Ollama models and any OpenAI-compatible endpoint, behind one pluggable provider interface. Switch providers per agent; API keys are stored encrypted.",
      },
      {
        title: "Bring your search engine & storage",
        body: "Run on Apache Solr, Elasticsearch or embedded Lucene, and back assets with MinIO, the filesystem or nothing at all. Viglet Turing runs on the infrastructure you already operate.",
      },
      {
        title: "Multi-tenant by design",
        body: "Isolate tenants behind a single identity realm with tenant-owned infrastructure, gated behind a feature flag so a single-tenant deployment stays simple.",
      },
      {
        title: "Observable & operable",
        body: "Viglet Turing exposes Micrometer metrics, chat & conversion analytics, cache-hit gauges and per-tool latency percentiles.",
      },
      {
        title: "Measure the funnel in the analytics stack you already run",
        body: "Server metrics tell you the platform is healthy; the SDK tells you what your users do. It emits a vendor-neutral event for every funnel step: query, no-results, result click, chat start, conversion and abandonment. A GA4 / Google Tag Manager sink detects the gtag / dataLayer your page already loads (Adobe Edge Delivery Services included), so it works with no extra config, and a generic escape hatch covers Segment, Matomo or Plausible. Cross-surface session stitching ties a chat lead back to the search that started it. It is your own tag on your own page, so you decide what is collected.",
      },
      {
        title: "Developer tooling",
        body: "A zero-dependency CLI (init / dev / deploy / eval / logs), official React and vanilla-JS SDKs, and YAML eval suites to gate agent and prompt changes in CI.",
      },
    ],
    code: {
      caption: "Pluggable storage & provider config (application.yaml)",
      lang: "yaml",
      code: `turing:
  storage:
    type: filesystem        # none | minio | filesystem
    filesystem:
      path: ./store/assets
  tenancy:
    enabled: false          # flip on for multi-tenant`,
    },
    docs: { label: "Deployment & configuration docs", href: withBase("/docs/deploy-operate/") },
    faq: [
      {
        q: "How do I run Viglet Turing on my own machine?",
        a: "One command: docker run -p 2700:2700 ghcr.io/openviglet/turing, then open the console on port 2700. A docker compose file in the repository brings up the full stack with Solr, MariaDB and monitoring.",
      },
      {
        q: "Can it run with no cloud LLM at all?",
        a: "Yes. Point the agents at local Ollama models or at any OpenAI-compatible server inside your network, and nothing in the answer path leaves it.",
      },
      {
        q: "Is multi-tenancy on by default?",
        a: "No. It sits behind a feature flag, so a single-team deployment stays a single application. Turn it on to isolate tenants behind one identity realm.",
      },
      {
        q: "How do I gate prompt and agent changes?",
        a: "Write YAML eval suites and run them with the CLI's eval command in CI, so a change that lowers answer quality fails the build before it ships.",
      },
    ],
    related: {
      label: "Security & data residency",
      href: withBase("/security/"),
      body: "Why self-hosting removes the vendor boundary, and the questions regulated teams ask first.",
    },
    metaTitle: "Self-Hosted, Your Choice of LLM, Open Source (Apache 2.0) | Viglet Turing",
    metaDescription:
      "Self-host enterprise AI search on your own infrastructure: OpenAI, Anthropic, Gemini, Bedrock, Ollama or any OpenAI-compatible LLM; Solr, Elasticsearch or embedded Lucene; pluggable storage, multi-tenant, observable, with a CLI and SDKs. Open source under Apache 2.0.",
  },
};

/** Ordered slugs for navigation / prerender. */
export const FEATURE_SLUGS = ["search", "ask", "automate", "run"] as const;

/* -------------------------------------------------------------------------- */
/* Migration landing (/migrate): "Switching from Algolia / Elasticsearch?"    */
/* §XXVII.3 / T479. Meilisearch/Supabase pattern: a concept-mapping table,     */
/* a concrete import path, and the "your data stays in your infra" angle.     */
/* -------------------------------------------------------------------------- */

/** T1378: the words of /migrate/ around its map, features and outcomes. */
export const MIGRATE_PAGE = {
  commandTitle: "Point it at your live index",
  commandBody: "reads your Elasticsearch mappings or Algolia settings, turns them into a Viglet Turing schema, and streams the records across in a single step. And it's cautious by design:",
  mapTitle: "Everything you rely on carries over",
  mapLead: "The concepts map almost one-to-one. Where a hosted feature is paid, beta or vendor-locked, Viglet Turing ships the equivalent in the box, on the search engine you already operate.",
  mapNote: "High-level mapping as of 2026; verify current vendor capabilities.",
  outcomesTitle: "And you come out ahead",
  dataTitle: "And your data stays on your own infrastructure",
  dataBody: "A hosted SaaS keeps your index, and increasingly your users' queries, in someone else's cloud. Viglet Turing runs on your own hardware: documents, embeddings and query logs stay put.",
  eyebrow: "Migrate to Viglet Turing",
  title: "Switching from Algolia or Elasticsearch is one command",
  description: "Keep the faceted, typo-tolerant search your team relies on, add RAG, cited chat and agents, and run it all on your own infrastructure. No rewrite, no lock-in, no per-record bill.",
  guideCta: "Read the migration guide",
  tryCta: "Try it live",
  keepList: [
    "Self-hosted under Apache 2.0",
    "Content & embeddings stay on-prem",
    "Bring your own LLM & search engine",
    "No per-record or per-search billing",
  ],
};

export interface MigrationRow {
  /** The capability, phrased engine-neutrally. */
  concept: string;
  /** Algolia's name / mechanism for it. */
  algolia: string;
  /** Elasticsearch's name / mechanism for it. */
  elastic: string;
  /** The Viglet Turing equivalent. */
  turing: string;
}

/**
 * Honest concept mapping from the two engines teams most often switch from.
 * Verify current vendor capabilities (as of 2026). Kept defensible: where a
 * vendor's feature is paid/beta/hosted we say so rather than implying parity.
 */
export const MIGRATION_MAP: MigrationRow[] = [
  {
    concept: "Where documents live",
    algolia: "Index",
    elastic: "Index",
    turing: "Semantic Navigation (SN) site",
  },
  {
    concept: "A single record",
    algolia: "Record (JSON object)",
    elastic: "Document (_source)",
    turing: "Document, indexed via REST or a connector",
  },
  {
    concept: "Schema & field config",
    algolia: "Index settings (searchableAttributes…)",
    elastic: "Mappings",
    turing: "Field manifest as code (POST /api/sn/manifest)",
  },
  {
    concept: "Faceting",
    algolia: "attributesForFaceting",
    elastic: "Aggregations",
    turing: "Native facet fields, no extra query DSL",
  },
  {
    concept: "Typo tolerance",
    algolia: "typoTolerance",
    elastic: "Fuzzy queries",
    turing: "Typo-tolerant + spell-check in the box",
  },
  {
    concept: "Synonyms",
    algolia: "Synonyms API",
    elastic: "Synonym token filter",
    turing: "Engine synonyms (Solr / Elasticsearch)",
  },
  {
    concept: "Semantic / vector search",
    algolia: "NeuralSearch (paid add-on)",
    elastic: "kNN over dense_vector",
    turing: "Embedded Lucene KNN or your engine's vectors, fused via hybrid RRF",
  },
  {
    concept: "Relevance tuning",
    algolia: "Custom ranking + tie-breaking",
    elastic: "BM25 + function_score",
    turing: "BM25 + opt-in hybrid RRF (keyword + vector)",
  },
  {
    concept: "AI answers over your content",
    algolia: "Ask AI (hosted beta)",
    elastic: "ELSER + your own LLM glue",
    turing: "RAG, cited chat & agents built in",
  },
  {
    concept: "Front-end UI",
    algolia: "InstantSearch.js / React",
    elastic: "Build it (elasticsearch-js)",
    turing: "React SDK + zero-dep vanilla-JS SDK (headless)",
  },
  {
    concept: "Query API",
    algolia: "Hosted search API",
    elastic: "_search DSL",
    turing: "POST /api/sn/{site}/search on your host",
  },
  {
    concept: "Hosting & data residency",
    algolia: "Fully hosted SaaS",
    elastic: "Elastic Cloud or self-managed",
    turing: "Self-hosted: content & embeddings stored on your infra",
  },
];

export const MIGRATION_COLUMNS = {
  concept: "Concept",
  algolia: "Algolia",
  elastic: "Elasticsearch",
  turing: "Viglet Turing",
};

export interface MigrationOutcome {
  title: string;
  body: string;
}

/**
 * The payoff: what a team walks away with after the switch. Framed as
 * outcomes, not steps; the how-to lives in the docs.
 */
export const MIGRATION_OUTCOMES: MigrationOutcome[] = [
  {
    title: "The same search, plus hybrid ranking",
    body: "Faceting, typo tolerance and synonyms carry over, with hybrid keyword + vector ranking on top.",
  },
  {
    title: "AI answers, no glue code",
    body: "RAG, cited chat and agents over your own content ship in the box, with nothing to assemble or host separately.",
  },
  {
    title: "Your front-end barely changes",
    body: "Swap InstantSearch or elasticsearch-js for the React or zero-dependency vanilla-JS SDK. The same UI, on your infra.",
  },
];

/**
 * The one moment of code the page shows: `turing migrate` points at your live
 * index and moves schema + records in a single command. Full flag reference and
 * the manual REST path live in the docs; the page only needs the "wow".
 * Provided by the @viglet/turing-cli package (T479 / E.7).
 */
export const MIGRATION_CLI_CODE = {
  caption: "Schema and records move together",
  lang: "bash",
  code: `# Elasticsearch: mappings → schema, docs imported
turing migrate elasticsearch \\
  --index products --site Products

# Algolia: --use-llm infers types for schemaless data
turing migrate algolia \\
  --index catalog --site Catalog --use-llm`,
};

export interface MigrationCliFeature {
  /** Short reassurance headline. */
  title: string;
  /** One-line explanation. */
  body: string;
}

/** Trust signals for the cautious buyer: the switch is previewable and reversible. */
export const MIGRATION_CLI_FEATURES: MigrationCliFeature[] = [
  {
    title: "Preview before you commit",
    body: "--dry-run shows the schema Viglet Turing derived. Nothing is written until you're happy with it.",
  },
  {
    title: "Prove parity, then cut over",
    body: "compare replays your real queries against both engines and reports the relevance difference.",
  },
  {
    title: "Reshape fields on the way in",
    body: "--overrides-file renames, retypes or drops any field, and your source index stays unchanged.",
  },
];

/* -------------------------------------------------------------------------- */
/* Comparison / FAQ page (/compare): §XXVII.3 / T482.                         */
/* Deep, honest comparison vs Algolia, Coveo, Elasticsearch and a DIY RAG     */
/* stack                                                                      */
/* (LangChain + vector DB), plus an objection-answering FAQ. The Deep Agents  */
/* / AG-UI pattern: name the objection before the reader does, answer it      */
/* fairly, and say where each alternative genuinely wins.                     */
/* -------------------------------------------------------------------------- */

/** T1378: the words of /compare/ around its tables, cards and questions. */
export const COMPARE_PAGE = {
  matrixTitle: "One platform, measured against the alternatives",
  matrixLead: "A hosted SaaS locks your data in someone else's cloud. A raw engine or a DIY stack is months of application glue. Viglet Turing gives you production search and auditable AI in one deployable product.",
  matrixNote: "High-level comparison as of 2026; verify current vendor capabilities. “DIY” = assembling LangChain/LlamaIndex with a vector database yourself.",
  portalTitle: "Coveo vs Lucidworks Fusion, and the open-source option",
  portalLead: "Coveo is managed SaaS priced per query; Lucidworks Fusion is licensed, Solr-based and runs in your perimeter. Here is where each one stands, with Viglet Turing beside them.",
  postLink: "Coveo vs. Lucidworks Fusion (and an open-source option)",
  vendorsTitle: "Where each alternative wins, and where Viglet Turing fits",
  vendorsLead: "The fair version. Each of these is a strong tool; the question is which trade-offs match your team.",
  shines: "Where it shines",
  fits: "Where Viglet Turing fits",
  faqTitle: "Frequently asked questions",
  faqLead: "The objections worth raising before you commit, with direct answers.",
  ctaTitle: "See it on your own content",
  ctaBody: "Self-host under Apache 2.0, bring your own LLM and search engine, and keep every document in your infrastructure.",
  eyebrow: "How Viglet Turing compares",
  title: "Viglet Turing vs Algolia, Coveo, Lucidworks, Elasticsearch & DIY RAG",
  description: "Where each alternative wins, and where a self-hosted, open-source platform for search, RAG and agents fits instead. Viglet Turing runs on the engine you already operate, keeps your data in your infrastructure, and is Apache 2.0.",
  tryCta: "Try it live",
  migrateCta: "Switching from Algolia or Elastic?",
  getStartedCta: "Get started",
  postLead: "Pricing, data residency, connectors and RAG in more depth:",
};

export interface CompareRow {
  /** The capability, phrased engine-neutrally. */
  capability: string;
  /** "yes" | "partial" | "no" | freeform short text (per Cell in comparison.tsx). */
  turing: string;
  algolia: string;
  coveo: string;
  elastic: string;
  /** DIY = LangChain / LlamaIndex + a vector database, assembled yourself. */
  diy: string;
}

export const COMPARE_COLUMNS = {
  turing: "Viglet Turing",
  algolia: "Algolia",
  coveo: "Coveo",
  elastic: "Elasticsearch",
  diy: "DIY (LangChain + vector DB)",
};

/**
 * Deep capability matrix. Honest and defensible: where an alternative ships
 * something equivalent we say "yes"; where it's paid/beta/self-built we say so.
 * Verify current vendor capabilities (high-level, as of 2026).
 */
export const COMPARE_MATRIX: CompareRow[] = [
  { capability: "Open source (Apache 2.0)", turing: "yes", algolia: "no", coveo: "no", elastic: "partial", diy: "partial" },
  { capability: "Self-host: data stays in your infra", turing: "yes", algolia: "no", coveo: "no", elastic: "yes", diy: "yes" },
  { capability: "Faceted, typo-tolerant search", turing: "yes", algolia: "yes", coveo: "yes", elastic: "yes", diy: "build it" },
  { capability: "Multilingual analyzers in the box", turing: "yes", algolia: "yes", coveo: "yes", elastic: "yes", diy: "build it" },
  { capability: "Vector / semantic search", turing: "yes", algolia: "paid add-on", coveo: "yes", elastic: "yes", diy: "yes" },
  { capability: "Hybrid keyword + vector (RRF)", turing: "yes", algolia: "partial", coveo: "yes", elastic: "yes", diy: "build it" },
  { capability: "RAG with cited answers", turing: "yes", algolia: "hosted beta", coveo: "yes", elastic: "build it", diy: "build it" },
  { capability: "Pluggable reranker (LLM / cross-encoder / Cohere)", turing: "yes", algolia: "no", coveo: "built-in ML", elastic: "partial", diy: "build it" },
  { capability: "AI agents, tools & skills built in", turing: "yes", algolia: "no", coveo: "partial", elastic: "no", diy: "you wire it" },
  { capability: "MCP server & client", turing: "yes", algolia: "no", coveo: "partial", elastic: "no", diy: "build it" },
  { capability: "Native provider tools (web search, code, computer use)", turing: "yes", algolia: "no", coveo: "no", elastic: "no", diy: "build it" },
  { capability: "Bring your own LLM", turing: "yes", algolia: "no", coveo: "partial", elastic: "partial", diy: "yes" },
  { capability: "Bring your own search engine", turing: "yes", algolia: "no", coveo: "no", elastic: "n/a", diy: "partial" },
  { capability: "Pre-built enterprise connectors", turing: "yes", algolia: "partial", coveo: "yes", elastic: "yes", diy: "build it" },
  { capability: "Pricing model", turing: "free / self-host", algolia: "per-record + per-search", coveo: "enterprise subscription", elastic: "infra / Elastic Cloud", diy: "infra + build time" },
];

/**
 * T1096 — the comparison people search for is Coveo vs Lucidworks Fusion. Only
 * the objective, checkable rows of the viglet.org blog post: licence and
 * hosting model, pricing shape, where the data lives and the engine underneath.
 */
export interface EnterpriseCompareRow {
  capability: string;
  coveo: string;
  lucidworks: string;
  turing: string;
}

export const COVEO_LUCIDWORKS_POST =
  "https://www.viglet.org/blog/turing-es-vs-coveo-lucidworks/";

export const COVEO_LUCIDWORKS_MATRIX: EnterpriseCompareRow[] = [
  { capability: "Model", coveo: "SaaS (fully managed)", lucidworks: "Licence + infrastructure (self-host or cloud)", turing: "Open source (Apache 2.0)" },
  { capability: "Pricing", coveo: "Per query / per seat", lucidworks: "Licence + infrastructure", turing: "Free, optional support" },
  { capability: "Where the data lives", coveo: "Coveo's cloud", lucidworks: "Your perimeter", turing: "Your infrastructure" },
  { capability: "Search engine", coveo: "Proprietary index", lucidworks: "Apache Solr based", turing: "Solr, Elasticsearch or Lucene" },
];

export interface CompareVendor {
  name: string;
  /** One-line honest framing of what they are. */
  tagline: string;
  /** Where this alternative genuinely wins, stated plainly. */
  shines: string;
  /** Where Turing fits instead (the switching reason). */
  turingFit: string;
}

/**
 * Per-competitor honest cards. Lead with where the alternative wins so the
 * comparison reads as fair, then say where Turing fits.
 */
export const COMPARE_VENDORS: CompareVendor[] = [
  {
    name: "vs Algolia",
    tagline: "A fully hosted search SaaS with a great DX and instant relevance.",
    shines:
      "Algolia is hard to beat for purely hosted, low-ops keyword search with best-in-class InstantSearch widgets, if sending your index to a vendor's cloud and per-record/per-search pricing are acceptable.",
    turingFit:
      "Switch when data residency, per-record cost at scale, or wanting RAG, cited chat and agents in the same platform matter. Viglet Turing runs faceted, typo-tolerant search plus AI on your own infrastructure, under Apache 2.0.",
  },
  {
    name: "vs Coveo",
    tagline: "An enterprise AI-search SaaS built for commerce, service and workplace.",
    shines:
      "Coveo is strong where a large organisation wants managed relevance: machine-learning ranking tuned on its own traffic, generative answers with citations, and a long list of ready connectors into Salesforce, ServiceNow, SharePoint and the big commerce platforms. It is sold and supported as an enterprise subscription.",
    turingFit:
      "Switch when the content must stay in your own infrastructure, when you want to pick the LLM and the search engine yourself, or when an enterprise contract is out of proportion to the project. Viglet Turing gives you cited RAG, agents and faceted search, self-hosted under Apache 2.0.",
  },
  {
    name: "vs Lucidworks Fusion",
    tagline: "A licensed, Solr-based enterprise search platform you can self-host.",
    shines:
      "Fusion is built on Apache Solr and exposes powerful indexing and query pipelines with ML modules. It can run inside your own perimeter, which solves data residency, and suits a dedicated search team with budget for a licensed platform.",
    turingFit:
      "Switch when you want the same self-hosting without a licence: Viglet Turing is Apache 2.0, runs on Solr, Elasticsearch or Lucene, and ships faceted search, semantic search, cited RAG and agents together instead of a separate AI tier.",
  },
  {
    name: "vs Elasticsearch",
    tagline: "The de facto self-hosted search engine: powerful and low-level.",
    shines:
      "Elasticsearch (and OpenSearch) is a mature engine with deep aggregation, kNN and cluster tooling. If you have the team to operate it and build the application layer, it will take you far.",
    turingFit:
      "Viglet Turing runs on Elasticsearch, one of its three supported engines, and adds the application layer you would otherwise build: schema-as-code, hybrid RRF, RAG, cited chat, agents, connectors and an SDK.",
  },
  {
    name: "vs DIY RAG (LangChain + vector DB)",
    tagline: "Assemble the stack yourself from framework primitives.",
    shines:
      "A hand-built LangChain/LlamaIndex stack gives you total control and no product opinions. It suits a bespoke research pipeline, or a team that wants to own every layer.",
    turingFit:
      "Viglet Turing is the batteries-included alternative: retrieval, reranking, citations, agents, tools, skills, MCP, streaming, analytics and admin UI are already wired and tested. You keep the pluggability (your choice of LLM provider and search engine) without maintaining the plumbing.",
  },
];

export interface FaqItem {
  q: string;
  a: string;
}

/**
 * Objection-answering FAQ: name the concern before the reader does. Rendered
 * on the page and emitted as FAQPage JSON-LD for rich results.
 */
export const FAQ: FaqItem[] = [
  {
    q: "Is Viglet Turing really free and open source?",
    a: "Yes. The platform is open source under the Apache 2.0 license: the backend, the frontend and the SDKs. There is no per-record or per-search billing. You run it on your own infrastructure and pay only for that infrastructure and the LLM provider you choose.",
  },
  {
    q: "Does my content or my users' queries leave my network?",
    a: "No. Viglet Turing is self-hosted: your documents, embeddings and query logs stay in your own infrastructure. The only data that leaves is what you explicitly send to an external LLM provider, and you can run fully local models (Ollama) to keep even that in-house.",
  },
  {
    q: "Do I have to replace my search engine?",
    a: "No. Viglet Turing runs on Apache Solr, Elasticsearch or an embedded Lucene index behind one query API. If you already operate Elasticsearch or Solr, Viglet Turing sits on top of it and adds the AI and application layer.",
  },
  {
    q: "Am I locked into one LLM vendor?",
    a: "No. The supported providers (OpenAI, Anthropic, Google Gemini, Mistral, Cohere, AWS Bedrock, Google Vertex AI, local Ollama and any OpenAI-compatible endpoint) plug in behind one interface, switchable per agent. API keys are stored encrypted, and reranking and embeddings are pluggable too.",
  },
  {
    q: "Isn't this just LangChain with a UI?",
    a: "No. Viglet Turing is a deployable product, not a framework you assemble. Retrieval, hybrid ranking, reranking, citations, groundedness checks, agents, tools, skills, MCP, streaming, connectors, analytics and an admin UI are already built, tested and wired together. You get the pluggability of a DIY stack without its maintenance.",
  },
  {
    q: "What does it take to get a first result?",
    a: "The CLI scaffolds a project and runs a local stack in one command, you provision fields from a manifest (or derive one from sample documents), bulk-index your records, and query through the REST API or the SDK.",
  },
  {
    q: "Can I trust the AI answers?",
    a: "Answers are grounded in your content and stream back with inline citations you can trace to the exact source passage. A configurable relevance gate drops weak matches, an optional groundedness check flags unsupported answers, and when nothing clears the bar the chat gives a deterministic “not covered here” reply instead of hallucinating.",
  },
  {
    q: "Is it production-ready and observable?",
    a: "Yes. Micrometer metrics, chat and conversion analytics, cache-hit gauges and per-tool latency percentiles are built in, multi-tenancy is available behind a feature flag, and YAML eval suites let you gate agent and prompt changes in CI.",
  },
];

/* -------------------------------------------------------------------------- */
/* AEM solution page (/aem): "AI search for Adobe Experience Manager".         */
/* Reframes the AEM-native AI-search pitch: Turing gives AEM the same cited    */
/* AI answers, then goes deeper: cross-repository search, agents, a choice of */
/* LLM and engine, self-hosted data residency, open source. Honest & defensible:   */
/* where the AEM-native add-on genuinely matches, we say so.                   */
/* -------------------------------------------------------------------------- */

/** T1378: the words of /aem-search/ around its demo, steps, matrix and questions. */
export const AEM_PAGE = {
  connectorCta: "AEM connector docs",
  demoEyebrow: "Live on real AEM content",
  demoTitle: "Search and ask Adobe's WKND site",
  demoLead: "This is the Adobe WKND reference site, its pages and assets indexed live via the Viglet Dumont AEM connector. Search it with facets and typo tolerance, or ask a question and get a grounded, cited answer. Every result and citation links back to the public WKND site. Same SDK, same corpus, two views.",
  howEyebrow: "How it plugs in",
  howTitle: "Sits alongside AEM, no re-platforming",
  howLead: "AEM stays your content source of truth. Viglet Turing connects, indexes into the engine you choose, and drops a cited-answer UI wherever your users are.",
  matrixTitle: "Everything an AEM AI search does, and the parts it can't",
  matrixLead: "Viglet Turing matches a Cloud-Service-native add-on on the core AI-answer story. The depth gap opens on everything around it.",
  matrixNote: "High-level comparison as of 2026; verify current vendor capabilities. “AEM-native AI add-on” = a Cloud-Service-native AI search product; “Adobe native search” = built-in Query Builder / Omnisearch.",
  depthTitle: "We have more depth",
  depthLead: "Where an AEM-only add-on reaches its ceiling, Viglet Turing keeps going.",
  faqTitle: "AEM teams ask us",
  faqLead: "The objections worth raising before you add AI search to AEM, with direct answers.",
  ctaTitle: "Add AI search to AEM on your own infrastructure",
  ctaBody: "Self-host under Apache 2.0, connect your AEM tier in a session, bring your own LLM and search engine, and keep every page and query in your infrastructure.",
  eyebrow: "Viglet Turing for Adobe Experience Manager",
  title: "AEM search with AI: a search engine and search component for AEM",
  description: "The AEM-native pitch is “Cloud-Service-native.” That's also its limit. Viglet Turing gives AEM the same cited, streaming AI answers, and more: it searches beyond AEM, adds agents, tools, skills and MCP, runs on the LLM provider you choose and on Solr, Elasticsearch or embedded Lucene, and keeps every page and query in your own infrastructure. Open source, Apache 2.0.",
  tryCta: "Try it live",
  getStartedCta: "Get started",
  compareCta: "Compare the alternatives",
};

/** T1378: the words of /persona/ around its demo, voices, steps and questions. */
export const PERSONA_PAGE = {
  matchEyebrow: "Live · a persona as an audience",
  matchTitle: "Does this content fit its reader?",
  matchLead: "A persona can also be a reader you measure content against. Pick an audience, paste some text, and get a fit verdict: a readability score plus a text-grounded AI review that flags the exact spans that miss, each with a rewrite suggestion. This runs live against the demo backend.",
  voicesTitle: "One model, three voices",
  voicesQuestion: "Same question: “is the annual plan worth it?”",
  voicesLead: "The same AI, the same model, the same question. Only the persona changes, and with it how your company sounds.",
  howEyebrow: "How it works",
  howTitle: "Define once, govern everywhere",
  howLead: "A persona is decoupled from the model and the tools, so it's the one place your brand voice lives.",
  surfacesTitle: "More than a system prompt",
  surfacesLead: "A Persona is something you operate directly: a voice, an audience, and a research participant, all reusable.",
  matrixTitle: "Why not just write a good prompt?",
  matrixLead: "You can get part-way with prompt engineering. Reuse, enforcement and measurement are where a governed Persona pulls ahead.",
  matrixNote: "“Prompt engineering” = hand-written system prompts maintained per agent; “off-the-shelf chatbot” = a hosted assistant with a single system prompt. High-level, as of 2026.",
  faqTitle: "Teams ask us",
  faqLead: "The questions worth raising before you give your AI a brand voice, with direct answers.",
  ctaTitle: "Give every agent one voice: yours",
  ctaBody: "Self-host under Apache 2.0, define a persona in the admin UI, and attach it to any AI Agent. The full walkthrough, with a worked example for every feature, is in the Persona Book.",
  eyebrow: "Personas · brand voice for AI",
  title: "Your customer doesn't want to talk to an LLM. They want to talk to your company.",
  description: "A generic AI voice is indistinguishable from the next ten companies that asked the same model the same thing, and it quotes prices you never approved. A Persona is the voice profile of your AI: define it once in Viglet Turing, attach it to any agent, and every reply sounds like your company. Swap the LLM or the tools and the voice stays. Open source, Apache 2.0.",
  tryCta: "Try it live",
  bookCta: "Read the Persona Book",
  getStartedCta: "Get started",
};

export interface AemMatrixRow {
  /** The capability, phrased vendor-neutrally. */
  capability: string;
  /** "yes" | "partial" | "no" | freeform short text (per Cell). */
  turing: string;
  /** A Cloud-Service-native AEM AI-search add-on (e.g. aem-ai-search.com). */
  aemAi: string;
  /** Adobe's own built-in search (Query Builder / Omnisearch). */
  adobe: string;
}

export const AEM_COLUMNS = {
  turing: "Viglet Turing",
  aemAi: "AEM-native AI add-on",
  adobe: "Adobe native search",
};

/**
 * Capability matrix vs a Cloud-Service-native AEM AI-search add-on and Adobe's
 * own search. Honest: the add-on matches Turing on the core AI-answer story;
 * the depth gap opens on everything around it. Verify current vendor
 * capabilities (high-level, as of 2026).
 */
export const AEM_MATRIX: AemMatrixRow[] = [
  { capability: "AI-generated answers with citations", turing: "yes", aemAi: "yes", adobe: "no" },
  { capability: "Vector / semantic search", turing: "yes", aemAi: "yes", adobe: "no" },
  { capability: "Real-time SSE streaming", turing: "yes", aemAi: "yes", adobe: "no" },
  { capability: "Faceted, typo-tolerant search", turing: "yes", aemAi: "partial", adobe: "partial" },
  { capability: "Indexes AEM 6.5 + AEM as a Cloud Service", turing: "connector", aemAi: "native", adobe: "yes" },
  { capability: "PDF & DAM asset text extraction", turing: "yes", aemAi: "yes", adobe: "partial" },
  { capability: "Searches beyond AEM (CMS, DBs, files)", turing: "yes", aemAi: "no", adobe: "no" },
  { capability: "AI agents, tools & skills", turing: "yes", aemAi: "no", adobe: "no" },
  { capability: "MCP server & client", turing: "yes", aemAi: "no", adobe: "no" },
  { capability: "Native provider tools (web search, code, computer use)", turing: "yes", aemAi: "no", adobe: "no" },
  { capability: "LLM providers", turing: "OpenAI · Anthropic · Gemini · Bedrock · Ollama", aemAi: "OpenAI · Anthropic", adobe: "none" },
  { capability: "Bring your own search engine", turing: "Solr · Elasticsearch · Lucene", aemAi: "no (Oak)", adobe: "no (Oak)" },
  { capability: "Pluggable reranker (LLM / cross-encoder / Cohere)", turing: "yes", aemAi: "no", adobe: "no" },
  { capability: "Groundedness check & honest refusal", turing: "yes", aemAi: "partial", adobe: "no" },
  { capability: "Open source (Apache 2.0)", turing: "yes", aemAi: "no", adobe: "no" },
  { capability: "Where content & queries live", turing: "your infra", aemAi: "Adobe cloud", adobe: "Adobe cloud" },
  { capability: "Pricing model", turing: "free / self-host", aemAi: "license + consulting", adobe: "bundled w/ AEM" },
];

export interface AemStep {
  step: string;
  title: string;
  body: string;
}

/** How Turing plugs into an AEM stack: connect → index → answer → automate. */
export const AEM_STEPS: AemStep[] = [
  {
    step: "1",
    title: "Connect your AEM tier",
    body: "Point the Viglet Turing AEM connector at your author or publish instance. It crawls pages, components and DAM assets into a Semantic Navigation site, extracting text from PDFs and Office files. Works with AEM 6.5+ and AEM as a Cloud Service; no code changes to your templates.",
  },
  {
    step: "2",
    title: "Index into the engine you choose",
    body: "Content lands in Apache Solr, Elasticsearch or an embedded Lucene index with vector embeddings, outside AEM's Oak repository. Fields are described as code in a versioned manifest, and hybrid RRF fuses keyword and semantic relevance for every query.",
  },
  {
    step: "3",
    title: "Drop the UI anywhere",
    body: "Mount cited AI search and chat into an AEM page component, an Adobe Edge Delivery Services (EDS) block or your own SPA, with the zero-dependency vanilla-JS SDK or the React SDK. Answers stream token-by-token over SSE with inline citations back to the source page.",
  },
  {
    step: "4",
    title: "Turn search into an agent",
    body: "Go past answers: configure an agent that calls your tools, captures form slots, runs Anthropic-standard skills in a Docker sandbox, federates over MCP and uses each LLM's native tools.",
  },
];

export interface AemDepth {
  icon: LucideIcon;
  iconClass: string;
  title: string;
  body: string;
}

/**
 * "We have more depth": the capabilities that live beyond an AEM-native
 * add-on's ceiling. Each names what the AEM-only pitch can't do and what
 * Turing does instead.
 */
export const AEM_DEPTH: AemDepth[] = [
  {
    icon: Boxes,
    iconClass: "from-[#d97706] to-[#f59e0b]",
    title: "One index across every repository",
    body: "AEM is rarely your only source. Viglet Turing federates AEM pages and DAM assets with WordPress, databases, file shares and any REST source into a single index, so one answer can cite a policy PDF, a product record and an AEM page together. An AEM-native tool stops at the AEM boundary.",
  },
  {
    icon: Bot,
    iconClass: "from-[#1a3a9e] to-[#4169E1]",
    title: "Agents, not just answers",
    body: "Beyond RAG, configure agents that call your tools, capture form slots, run skills in a sandbox and hand off to a human. An AEM search box becomes an assistant that can book, look up or escalate, not only summarize a page.",
  },
  {
    icon: ServerCog,
    iconClass: "from-[#4f46e5] to-[#6366f1]",
    title: "Your choice of LLM and engine",
    body: "OpenAI, Anthropic, Gemini, Mistral, Bedrock, Vertex AI and local Ollama, running on Solr, Elasticsearch or Lucene. Switch per agent, store keys encrypted, and tie nothing to a single vendor's cloud.",
  },
  {
    icon: ShieldCheck,
    iconClass: "from-[#059669] to-[#10b981]",
    title: "Your content stays in your infrastructure",
    body: "A Cloud-Service-native add-on runs, and reasons over your content, inside Adobe's cloud. Viglet Turing is self-hosted under Apache 2.0: pages, embeddings and query logs are stored on your own infrastructure; prompts reach only the model provider you configure, and a fully local model keeps even the LLM in-house.",
  },
  {
    icon: Workflow,
    iconClass: "from-[#0ea5e9] to-[#4169E1]",
    title: "MCP + native provider tools",
    body: "Expose AEM search as an MCP server for any AI client, federate out to other MCP servers, and switch on each provider's server-side web search, code execution and computer use. Each is opt-in per agent and wired into the same cited-answer UI.",
  },
  {
    icon: Sparkles,
    iconClass: "from-[#8b5cf6] to-[#6366f1]",
    title: "Answers a governed brand can trust",
    body: "A pluggable reranker, a configurable relevance gate, an optional groundedness check and a deterministic “not in this site” refusal keep a regulated AEM property from shipping confident hallucinations.",
  },
  {
    icon: LineChart,
    iconClass: "from-[#0891b2] to-[#06b6d4]",
    title: "Measure it in GA4 / GTM, zero config on EDS",
    body: "The search and cited-chat UI emit a vendor-neutral analytics event for every funnel step: query, result click, chat, conversion, abandonment. The GA4 / Google Tag Manager sink detects the gtag / dataLayer your AEM pages or Edge Delivery Services blocks already load, so the funnel shows up in the analytics your marketing team already uses. Segment, Matomo and Plausible are covered by an escape hatch, and nothing is sent to a vendor.",
  },
];

export const AEM_CODE = {
  caption: "Drop cited AI search into an AEM page or EDS block",
  lang: "html",
  code: `<!-- Vanilla, zero-dependency: AEM or EDS block -->
<div id="turing-search"></div>
<script type="module">
  import {
    createTuringClient,
    createSearchController,
    createChatController,
  } from "https://esm.sh/@viglet/turing-sdk";

  // Live demo: Adobe's WKND site, indexed from AEM.
  // Swap baseURL for your own instance; data stays put.
  const client = createTuringClient({
    baseURL: "https://turing-demo.viglet.org/api",
  });

  // Faceted, typo-tolerant search over WKND content…
  const search = createSearchController(client, {
    site: "wknd-publish",
    locale: "en_US",
  });
  // …and a grounded, cited chat answer streamed over SSE.
  const chat = createChatController(client, {
    site: "wknd-publish",
  });

  search.subscribe((s) => render("#turing-search", s));
  search.query("surf camps in Bali");
</script>`,
};

export interface AemFaqItem {
  q: string;
  a: string;
}

/** AEM-specific objection-answering FAQ (emitted as FAQPage JSON-LD too). */
export const AEM_FAQ: AemFaqItem[] = [
  {
    q: "What is AEM search?",
    a: "AEM search is how visitors and employees find content managed in Adobe Experience Manager: pages, components and DAM assets. Adobe's built-in Query Builder / Omnisearch handles basic keyword lookups. For typo-tolerant, faceted and AI-powered search (semantic results and cited answers) you add a dedicated search layer. Viglet Turing indexes your AEM content and serves that layer, without moving off AEM.",
  },
  {
    q: "How do I enable AI search in AEM?",
    a: "Point the Viglet Turing AEM connector at your author or publish instance. It crawls pages and DAM assets (including PDFs) into a search index on Solr, Elasticsearch or embedded Lucene. Then drop the search + cited-chat UI into an AEM component, an Edge Delivery Services (EDS) block or your own SPA with the zero-dependency JavaScript SDK. It works with AEM 6.5 and AEM as a Cloud Service, and needs no template changes.",
  },
  {
    q: "Is there an AEM search component I can drop into a page?",
    a: "Yes. The search box, facets, autocomplete and cited AI chat mount into an AEM page component or an Edge Delivery Services block with the zero-dependency JavaScript SDK, or into a React SPA with the React SDK. The component calls Viglet Turing as its search engine for AEM, so results, ranking and answers come from your own index rather than Adobe's Query Builder.",
  },
  {
    q: "Do I have to move off AEM?",
    a: "No. Viglet Turing sits alongside AEM. Its connector indexes AEM 6.5+ and AEM as a Cloud Service (pages, components and DAM assets) without touching your templates or authoring workflow. AEM stays your content source of truth; Viglet Turing adds the AI search and agent layer on top.",
  },
  {
    q: "Isn't it limited to AEM content, like the AEM-native tools?",
    a: "No. An AEM-native add-on stops at the AEM repository. Viglet Turing federates AEM with WordPress, databases, file shares and any REST source into one index, so a single cited answer can span your whole content estate, not just what lives in Oak.",
  },
  {
    q: "Where do my content and my users' queries go?",
    a: "Into your own infrastructure. Viglet Turing is self-hosted under Apache 2.0: indexed AEM content, embeddings and query logs stay on your hardware. A Cloud-Service-native add-on reasons over your content inside Adobe's cloud; Viglet Turing doesn't. Run local Ollama models and even the LLM stays in-house.",
  },
  {
    q: "Which LLMs can it use? Only OpenAI and Anthropic?",
    a: "More than that. OpenAI, Anthropic Claude, Google Gemini, Mistral, Cohere, AWS Bedrock, Google Vertex AI, local Ollama and any OpenAI-compatible endpoint plug in behind one interface, switchable per agent, with encrypted keys. Reranking and embeddings are pluggable too.",
  },
  {
    q: "Do I need a multi-week consulting engagement to install it?",
    a: "No. It's open source with a zero-dependency CLI: scaffold a project, run a local stack and point the connector at AEM in one session. No paid implementation project is required.",
  },
  {
    q: "Can I drop it into AEM pages or Edge Delivery Services?",
    a: "Yes. The vanilla-JS SDK is zero-dependency and framework-agnostic. It runs in an AEM component, a plain <script> tag or an Adobe EDS block (example blocks ship in the repo). There's also a React SDK with headless hooks and components for search, facets, autocomplete and cited chat.",
  },
  {
    q: "Does it handle PDFs and DAM assets?",
    a: "Yes. The connector extracts text from PDFs and Office documents in the DAM and indexes them alongside pages, so answers can cite an asset the same way they cite a page.",
  },
];

/* -------------------------------------------------------------------------- */
/* Persona solution page (/persona): "Give your AI a voice that sounds like    */
/* your company". Reframes prompt-engineering-per-agent as a reusable,         */
/* governable brand voice: define once, attach to any agent, enforce           */
/* vocabulary in two layers, and measure whether content fits its audience.    */
/* Honest: where a plain system prompt genuinely gets you part-way, "partial". */
/* -------------------------------------------------------------------------- */

export interface PersonaMatrixRow {
  /** The capability, phrased neutrally. */
  capability: string;
  /** "yes" | "partial" | "no" | freeform short text (per Cell). */
  turing: string;
  /** Hand-rolled prompt engineering, per agent. */
  prompt: string;
  /** An off-the-shelf chatbot / a single system prompt. */
  chatbot: string;
}

export const PERSONA_COLUMNS = {
  turing: "Viglet Turing Persona",
  prompt: "Prompt engineering",
  chatbot: "Off-the-shelf chatbot",
};

/**
 * What a governed Persona gives you that a hand-written prompt or a generic
 * chatbot can't. "partial" means a plain system prompt can approximate it but
 * without reuse, enforcement or measurement. High-level, as of 2026.
 */
export const PERSONA_MATRIX: PersonaMatrixRow[] = [
  { capability: "One brand voice, reused across every agent", turing: "yes", prompt: "copy-paste", chatbot: "partial" },
  { capability: "Mandatory & forbidden vocabulary, enforced", turing: "two layers", prompt: "no", chatbot: "no" },
  { capability: "Post-response tone masking (PT · EN · ES)", turing: "yes", prompt: "no", chatbot: "no" },
  { capability: "Teach the voice by example (few-shot store)", turing: "yes", prompt: "manual", chatbot: "no" },
  { capability: "Live brand facts via MCP, no redeploy", turing: "yes", prompt: "no", chatbot: "no" },
  { capability: "Ground answers in your indexed content", turing: "yes", prompt: "manual", chatbot: "no" },
  { capability: "Big Five (OCEAN) personality control", turing: "yes", prompt: "no", chatbot: "no" },
  { capability: "Swap the LLM, keep the voice", turing: "yes", prompt: "rewrite", chatbot: "no" },
  { capability: "Audience personas + content-fit scoring", turing: "yes", prompt: "no", chatbot: "no" },
  { capability: "Persona Match: N×N content × audience", turing: "yes", prompt: "no", chatbot: "no" },
  { capability: "Synthetic user research at scale", turing: "yes", prompt: "no", chatbot: "no" },
  { capability: "Draft a persona from a voice recording", turing: "yes", prompt: "no", chatbot: "no" },
  { capability: "Configured by non-engineers, no code", turing: "yes", prompt: "no", chatbot: "partial" },
];

export interface PersonaStep {
  step: string;
  title: string;
  body: string;
}

/** How a Persona reaches production: define → attach → govern → measure. */
export const PERSONA_STEPS: PersonaStep[] = [
  {
    step: "1",
    title: "Define the voice once",
    body: "In Administration → Personas, describe who the persona is (a free-text system instruction), set tone, verbosity and language style, and pin the vocabulary you require and the vocabulary you forbid. An AI-authoring assistant can draft every field from a plain-language brief, and nothing is saved until you approve it.",
  },
  {
    step: "2",
    title: "Attach it to any agent",
    body: "Give an AI Agent a catalog of personas and star one as default. The voice is decoupled from the brain (the LLM) and the hands (the tools): switch either, and the persona keeps every agent it's attached to sounding like the same on-brand representative. A flow can even switch persona mid-conversation.",
  },
  {
    step: "3",
    title: "Govern in two layers",
    body: "Forbidden terms are enforced twice: in the prompt, so the model never intends to say them, and again after the response, where any slip is masked as [***] before it reaches the user. It understands Portuguese, English and Spanish, and matches word variants and whole phrases. Compliance auditors review one list, not every reply.",
  },
  {
    step: "4",
    title: "Measure the audience",
    body: "A persona can also be a reader profile. Score whether a document fits the people meant to read it: readability plus a text-grounded AI review. Persona Match runs that across many contents × many audiences on a schedule; Synthetic User Research interviews a cohort before you spend a real participant's time.",
  },
];

export interface PersonaSurface {
  icon: LucideIcon;
  iconClass: string;
  title: string;
  body: string;
}

/**
 * The persona surfaces: a persona is more than a system prompt. Each card
 * names one thing you operate directly, grounded in the product's real feature
 * set (voice, audience/content-fit, match, dialogue, research, from-audio).
 */
export const PERSONA_SURFACES: PersonaSurface[] = [
  {
    icon: MessageSquare,
    iconClass: "from-[#1a3a9e] to-[#4169E1]",
    title: "A voice for every agent",
    body: "Attach a persona and the agent speaks in your tone, uses the words you want to be remembered by, and avoids the ones that get you in trouble. Talk to a persona directly on a shareable URL to approve the voice before it goes live, with no agent required.",
  },
  {
    icon: Users,
    iconClass: "from-[#059669] to-[#10b981]",
    title: "Audiences & content-fit",
    body: "Model a target reader (reading level, domain expertise, vocabulary ceiling) and measure whether a page fits them. You get a readability score (no AI needed) plus a text-grounded AI review that flags the exact spans that miss, each with a rewrite suggestion.",
  },
  {
    icon: LayoutGrid,
    iconClass: "from-[#d97706] to-[#f59e0b]",
    title: "Persona Match (N×N)",
    body: "A reusable project that scores many contents against many audiences at once, filling a color-coded heatmap live. It re-runs on a daily or weekly schedule and re-reads only what changed. Exports to PDF.",
  },
  {
    icon: MessagesSquare,
    iconClass: "from-[#8b5cf6] to-[#6366f1]",
    title: "Persona Dialogue",
    body: "Put two or more brand voices in a room and let them debate a topic, turn by turn, live. You hear where your voices diverge (a \"diff of voices\") before you decide which to attach to which agent. Saved as reusable projects.",
  },
  {
    icon: FlaskConical,
    iconClass: "from-[#0ea5e9] to-[#4169E1]",
    title: "Synthetic user research",
    body: "Interview a cohort of personas against a research script and summarize the findings by theme, with verbatim quotes and a \"good enough\" saturation signal that tells you when more interviews stop adding anything. A discovery aid, never a substitute for real users.",
  },
  {
    icon: Mic,
    iconClass: "from-[#4f46e5] to-[#6366f1]",
    title: "Draft from a recording",
    body: "Hand Viglet Turing five minutes of \"here's how our ideal rep sounds\" and it transcribes, classifies the style fields and writes a system instruction. You get a persona draft to review and save. Derive, never auto-apply.",
  },
];

export interface PersonaVoice {
  /** The style label shown on the card. */
  style: string;
  /** tone · verbosity · language-style, as a short caption. */
  config: string;
  /** The answer that configuration produces. */
  answer: string;
  /** Where you'd use it. */
  use: string;
}

/**
 * "Same question, three voices" (book ch. 7). One question ("Is the annual
 * plan worth it?") answered by three persona configurations over the *same*
 * model. Shows that the persona, not the model, decides how the company sounds.
 */
export const PERSONA_VOICES: PersonaVoice[] = [
  {
    style: "The closer",
    config: "EXECUTIVE · verbosity 2 · PERSUASIVE",
    answer: "\"Worth it: you lock this year's price and get two months free. Most teams that switch recover the cost in 90 days. Want me to run the numbers for your volume?\"",
    use: "Sales chat on a corporate site",
  },
  {
    style: "The advisor",
    config: "TECHNICAL · verbosity 4 · INSTRUCTIONAL",
    answer: "A short paragraph walking through the month-by-month savings math, with each plan's limits laid out in bullets so the reader can verify it themselves.",
    use: "Developer-relations or pre-sales",
  },
  {
    style: "The friend",
    config: "CASUAL · verbosity 2 · DIRECT",
    answer: "\"Way cheaper yearly 😊 it's 16% off. Wanna go for it?\"",
    use: "In-app chat on a mobile product",
  },
];

export interface PersonaFaqItem {
  q: string;
  a: string;
}

/** Objection-answering FAQ for the persona page (emitted as FAQPage JSON-LD). */
export const PERSONA_FAQ: PersonaFaqItem[] = [
  {
    q: "What is an AI persona?",
    a: "A persona is the voice profile of your AI: a small, reusable bundle of decisions (system instruction, tone, verbosity, required and forbidden vocabulary, optional personality and knowledge grounding) that replaces an LLM's generic default voice with your company's. You configure it once in Viglet Turing and attach it to any AI Agent, and the same persona keeps every agent sounding like the same on-brand representative.",
  },
  {
    q: "How is a persona different from a system prompt?",
    a: "A system prompt is text you hand-write into one agent. A persona is a governed, reusable object: it's enforced in two layers (forbidden terms are stripped both in the prompt and after the response), it teaches the voice by example from a few-shot store, it pulls live brand facts from an MCP server, and it's decoupled from the model, so you can swap the LLM and keep the voice. It's also editable by non-engineers, and the same persona reuses across every agent instead of being copy-pasted.",
  },
  {
    q: "Can a persona keep the AI from saying the wrong thing?",
    a: "Yes. That is what forbidden terms are for. They're applied twice: in the prompt so the model never intends to say them, and again after the response, where any match is masked as [***] before the user sees it. It works in Portuguese, English and Spanish and recognizes word variants and whole phrases, so 'promotion', 'promotions' and 'promoting' are all caught. Compliance reviews one list instead of every reply.",
  },
  {
    q: "Do I have to re-write prompts when I change the LLM?",
    a: "No. A persona is the voice; the LLM is the brain and the tools are the hands. Because the three are decoupled, you can switch from one provider to another (OpenAI, Anthropic, Gemini, Bedrock, local Ollama) and the persona keeps every agent it's attached to speaking the same way.",
  },
  {
    q: "How do I keep prices and promotions up to date without engineering?",
    a: "Point the persona at a Brand Context MCP server you control. On every conversation Viglet Turing calls it and injects the current facts as a 'brand facts' block, so marketing updates a promotion in their own panel and the next message reflects it, with no prompt edit and no redeploy. The same MCP feeds every persona at once.",
  },
  {
    q: "Can a persona tell me whether my content fits its audience?",
    a: "Yes. Model a target reader as an AUDIENCE persona (reading level, domain expertise, vocabulary ceiling) and score any document against it. You get a fixed readability score plus a text-grounded AI review that lists what fits and what doesn't, with the exact span, the reason and a rewrite suggestion. Persona Match scales this to many contents × many audiences on a schedule.",
  },
  {
    q: "Is synthetic user research a replacement for talking to real users?",
    a: "No, and Viglet Turing is explicit about it. Synthetic research interviews a cohort of personas to sharpen your questions, surface likely themes and pressure-test an idea before you spend a real participant's time. A 'good enough' saturation signal tells you when more interviews stop adding anything, and every study reads as a discovery aid. Always validate with real users before you act.",
  },
  {
    q: "Do I need to write code to use personas?",
    a: "No. Personas are configured entirely in the admin UI, and an AI-authoring assistant can draft every field from a plain-language brief, so a marketer can create one. A REST API (/api/persona and friends) is there for teams that integrate by code, but day-to-day persona operation doesn't require it.",
  },
];
