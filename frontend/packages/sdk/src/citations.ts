/**
 * T1427 — a cited text's `[n]` markers resolved against its sources, so a client
 * draws each one as a link to its document instead of as plain text. A research
 * section cites by the `rank` of its sources (`[2]`, `[1][9]`); an answer can be
 * read the same way.
 *
 * @since 2026.3.8
 */

/** A run of plain text, or one `[n]` that names a source. */
export type TurCitationPart<S extends { rank: number }> =
  | { type: "text"; text: string }
  | { type: "citation"; rank: number; source: S };

const MARKER = /\[(\d+)\]/g;

/**
 * Splits `text` into text parts and citation parts, in order. A marker whose
 * number no source carries stays text, as written. `sources` is a list or the
 * research's groups by document type.
 */
export function citationParts<S extends { rank: number }>(
  text: string,
  sources: readonly S[] | Readonly<Record<string, readonly S[]>> | null | undefined,
): TurCitationPart<S>[] {
  const byRank = new Map<number, S>();
  const list = Array.isArray(sources) ? sources : Object.values(sources ?? {}).flat();
  for (const source of list as readonly S[]) {
    if (source && !byRank.has(source.rank)) byRank.set(source.rank, source);
  }
  const parts: TurCitationPart<S>[] = [];
  const pushText = (value: string) => {
    if (!value) return;
    const last = parts[parts.length - 1];
    if (last?.type === "text") last.text += value;
    else parts.push({ type: "text", text: value });
  };
  const input = String(text ?? "");
  let from = 0;
  for (const match of input.matchAll(MARKER)) {
    const at = match.index ?? 0;
    pushText(input.slice(from, at));
    const rank = Number(match[1]);
    const source = byRank.get(rank);
    if (source) parts.push({ type: "citation", rank, source });
    else pushText(match[0]);
    from = at + match[0].length;
  }
  pushText(input.slice(from));
  return parts;
}
