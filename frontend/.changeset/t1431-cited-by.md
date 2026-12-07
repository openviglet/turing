---
"@viglet/turing-sdk": patch
---

`TurAnswerTrace` gains optional `citedBy` (T1431): `"markers"` when the answer's `[n]` name its citations, `"attributed"` when the answer named none and Turing named the sources that support it after it ended, `"none"` for the fallback list. A Turing server before 2026.3.8 does not send it.
