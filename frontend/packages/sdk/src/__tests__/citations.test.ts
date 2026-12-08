import { describe, expect, it } from "vitest";
import { citationNumbers, citationParts, citedSources } from "../citations.js";

const one = { rank: 1, title: "Um", url: "https://example.org/1" };
const two = { rank: 2, title: "Dois", url: "https://example.org/2" };
const three = { rank: 3, title: "Três", url: "https://example.org/3" };

describe("citationParts (T1427)", () => {
  it("splits a text into citations of known sources and text, an unknown marker staying text", () => {
    expect(citationParts("a [1][3] b [99]", [one, three])).toEqual([
      { type: "text", text: "a " },
      { type: "citation", rank: 1, number: 1, source: one },
      { type: "citation", rank: 3, number: 2, source: three },
      { type: "text", text: " b [99]" },
    ]);
  });

  it("reads the research's groups by document type", () => {
    expect(citationParts("x [3]", { news: [three], page: [one] })).toEqual([
      { type: "text", text: "x " },
      { type: "citation", rank: 3, number: 1, source: three },
    ]);
  });

  it("is the text alone without markers or sources", () => {
    expect(citationParts("no markers", [one])).toEqual([{ type: "text", text: "no markers" }]);
    expect(citationParts("[1]", undefined)).toEqual([{ type: "text", text: "[1]" }]);
    expect(citationParts("", [one])).toEqual([]);
  });
});

describe("dense citation numbering (T1440)", () => {
  it("shows a single source cited as [3] as citation 1", () => {
    expect(citationParts("Only one [3].", [one, two, three])).toEqual([
      { type: "text", text: "Only one " },
      { type: "citation", rank: 3, number: 1, source: three },
      { type: "text", text: "." },
    ]);
  });

  it("numbers by first citation, a source cited twice keeping its first number", () => {
    const parts = citationParts("a [3] b [1] c [3]", [one, two, three]);
    const cited = parts.flatMap((p) => (p.type === "citation" ? [[p.rank, p.number]] : []));
    expect(cited).toEqual([
      [3, 1],
      [1, 2],
      [3, 1],
    ]);
  });

  it("reads the list form, a number that names no source staying text", () => {
    expect(citationParts("x [1, 3]", [one, three])).toEqual([
      { type: "text", text: "x " },
      { type: "citation", rank: 1, number: 1, source: one },
      { type: "citation", rank: 3, number: 2, source: three },
    ]);
    expect(citationParts("x [3, 99]", [three])).toEqual([
      { type: "text", text: "x " },
      { type: "citation", rank: 3, number: 1, source: three },
      { type: "text", text: "[99]" },
    ]);
  });

  it("does not renumber a marker cut mid-stream until it closes", () => {
    expect(citationParts("a [2] b [3", [two, three])).toEqual([
      { type: "text", text: "a " },
      { type: "citation", rank: 2, number: 1, source: two },
      { type: "text", text: " b [3" },
    ]);
    expect(citationNumbers("a [2] b [3", [two, three])).toEqual(new Map([[2, 1]]));
  });

  it("shares one numbering across several texts", () => {
    const numbers = citationNumbers(["first [2]", "second [1][2]"], [one, two]);
    expect(numbers).toEqual(
      new Map([
        [2, 1],
        [1, 2],
      ]),
    );
    expect(citationParts("second [1][2]", [one, two], numbers)).toEqual([
      { type: "text", text: "second " },
      { type: "citation", rank: 1, number: 2, source: one },
      { type: "citation", rank: 2, number: 1, source: two },
    ]);
  });

  it("keeps the source and its rank on every part, for the click signal", () => {
    const [, part] = citationParts("x [2]", [two]);
    expect(part).toMatchObject({ type: "citation", rank: 2, source: two });
  });

  it("lists the cited sources in citation order, and the uncited after them without gaps", () => {
    expect(citedSources("a [3] b [1]", [one, two, three])).toEqual([
      { number: 1, rank: 3, cited: true, source: three },
      { number: 2, rank: 1, cited: true, source: one },
    ]);
    expect(citedSources("a [3]", [one, two, three], { uncited: true })).toEqual([
      { number: 1, rank: 3, cited: true, source: three },
      { number: 2, rank: 1, cited: false, source: one },
      { number: 3, rank: 2, cited: false, source: two },
    ]);
    expect(citedSources("nothing cited", [one])).toEqual([]);
  });
});
