import { describe, expect, it } from "vitest";

import { BR_ROUTES, localeOf, localePath, splitLocale, twinOf } from "@/lib/i18n";
import { CONTENT } from "@/content";
import { localizedRoutes, render, routes } from "@/entry-server";
import { matchRoute, resolveRoute } from "@/route-match";

/** Every string reachable from a value, with the path that leads to it. */
function leaves(value: unknown, at = ""): Array<[string, string]> {
  if (typeof value === "string") return [[at, value]];
  if (value && typeof value === "object")
    return Object.entries(value).flatMap(([k, v]) => leaves(v, at ? `${at}.${k}` : k));
  return [];
}

describe("site languages", () => {
  it("routes /br/educacao/ to pt-BR, with or without the trailing slash, and the rest to English (T1383)", () => {
    expect(localeOf("/br/educacao/")).toBe("pt-BR");
    expect(localeOf("/br/educacao")).toBe("pt-BR");
    // The old address is a redirect stub now, not a page.
    expect(routes.find((r) => r.path === "/educacao/")).toBeUndefined();
    expect(localeOf("/")).toBe("en");
    expect(localeOf("/wordpress/")).toBe("en");
  });

  it("reads pt-BR from the /br/ prefix and routes the path below it (T1376)", () => {
    expect(splitLocale("/br/")).toEqual({ locale: "pt-BR", path: "/" });
    expect(splitLocale("/br")).toEqual({ locale: "pt-BR", path: "/" });
    expect(splitLocale("/br/compare/")).toEqual({ locale: "pt-BR", path: "/compare/" });
    expect(splitLocale("/compare/")).toEqual({ locale: "en", path: "/compare/" });
    // A path that only starts with the same letters is English.
    expect(splitLocale("/brand/")).toEqual({ locale: "en", path: "/brand/" });
    expect(resolveRoute("/br/features/search/")).toEqual({ locale: "pt-BR", route: "/features/search/", slug: "search" });
    expect(matchRoute("/br/features/search/")).toBe(matchRoute("/features/search/"));
  });

  it("keeps a pt-BR link in Portuguese only where the target has a /br/ twin (T1376)", () => {
    const twins = ["/", "/compare/"];
    expect(localePath("/compare/", "pt-BR", twins)).toBe("/br/compare/");
    expect(localePath("/#features", "pt-BR", twins)).toBe("/br/#features");
    expect(localePath("/wordpress/", "pt-BR", twins)).toBe("/wordpress/");
    expect(localePath("/compare/", "en", twins)).toBe("/compare/");
    expect(localePath("https://example.org/", "pt-BR", twins)).toBe("https://example.org/");
    // A route with no twin is linked in English, so no page links into a missing /br/ page.
    expect(localePath("/not-translated/", "pt-BR")).toBe("/not-translated/");
  });

  it("finds a page's twin in the other language only where one is built (T1380)", () => {
    const twins = ["/compare/", "/"];
    expect(twinOf("/compare/", twins)).toBe("/br/compare/");
    expect(twinOf("/br/compare/", twins)).toBe("/compare/");
    expect(twinOf("/br/", twins)).toBe("/");
    expect(twinOf("/", twins)).toBe("/br/");
    expect(twinOf("/wordpress/", twins)).toBeNull();
    // A page written only in Portuguese, outside /br/, has no English twin.
    expect(twinOf("/br/educacao/", twins)).toBeNull();
    // A page with no twin shows no switcher to a page that was not built.
    expect(twinOf("/br/educacao/")).toBeNull();
    expect(render("/br/educacao/")).not.toContain("hrefLang");
    // A page with one links to it, in the other language.
    expect(render("/compare/")).toContain('href="/br/compare/" hrefLang="pt-BR"');
  });

  it("prerenders a /br/ twin, in pt-BR, for each route that has one (T1376)", () => {
    const listed = localizedRoutes(
      [
        { path: "/", title: "Home", description: "d" },
        { path: "/compare/", title: "Compare", description: "d" },
      ],
      ["/compare/"],
      { "/compare/": { title: "Comparativo", description: "d" } }
    );
    expect(listed.map((r) => [r.path, r.lang])).toEqual([
      ["/", "en"],
      ["/compare/", "en"],
      ["/br/compare/", "pt-BR"],
    ]);
  });

  it("titles a /br/ twin in Portuguese, and fails the build for one with no title (T1381)", () => {
    const one = [{ path: "/compare/", title: "Compare", description: "d" }];
    expect(localizedRoutes(one, ["/compare/"], { "/compare/": { title: "Comparativo", description: "d" } })[1].title).toBe("Comparativo");
    expect(() => localizedRoutes(one, ["/compare/"], {})).toThrow(/no Portuguese title/);
    // Every route that has a twin today has its Portuguese meta.
    expect(routes.filter((r) => r.lang === "pt-BR" && r.path.startsWith("/br")).length).toBeGreaterThan(0);
  });

  it("gives the chrome the page's language from the path, with no prop (T1376)", () => {
    const pt = render("/br/educacao/");
    expect(pt).toContain(CONTENT["pt-BR"].chrome.footer.license);
    expect(pt).not.toContain(CONTENT.en.chrome.footer.license);
    const en = render("/compare/");
    expect(en).toContain(CONTENT.en.chrome.footer.license);
  });

  it("prerenders every pt-BR path, marked with its language", () => {
    for (const path of [...BR_ROUTES.map((r) => `/br${r}`), "/br/educacao/"]) {
      expect(routes.find((r) => r.path === path)?.lang).toBe("pt-BR");
    }
    expect(routes.find((r) => r.path === "/")?.lang).toBe("en");
  });

  it("translates every chrome string a pt-BR page shows", () => {
    // Names that read the same in both languages are the only ones allowed to match.
    const same = new Set([
      "chrome.nav.marketplace",
      // Proper names and product names, the same in both languages.
      ...["download", "portfolio", "dumont", "storybook", "npm", "cli"].map((k) => `destinations.${k}`),
    ]);
    const en = new Map(leaves(CONTENT.en));
    const untranslated = leaves(CONTENT["pt-BR"]).filter(([k, v]) => !same.has(k) && en.get(k) === v);
    expect(untranslated).toEqual([]);
  });
});
