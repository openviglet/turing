---
"@viglet/turing-sdk": minor
---

`TurSearchRequest` and `SearchParams` gain optional `prefer` (T1410): `field:value` pairs, such as `site_key:projetos`, whose documents rank first among equally scored results without filtering any out. A Turing server before 2026.3.8 ignores it.
