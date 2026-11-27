/**
 * T1376: the page's language, for every component under it.
 *
 * App reads it from the path (`splitLocale()`, lib/i18n.ts) and provides it once
 * (`LocaleProvider`, lib/locale.tsx), so the chrome (nav, footer, hero, cookie banner)
 * speaks the page's language without each page passing it down, and a link it draws
 * stays in that language.
 */
import { createContext, useContext } from "react";
import type { Locale } from "./i18n";

export const LocaleContext = createContext<Locale>("en");

/** T1380: the path of the page being drawn, its /br/ prefix included. */
export const PathContext = createContext<string>("/");

/** The language of the page being drawn; English outside a provider. */
export function useLocale(): Locale {
  return useContext(LocaleContext);
}

/** The path of the page being drawn, as the visitor's address has it. */
export function usePath(): string {
  return useContext(PathContext);
}
