/**
 * T1427 — a cited text's `[n]` markers resolved against its sources, so a client
 * draws each one as a link to its document instead of as plain text. A research
 * section cites by the `rank` of its sources (`[2]`, `[1][9]`); an answer can be
 * read the same way.
 *
 * T1440 — the server numbers sources by retrieval before the answer streams, so an
 * answer with one source can cite `[3]`. A client shows citations numbered 1..n in
 * the order the text first cites them: {@link citationNumbers} gives that number
 * for each cited `rank`, every citation part carries it as `number`, and
 * {@link citedSources} lists the sources in that order. The wire is unchanged: a
 * part and a cited source keep the `rank` and the source they name.
 *
 * The React SDK's copy of `@viglet/turing-sdk`'s `citations.ts`, as its other
 * `core/` modules are: keep the two the same.
 *
 * @since 2026.3.8
 */

/** A run of plain text, or one cited source: its `rank` on the wire, its `number` shown. */
export type TurCitationPart<S extends { rank: number }> =
  | { type: "text"; text: string }
  | { type: "citation"; rank: number; number: number; source: S };

/** The sources a text cites: a list, or a research's groups by document type. */
export type TurCitationSources<S extends { rank: number }> =
  | readonly S[]
  | Readonly<Record<string, readonly S[]>>
  | null
  | undefined;

/** A source with the number a client shows for it; `cited` false when the text never names it. */
export interface TurCitedSource<S extends { rank: number }> {
  number: number;
  rank: number;
  cited: boolean;
  source: S;
}

/** `[2]`, and the list form `[1, 3]`; only a closed marker, so a streamed `[1` waits. */
const MARKER = /\[(\d+(?:\s*,\s*\d+)*)\]/g;

function byRank<S extends { rank: number }>(sources: TurCitationSources<S>): Map<number, S> {
  const known = new Map<number, S>();
  const list = Array.isArray(sources) ? sources : Object.values(sources ?? {}).flat();
  for (const source of list as readonly S[]) {
    if (source && !known.has(source.rank)) known.set(source.rank, source);
  }
  return known;
}

function ranksOf(marker: string): number[] {
  return marker.split(",").map((n) => Number(n.trim()));
}

/**
 * The number shown for each cited `rank`: 1 for the first source the text cites,
 * 2 for the next, and so on. A source cited twice keeps its first number; a marker
 * that names no source takes none. Several texts (a research's sections) share one
 * numbering.
 */
export function citationNumbers<S extends { rank: number }>(
  text: string | readonly string[] | null | undefined,
  sources: TurCitationSources<S>,
): Map<number, number> {
  const known = byRank(sources);
  const numbers = new Map<number, number>();
  const texts = Array.isArray(text) ? text : [text];
  for (const one of texts as readonly (string | null | undefined)[]) {
    for (const match of String(one ?? "").matchAll(MARKER)) {
      for (const rank of ranksOf(match[1])) {
        if (known.has(rank) && !numbers.has(rank)) numbers.set(rank, numbers.size + 1);
      }
    }
  }
  return numbers;
}

/**
 * The sources the text cites, in the order it first cites them, each with the
 * number a client shows. With `uncited`, the sources it never names follow in
 * `rank` order, numbered on from there, so a list of every source has no gaps.
 */
export function citedSources<S extends { rank: number }>(
  text: string | readonly string[] | null | undefined,
  sources: TurCitationSources<S>,
  options: { uncited?: boolean } = {},
): TurCitedSource<S>[] {
  const known = byRank(sources);
  const numbers = citationNumbers(text, sources);
  const cited = [...numbers].map(([rank, number]) => ({
    number,
    rank,
    cited: true,
    source: known.get(rank) as S,
  }));
  if (!options.uncited) return cited;
  const rest = [...known.values()]
    .filter((source) => !numbers.has(source.rank))
    .sort((a, b) => a.rank - b.rank)
    .map((source, i) => ({ number: cited.length + i + 1, rank: source.rank, cited: false, source }));
  return [...cited, ...rest];
}

/**
 * Splits `text` into text parts and citation parts, in order. A marker whose
 * number no source carries stays text, as written; in a list `[1, 99]` the known
 * numbers become citations and the rest stays text. `sources` is a list or the
 * research's groups by document type. `numbers` is a numbering shared with other
 * texts (from {@link citationNumbers}); without it the text numbers its own.
 */
export function citationParts<S extends { rank: number }>(
  text: string,
  sources: TurCitationSources<S>,
  numbers?: ReadonlyMap<number, number>,
): TurCitationPart<S>[] {
  const known = byRank(sources);
  const input = String(text ?? "");
  const own = numbers ?? citationNumbers(input, sources);
  const parts: TurCitationPart<S>[] = [];
  const pushText = (value: string) => {
    if (!value) return;
    const last = parts[parts.length - 1];
    if (last?.type === "text") last.text += value;
    else parts.push({ type: "text", text: value });
  };
  let from = 0;
  for (const match of input.matchAll(MARKER)) {
    const at = match.index ?? 0;
    pushText(input.slice(from, at));
    const ranks = ranksOf(match[1]);
    if (!ranks.some((rank) => known.has(rank))) {
      pushText(match[0]);
    } else {
      for (const rank of ranks) {
        const source = known.get(rank);
        const number = own.get(rank);
        if (source && number !== undefined) parts.push({ type: "citation", rank, number, source });
        else pushText(`[${rank}]`);
      }
    }
    from = at + match[0].length;
  }
  pushText(input.slice(from));
  return parts;
}
