// Rasterize public/og.svg -> dist/og.png (and og-pt-BR.svg -> og-pt-BR.png) for social-share cards.
//
// X / LinkedIn / Slack / Facebook do NOT render SVG og:images, so we ship a
// real PNG. This runs after the Vite build (see package.json build script).
//
// Defensive by design: if the optional `@resvg/resvg-js` dependency isn't
// installed (e.g. a bare local build), we log a warning and skip WITHOUT
// failing the build: the SVG is still copied to dist/ by Vite as a fallback.
// CI installs the dep, so the deployed site always gets the PNG.

import { readFileSync, writeFileSync, existsSync } from "node:fs";
import { resolve } from "node:path";

const svgPath = resolve(process.cwd(), "public", "og.svg");
const outPath = resolve(process.cwd(), "dist", "og.png");

if (!existsSync(svgPath)) {
  console.warn(`og-image: ${svgPath} not found, skipping.`);
  process.exit(0);
}

let Resvg;
try {
  ({ Resvg } = await import("@resvg/resvg-js"));
} catch {
  console.warn(
    "og-image: @resvg/resvg-js not installed, skipping PNG rasterization " +
      "(dist/og.svg still ships as a fallback)."
  );
  process.exit(0);
}

// T1384: the English card, and the Portuguese one the /br/ pages point at.
for (const [svgFile, pngFile] of [
  [svgPath, outPath],
  [resolve(process.cwd(), "public", "og-pt-BR.svg"), resolve(process.cwd(), "dist", "og-pt-BR.png")],
]) {
  const svg = readFileSync(svgFile, "utf-8");
  const resvg = new Resvg(svg, {
    fitTo: { mode: "width", value: 1200 },
    font: { loadSystemFonts: true },
  });
  const png = resvg.render().asPng();
  writeFileSync(pngFile, png);
  console.log(`og-image: wrote ${pngFile.replace(process.cwd(), "").slice(1)} (${(png.length / 1024).toFixed(0)} KB)`);
}
