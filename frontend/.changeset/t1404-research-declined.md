---
"@viglet/turing-sdk": minor
---

A deep-dive research that no document answers ends in `status: "declined"` with the site agent's decline words in `declined` (T1404), instead of an error. `postResearch` passes them to `onDeclined` and in `result.declined`. Needs a Turing server that sends the `declined` event; with an older one the research still ends in `error`.
