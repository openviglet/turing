/**
 * T1376: gives every component below it the page's language (lib/locale-context.ts).
 */
import type { ReactNode } from "react";
import type { Locale } from "./i18n";
import { LocaleContext, PathContext } from "./locale-context";

/** Gives every component below it the page's language, and its path (T1380). */
export function LocaleProvider({
  locale,
  path = "/",
  children,
}: Readonly<{ locale: Locale; path?: string; children: ReactNode }>) {
  return (
    <LocaleContext.Provider value={locale}>
      <PathContext.Provider value={path}>{children}</PathContext.Provider>
    </LocaleContext.Provider>
  );
}
