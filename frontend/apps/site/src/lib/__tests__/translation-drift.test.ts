import { describe, expect, it } from "vitest";

import { PAGES, pagesOf } from "@/content/pages";
import { CONTENT } from "@/content";
import { render, routes } from "@/entry-server";
import { PT_BR_PREFIX } from "@/lib/i18n";

/**
 * T1386: the site is bilingual, and it drifts the first time a page or a string ships in
 * English only. Three checks hold it: every English route has a /br/ twin unless it is
 * named below with a reason, a Portuguese string never equals its English source outside
 * the names and corpus data allowed below, and no rendered /br/ page carries a sentence of
 * the English dictionary. A user-facing page is written in both languages in one commit.
 */

/** English routes with no Portuguese twin, each with the reason it has none. */
const ENGLISH_ONLY: Readonly<Record<string, string>> = {};

/**
 * Where a Portuguese string may equal its English source, and why. Each is a path pattern
 * over the copy (content/pages.ts or content/index.ts), never a sentence.
 */
const SAME_ON_PURPOSE: ReadonlyArray<readonly [RegExp, string]> = [
  [/^(SEARCH_DOCS|WKND_SEARCH_DOCS)\[/, "offline sample results: the corpora (the documentation, the WKND site) are English"],
  [/\.sources\[\d+\]$/, "titles of the corpus pages an answer cites, which are English"],
  [/\.code(\.code)?$/, "code samples"],
  [/\.iconClass$/, "Tailwind classes"],
  [/^FEATURE_DETAILS\.\w+\.meta(Title|Description)$/, "English head only: a /br/ page's head comes from content/pt-BR/meta.ts"],
  [/^WORDPRESS_VIDEOS\./, "already one entry per language"],
  [/^PERSONA_VOICES\[\d+\]\.config$/, "configuration values, shown as the console spells them"],
];

/** Names, which no language translates. */
const NAMES = new Set([
  "Viglet Turing", "Viglet Dumont", "Open source (Apache 2.0)", "React SDK", "Marketplace", "Download",
  "viglet.org", "npm", "CLI", "Tool calling", "Anthropic Claude", "Google Gemini", "AWS Bedrock",
  "Apache Solr", "Lucene + Vectors", "MCP Server", "Solr · Elasticsearch · Lucene",
  "OpenAI · Anthropic · Gemini · Bedrock · Ollama", "OpenAI · Anthropic", "InstantSearch.js / React",
  "vs Lucidworks Fusion", "Persona Match (N×N)", "Persona Dialogue", "Apache 2.0", "BM25 + function_score",
  "vs Algolia", "vs Coveo", "vs Elasticsearch", "Algolia", "Anthropic", "Coveo", "Elasticsearch", "Gemini",
  "MCP", "Ollama", "OpenAI", "RAG",
  // Technical terms a Brazilian developer reads in English.
  "Mappings", "Multi-tenant", "Skills",
  // The marketplace's example apps keep their English names, tags and blurbs: the apps are English.
  "Mythical Creatures", "Space Missions", "Vinyl Records", "Faceted · React", "Semantic · Data", "Catalog · Retro",
  ...PAGES.en.MARKETPLACE.map((m) => m.description),
]);

function leaves(value: unknown, path = "", out: [string, string][] = []): [string, string][] {
  if (typeof value === "string") out.push([path, value]);
  else if (Array.isArray(value)) value.forEach((v, i) => leaves(v, `${path}[${i}]`, out));
  else if (value && typeof value === "object" && [Object.prototype, null].includes(Object.getPrototypeOf(value)))
    Object.entries(value).forEach(([k, v]) => leaves(v, path ? `${path}.${k}` : k, out));
  return out;
}

/**
 * A single token that does not start with a capital (a slug, an address, an identifier, a
 * value such as `yes`) is data, not copy; a capitalised word must be a name above.
 */
const isToken = (s: string) => /^\S+$/.test(s) && !/^\p{Lu}/u.test(s);

const allowed = ([path, s]: readonly [string, string]) =>
  NAMES.has(s) || isToken(s) || SAME_ON_PURPOSE.some(([re]) => re.test(path)) || !/\p{L}/u.test(s);

function untranslated(english: unknown, portuguese: unknown): string[] {
  const pt = new Map(leaves(portuguese));
  return leaves(english)
    .filter(([path, s]) => pt.get(path) === s && !allowed([path, s]))
    .map(([path, s]) => `${path}: ${s}`);
}

/** A page's visible text, as a reader gets it. */
function textOf(html: string): string {
  return html
    .replace(/<(script|style)[\s\S]*?<\/\1>/g, " ")
    .replace(/<[^>]+>/g, " ")
    .replace(/&#x27;|&#39;/g, "'")
    .replace(/&quot;/g, '"')
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&amp;/g, "&")
    .replace(/\s+/g, " ");
}

describe("translation drift (T1386)", () => {
  it("gives every English route a /br/ twin, or a reason it has none", () => {
    const paths = new Set(routes.map((r) => r.path));
    const missing = routes
      .filter((r) => r.lang === "en" && !paths.has(`${PT_BR_PREFIX}${r.path}`) && !ENGLISH_ONLY[r.path])
      .map((r) => r.path);
    expect(missing).toEqual([]);
    for (const [path, reason] of Object.entries(ENGLISH_ONLY)) {
      expect(paths.has(path), `${path} is not a route`).toBe(true);
      expect(reason.trim(), `${path} needs a reason`).not.toBe("");
    }
  });

  it("translates every page string, a name or corpus data aside", () => {
    expect(untranslated(PAGES.en, pagesOf("pt-BR"))).toEqual([]);
  });

  it("translates every chrome string, a name aside", () => {
    expect(untranslated(CONTENT.en, CONTENT["pt-BR"])).toEqual([]);
  });

  it("refuses a pattern or a name that no longer allows anything", () => {
    const pt = new Map([...leaves(pagesOf("pt-BR")), ...leaves(CONTENT["pt-BR"])]);
    const same = [...leaves(PAGES.en), ...leaves(CONTENT.en)].filter(([path, s]) => pt.get(path) === s);
    expect(SAME_ON_PURPOSE.filter(([re]) => !same.some(([path]) => re.test(path))).map(([re]) => String(re))).toEqual([]);
    expect([...NAMES].filter((n) => !same.some(([, s]) => s === n))).toEqual([]);
  });

  // An English sentence of five words or more, from any piece, is a sentence a reader of a
  // /br/ page should not meet; names and corpus data are the allowed exceptions above.
  const sentences = [
    ...new Set(
      [...leaves(PAGES.en), ...leaves(CONTENT.en)]
        .filter((leaf) => !allowed(leaf))
        .map(([, s]) => s.replace(/\s+/g, " ").trim())
        .filter((s) => s.split(" ").length >= 5 && !/[<>{}`*]/.test(s))
    ),
  ];

  it.each(routes.filter((r) => r.lang === "pt-BR").map((r) => r.path))("renders %s with no English sentence", (path) => {
    const text = textOf(render(path));
    expect(sentences.filter((s) => text.includes(s))).toEqual([]);
  });
});
