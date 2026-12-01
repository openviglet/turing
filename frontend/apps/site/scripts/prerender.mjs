// Static prerender for the marketing site.
//
// Runs AFTER both Vite builds:
//   1. `vite build`                          -> dist/        (client + index.html template)
//   2. `vite build --ssr src/entry-server`   -> dist-server/ (render() + routes)
//
// For each route we render the app to an HTML string, patch the per-page <head>
// (title / description / canonical / og), inject the markup into #root, and
// write a static index.html. The client then hydrates it. No react-router, no
// SSG framework, robust against bleeding-edge Vite versions.

import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { resolve, dirname } from "node:path";
import { pathToFileURL } from "node:url";

// The public URL of the site root: GitHub Pages serves it under the project path
// that vite.config.ts sets as `base`.
const SITE_URL = "https://turing.viglet.org";
const distDir = resolve(process.cwd(), "dist");
const serverEntry = resolve(process.cwd(), "dist-ssr", "entry-server.js");

const { render, routes, alternatesFor, sitemap } = await import(pathToFileURL(serverEntry).href);
const template = readFileSync(resolve(distDir, "index.html"), "utf-8");

/** Replace the first match of `re` in `html`, or throw so a template drift fails the build. */
function replaceOrThrow(html, re, replacement, label) {
  if (!re.test(html)) {
    throw new Error(`prerender: could not find ${label} in index.html template`);
  }
  return html.replace(re, replacement);
}

/**
 * A BreadcrumbList for every page below the landing one. Without it Google builds the result's
 * breadcrumb from the URL and drops `turing`, so a page reads "openviglet.github.io › compare" as
 * though it belonged to the host. A page that renders its own (aem, persona) keeps it, and the
 * docs area emits its own (apps/docs/src/components/Head.astro).
 */
function breadcrumbJsonLd(route, canonical, appHtml) {
  if (route.path === "/" || appHtml.includes('"BreadcrumbList"')) return "";
  const items = [
    { name: "Viglet Turing", item: `${SITE_URL}/` },
    { name: route.title.replace(/\s*\|\s*Viglet Turing$/, ""), item: canonical },
  ];
  const json = JSON.stringify({
    "@context": "https://schema.org",
    "@type": "BreadcrumbList",
    itemListElement: items.map((it, i) => ({ "@type": "ListItem", position: i + 1, ...it })),
  }).replace(/</g, "\\u003c");
  return `<script type="application/ld+json">${json}</script>`;
}

function buildHtml(route) {
  const appHtml = render(route.path);
  const canonical = `${SITE_URL}${route.path}`;
  const title = route.title;
  const desc = route.description;

  let html = template;
  // The route's language (src/lib/i18n.ts): a pt-BR page is read, hyphenated and
  // indexed as Portuguese, and says so to link previews through og:locale.
  const lang = route.lang ?? "en";
  html = replaceOrThrow(html, /<html lang="[^"]*">/, `<html lang="${lang}">`, "<html lang>");
  if (lang !== "en") {
    html = replaceOrThrow(
      html,
      /(<meta\s+property="og:type")/,
      `<meta property="og:locale" content="${lang.replace("-", "_")}" />\n    $1`,
      "og:type meta"
    );
    // T1384: a Portuguese page previews with the Portuguese card (og-image.mjs renders it).
    html = html.replaceAll(`${SITE_URL}/og.png`, `${SITE_URL}/og-${lang}.png`);
  }
  html = replaceOrThrow(html, /<title>[\s\S]*?<\/title>/, `<title>${title}</title>`, "<title>");
  html = replaceOrThrow(
    html,
    /(<meta\s+name="description"\s+content=")[\s\S]*?("\s*\/>)/,
    `$1${desc}$2`,
    "description meta"
  );
  html = replaceOrThrow(
    html,
    /(<meta\s+property="og:title"\s+content=")[\s\S]*?("\s*\/>)/,
    `$1${title}$2`,
    "og:title meta"
  );
  html = replaceOrThrow(
    html,
    /(<meta\s+property="og:description"\s+content=")[\s\S]*?("\s*\/>)/,
    `$1${desc}$2`,
    "og:description meta"
  );
  html = replaceOrThrow(
    html,
    /(<meta\s+property="og:url"\s+content=")[\s\S]*?("\s*\/>)/,
    `$1${canonical}$2`,
    "og:url meta"
  );
  // canonical link: replace the placeholder injected in index.html
  html = replaceOrThrow(
    html,
    /<link\s+rel="canonical"[\s\S]*?\/>/,
    // T1379: then the page's languages, itself included, and x-default (the English one).
    `<link rel="canonical" href="${canonical}" />\n    ${alternatesFor(route.path)}`,
    "canonical link"
  );
  html = replaceOrThrow(html, /<\/head>/, `${breadcrumbJsonLd(route, canonical, appHtml)}</head>`, "</head>");
  // inject the prerendered app markup
  html = replaceOrThrow(
    html,
    /<div id="root"><\/div>/,
    `<div id="root">${appHtml}</div>`,
    "#root container"
  );
  return html;
}

for (const route of routes) {
  const html = buildHtml(route);
  const outFile =
    route.path === "/"
      ? resolve(distDir, "index.html")
      : resolve(distDir, `.${route.path}`, "index.html");
  mkdirSync(dirname(outFile), { recursive: true });
  writeFileSync(outFile, html, "utf-8");
  console.log(`prerendered ${route.path} -> ${outFile.replace(distDir, "dist")}`);
}

// T1379: the sitemap comes from the same route list, with each page's alternates, so a
// page or a twin is never missing from it.
writeFileSync(resolve(distDir, "sitemap.xml"), sitemap(), "utf-8");
console.log(`\nprerendered ${routes.length} route(s), and sitemap.xml.`);
