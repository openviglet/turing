import { renderToString } from "react-dom/server";
import App from "./App.tsx";
import { ThemeProvider } from "@/components/theme-provider";
import { FEATURE_DETAILS, FEATURE_SLUGS } from "@/content/en/pages";
import { EDUCACAO_META } from "@/content/pt-BR/educacao";
import { BR_ROUTES, PT_BR_PREFIX, localeOf, type Locale } from "@/lib/i18n";
import { alternateLinks, sitemapXml } from "@/lib/alternates";
import { PT_BR_META } from "@/content/pt-BR/meta";

export interface PrerenderRoute {
  /** URL path (also the output directory under dist/). */
  path: string;
  title: string;
  description: string;
  /** The page's language, written to `<html lang>` and `og:locale`. */
  lang: Locale;
}

export type RouteCopy = Omit<PrerenderRoute, "lang">;

/** Every route the build prerenders to its own static HTML file. */
const copy: RouteCopy[] = [
  {
    path: "/",
    title: "Viglet Turing · Agentic Enterprise Search",
    description:
      "Open-source Enterprise Search Intelligence Platform: AI agents, tools, skills, MCP and RAG over your enterprise content, with semantic navigation, generative AI and advanced search in one platform.",
  },
  ...FEATURE_SLUGS.map((slug) => {
    const d = FEATURE_DETAILS[slug];
    return {
      path: `/features/${slug}/`,
      title: d.metaTitle,
      description: d.metaDescription,
    };
  }),
  {
    path: "/migrate/",
    title: "Switching from Algolia or Elasticsearch? | Viglet Turing",
    description:
      "Migrate from Algolia or Elasticsearch to Viglet Turing:a concept-mapping table, a three-step import path (schema as code, bulk index, swap the SDK), and self-hosted search where your data and embeddings stay in your own infrastructure.",
  },
  {
    path: "/compare/",
    title: "Viglet Turing vs Algolia, Coveo, Lucidworks, Elasticsearch & DIY RAG | Viglet Turing",
    description:
      "An honest comparison of Viglet Turing against Algolia, Coveo, Lucidworks Fusion, Elasticsearch and a DIY LangChain RAG stack: a capability matrix, Coveo vs Lucidworks at a glance, where each wins, and an FAQ. Self-hosted, open source.",
  },
  {
    path: "/aem-search/",
    title: "AEM Search Component & AI Search Engine for AEM | Viglet Turing",
    description:
      "An AI search engine and search component for Adobe Experience Manager (AEM 6.5 + Cloud Service): cited, streaming answers, semantic + keyword search, agents, MCP, your choice of LLM, self-hosted. Live demo on Adobe's WKND site.",
  },
  {
    path: "/persona/",
    title: "AI Personas · Give Your AI a Brand Voice | Viglet Turing",
    description:
      "Give your AI agents a governed brand voice: required and forbidden vocabulary enforced in two layers, live brand facts via MCP, audience content-fit scoring, Persona Match and synthetic user research. Define once, attach to any agent, and keep the voice when you swap the LLM. Self-hosted, open source.",
  },
  {
    path: "/security/",
    title: "Self-Hosted AI Search & RAG with Data Residency | Viglet Turing",
    description:
      "Self-hosted AI search, RAG and agents for regulated industries: your content, embeddings and queries stay in your network and region. Data residency by construction, SSO, encrypted secrets, your choice of LLM including fully local models, Apache 2.0.",
  },
  {
    path: "/wordpress/",
    title: "AI Search for WordPress & WooCommerce | Viglet Turing",
    description:
      "A WordPress plugin that indexes posts, pages and WooCommerce products into Viglet Turing: search as you type, filters from a sentence, cited answers, a shopping copilot and search insights. Watch the demo store, or try it in your browser. Open source.",
  },
  // T1383: Portuguese only, under /br/ with the other Portuguese pages; /educacao/ redirects.
  { path: "/br/educacao/", title: EDUCACAO_META.title, description: EDUCACAO_META.description },
];

/**
 * T1376: every route once per language it is written in: the English one at its path,
 * and, for each route in `twins`, its Portuguese twin under /br/. A twin's own title
 * and description come with its translated copy (T1381).
 */
export function localizedRoutes(
  routeCopy: readonly RouteCopy[],
  twins: readonly string[],
  meta: Readonly<Record<string, Readonly<{ title: string; description: string }>>> = PT_BR_META
): PrerenderRoute[] {
  return routeCopy.flatMap((r) => {
    if (!twins.includes(r.path)) return [{ ...r, lang: localeOf(r.path) }];
    // T1381: a twin is titled and described for Portuguese searches; one without its
    // own meta fails the build rather than ship an English title on a /br/ page.
    const own = meta[r.path];
    if (!own) throw new Error(`entry-server: the /br/ twin of ${r.path} has no Portuguese title and description`);
    return [
      { ...r, lang: localeOf(r.path) },
      { ...own, path: `${PT_BR_PREFIX}${r.path}`, lang: "pt-BR" as const },
    ];
  });
}

export const routes: PrerenderRoute[] = localizedRoutes(copy, BR_ROUTES);

/**
 * T1379: the pages other jobs build into the same site, listed in the sitemap beside the
 * prerendered routes.
 */
const OTHER_PAGES = ["mythical-creatures", "space-missions", "vinyl-records"].map((app) => ({
  path: `/marketplace/${app}/`,
  priority: "0.6",
}));

/** The `<link rel="alternate">` tags for a route's head (T1379). */
export function alternatesFor(path: string): string {
  return alternateLinks(path, routes);
}

/** The site's sitemap.xml, generated from the route list (T1379). */
export function sitemap(): string {
  return sitemapXml(routes, OTHER_PAGES);
}

/** Render a route's app shell to an HTML string for the prerender step. */
export function render(path: string): string {
  return renderToString(
    <ThemeProvider defaultTheme="system" storageKey="turing-site-theme">
      <App path={path} />
    </ThemeProvider>
  );
}
