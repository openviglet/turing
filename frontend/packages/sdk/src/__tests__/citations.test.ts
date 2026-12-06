import { describe, expect, it } from "vitest";
import { citationParts } from "../citations.js";

const one = { rank: 1, title: "Um", url: "https://example.org/1" };
const three = { rank: 3, title: "Três", url: "https://example.org/3" };

describe("citationParts (T1427)", () => {
  it("splits a text into citations of known sources and text, an unknown marker staying text", () => {
    expect(citationParts("a [1][3] b [99]", [one, three])).toEqual([
      { type: "text", text: "a " },
      { type: "citation", rank: 1, source: one },
      { type: "citation", rank: 3, source: three },
      { type: "text", text: " b [99]" },
    ]);
  });

  it("reads the research's groups by document type", () => {
    expect(citationParts("x [3]", { news: [three], page: [one] })).toEqual([
      { type: "text", text: "x " },
      { type: "citation", rank: 3, source: three },
    ]);
  });

  it("is the text alone without markers or sources", () => {
    expect(citationParts("no markers", [one])).toEqual([{ type: "text", text: "no markers" }]);
    expect(citationParts("[1]", undefined)).toEqual([{ type: "text", text: "[1]" }]);
    expect(citationParts("", [one])).toEqual([]);
  });
});
