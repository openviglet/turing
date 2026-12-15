---
title: "REST API Reference"
description: "REST API endpoints for Semantic Navigation search, autocomplete, spell check, and more."
---
This page is the reference for developers who call Viglet Turing over HTTP: every endpoint
group, its parameters and its response, with an example for each. All endpoints use **JSON**. Public endpoints (search, chat, autocomplete) require no authentication. Administrative endpoints require a `Key` header.

For authentication details, see [Authentication](/docs/security-authentication/). For the interactive API explorer, visit `http://localhost:2700/swagger-ui.html`.

---

## Authentication

Protected endpoints require an **API Token** in the `Key` request header:

```text
Key: <YOUR_API_TOKEN>
```

Create tokens in **Administration → API Tokens**. See [Authentication](/docs/security-authentication/) for step-by-step instructions.

A `POST`, `PUT` or `DELETE` that carries a valid `Key` needs no CSRF token: the key is what authenticates it, so a server-to-server call has no `XSRF-TOKEN` cookie to send back. Requests authenticated by a browser session still need one.

**Example, authenticated API call:**

```bash
curl "http://localhost:2700/api/sn/Sample/search?q=cloud&_setlocale=en_US" \
  -H "Key: <YOUR_API_TOKEN>" \
  -H "Accept: application/json"
```

<a id="partitioned-keys"></a>

### Partitioned keys for a shared site

Several clients can share one SN site, each writing its own documents with a field that tells them apart, for example `site_key`. Bind each client's token to its partition: in **Administration → API Tokens**, set **Partition of a shared site** to the field and the value (`site_key` and `a.example.org`), or send `partitionField` and `partitionValue` to `/api/dev/token`.

The server then confines that key, whatever the request asks for:

| Endpoint | With a partitioned key |
|---|---|
| Search: `GET`/`POST /api/sn/{site}/search`, `/search/query`, `/search/list`, `/search/list/query` | Only the partition's documents are returned, and facets count only them. The similar-documents widget and duplicate clusters are left out, and the search cache is not used. |
| `/search/locales`, `/search/sort-options`, `POST /click` | As for any key |
| `GET /api/sn/{site}/search/similar`, `POST /search/similar/query` | Only the partition's documents are returned, for a seed document in the partition (another seed answers `[]`). The lexical (MLT) path answers, even on a site whose vector mode would otherwise answer. |
| `GET /api/sn/{site}/search/document` | Only the partition's documents are returned, and `404` when none of the ids is in it |
| `GET /api/sn/{site}/ac`, `POST /ac/query` | Suggestions are the site's terms that occur in the partition's documents, never another partition's |
| `GET /api/sn/{site}/{locale}/spell-check` | No correction: the dictionary is built from the whole site |
| `GET /api/sn/{site}/{locale}/related-terms` | As for any key: the thesaurus is site configuration |
| `GET /api/sn/{siteId}/metrics/failed-searches`, `/content-gaps`, `/searched-terms`, `/clicks` | Read from the partition's searches and clicks only. Searches and clicks logged before the logs carried the partition are not counted |
| `POST /api/sn/import`, `/import/bulk` | Each document gets the partition value stamped on. A `CREATE` or `DELETE` whose id already belongs to another partition, or to a document stored without one, is refused with `403`, and so is a document that carries a different value. A [delete by field](/docs/import-export/#deleting-documents) gets the partition added, so it stays inside the partition; a delete by type is refused. |
| `GET /api/sn`, `GET /api/sn/{siteId}` | Read-only, as for any key: the site's configuration is shared by every partition. Changing or deleting a site, and the site export, are refused |
| `POST /api/sn/manifest/plan` | As for any key |
| `POST /api/sn/manifest` | Answers as for any key when the manifest matches the site as it is, so a connector can re-post it on every run. A manifest that would create the site or change anything on it is refused with `403`, because the schema is shared by every partition: provision it with a key without a partition |
| `POST /api/v2/summary` | Summarises the data you send, and caches the summary apart from every other key's, so two partitions using the same `cacheKey` never read each other's |
| `GET /api/sn/{site}/ai/capabilities`, `/chat/enabled`, `/copilot/available`, `/summary/available` | As for any key: each answers from the site's configuration, and none returns a document |
| `/api/sn/{siteId}/spotlight` (list, read, create, change, delete) | A spotlight created with the key belongs to its partition: it shows only in the partition's searches, and the key lists, changes and deletes only those. Spotlights made without a partition show in every search, and the key cannot see or change them. A pinned document from another partition is left out of the results |
| `GET /api/sn/{siteId}/synonym`, `/synonym/{id}` | As for any key. Changing synonyms is refused with `403`, because the site has one set of synonyms that every partition shares |
| `POST /api/sn/{site}/chat/conversation`, `GET /api/sn/{site}/answer` | The answer is grounded only in the partition's documents, and runs without the agent's tools. Natural-language filters are not extracted from the question. A site whose AI index was built before its documents carried the partition field answers that the index holds nothing for the partition until an administrator reindexes the site's vectors. A site answered by the catalog assistant (vectorless) refuses the key |
| `POST /api/sn/{site}/nl-filters` | Each value is checked against the values the partition's documents hold, so a value only another partition holds is dropped |
| `GET /api/sn/{site}/search/duplicates`, `POST /search/duplicates/query` | A seed document outside the partition answers an empty cluster, and only the partition's documents can join one. A site whose vectors were written before they carried the partition field answers `403` until an administrator reindexes it |
| `POST /api/sn/{site}/copilot`, `/copilot/kit` | The catalog assistant answers, and stages kits, from the partition's documents only. A vectorless site's chat (`/chat/conversation`, answered by this assistant) still refuses the key |
| Every other endpoint, including the other chat endpoints, the DSL `_search`, ranking expressions and the other tuning APIs, the other metrics, the zip import and MCP | Refused with `403` (`401` on MCP) until it enforces partitions |

A key without a partition, and a browser session, are not affected. A session the key opens keeps its partition, so a client that resends the session cookie without the key is confined the same way, and a request that sends a key is answered as that key even beside another key's session. The partition field must be a stored field, because the import reads it back from the stored document before it replaces or deletes one.

### Public endpoints (no authentication required)

Certain endpoints are publicly accessible, allowing client applications to perform searches and chat without managing sessions:

| Endpoint | Purpose |
|---|---|
| `GET /api/sn/*/search` | Semantic Navigation search |
| `POST /api/sn/*/search/query` | Semantic Navigation search, JSON body ([POST-native search](#post-native-search)) |
| `POST /api/sn/*/search/list/query` | Select-list projection, JSON body |
| `GET /api/sn/*/search/similar` | Documents similar to `id`, narrowed by `fq[]`, `fq.and[]`, `fq.or[]`, `fq.op` and `fqi.op` like a search: `fq[]=site_key:a&fq[]=site_key:b&fqi.op=OR` returns neighbours from either site. Each neighbour carries `id`, `title`, `type`, `url`, and `image` and `excerpt` read from the site's default image and description fields (`image` and `abstract` when it sets none), absent when the document has neither |
| `GET /api/sn/*/search/duplicates` | Near-identical copies of `id` (hybrid sites), with `threshold` and `rows`. `fq[]`, `fq.and[]`, `fq.or[]`, `fq.op` and `fqi.op` keep the cluster to the documents a search with those filters would return, and `rows` counts what passes. An engine that cannot restrict a search to ids answers the seed alone when filters are sent |
| `POST /api/sn/*/search/similar/query`, `POST /api/sn/*/search/duplicates/query` | The same two calls with a JSON body, answering as the GET does: `{"id": "post-7", "rows": 6, "locale": "en_US", "fq": ["site_key:a", "site_key:b", "type:post"], "fqItemOperator": "OR"}`. The body takes `fq`, `fqAnd`, `fqOr`, `fqOperator` and `fqItemOperator` as [POST-native search](#post-native-search) does, plus `mode` for similar and `threshold` for duplicates. A filter value can hold a comma or a space without escaping |
| `GET /api/sn/*/chat` | GenAI chat on an SN Site |
| `GET /api/sn/*/ac` | Autocomplete |
| `POST /api/sn/*/ac/query` | Autocomplete, JSON body |
| `POST /api/sn/*/nl-filters` | A visitor's description as search filters ([Natural-language filters](#natural-language-filters)) |
| `POST /api/genai/chat` | Direct GenAI chat |
| `POST /api/ocr/**` | OCR text extraction |
| `POST /api/v2/integration/**` | External integration endpoints |
| `GET /api/v2/guest/status`, `GET /api/v2/guest/login` | The read-only guest console: `status` says whether the host offers it, and `login` signs the browser in as the guest and opens the console. Off unless the host sets `turing.guest-console.enabled=true` (local authentication only). The guest browses every screen and saves nothing: every request that would change something answers `403`, and so do the users, groups, API tokens, gateway keys and exports |
| `POST /graphql` | GraphQL queries |
| `GET /api/login` | Login endpoint |

All other endpoints require authentication, including the full administration API, user management, site configuration, and AI Agent management.

---

## OpenAPI & Swagger

Explore and test every endpoint interactively:

| Interface | URL |
|---|---|
| **Swagger UI** | `http://localhost:2700/swagger-ui.html` |
| **OpenAPI 3.0 spec** | `http://localhost:2700/v3/api-docs` |

---

## Errors

An error answers with an RFC 9457 problem body: `status`, `title`, `detail`, a `type` URI under `tag:viglet.com,2026:errors/`, a `correlationId` to quote when you report it, and a `timestamp`. Two `400` answers name what to change:

| Mistake | `type` ends in | Extra properties |
|---|---|---|
| A query parameter is missing or does not convert (`?page=abc`) | `validation` | `parameter`: its name |
| A JSON body field does not bind: an enum value the type does not have, or a string where a number goes | `validation` | `field`: its JSON path, such as `[0].type`; `expected`: the type it needs; for an enum, `accepted` (the values it takes) and `value` (what was sent, up to 100 characters) |

A body that is not JSON at all, or is missing, answers `400` with a `type` ending in `malformed-request` and no `field`.

---

## Semantic Navigation API

### Search

The core search endpoint. Returns results, facets, spotlights, spell-check suggestions, and pagination.

```http
GET  http://localhost:2700/api/sn/{siteName}/search
POST http://localhost:2700/api/sn/{siteName}/search
```

**Query Parameters (GET):**

| Parameter | Required | Description |
|---|---|---|
| `q` | ✅ | Search query. A `name:` is a field only when `name` is one of the site's fields; any other colon (`Name: Subtitle`) is searched as text |
| `_setlocale` | ✅ | Locale code (e.g., `en_US`, `pt_BR`) |
| `p` | | Page number (default: `1`) |
| `rows` | | Results per page (overrides site default) |
| `sort` | | Sort field and direction (e.g., `date desc`) |
| `fq[]` | | Filter query: apply a facet filter (e.g., `fq[]=type:news`). A leading `-` excludes the value instead: `fq[]=site_key:a&fq[]=-source_apps:wordpress` answers the documents under `a` that did not come from the [WordPress plugin](/docs/integrations/wordpress/). An exclusion always narrows, whatever `fq.op` or `fqi.op` say, also inside `fq.or[]`, and on its own it matches every other document. A Content AI source answers 400, as it cannot exclude |
| `fq.and[]` / `fq.or[]` | | Filter queries every result must match / of which a result must match one |
| `fq.op` | | How filters on different fields combine: `AND`, `OR` or `NONE` (the site's setting) |
| `fqi.op` | | How the values of one field combine: `AND`, `OR` or `NONE`. `fqi.op=OR` with `fq[]=site_key:a&fq[]=site_key:b` returns both sites' documents, and applies to every field in the request |
| `group` | | Group results by a field value |
| `exf` | | A facet field to leave out of this response, repeatable (`exf=year&exf=type`): the engine does not compute it and the response does not carry it, while a filter on it still applies. Unknown names are ignored. Lets one page drop a facet the rest of the site shows |
| `prefer` | | A `field:value` pair whose documents rank first among results that score about the same, repeatable (`prefer=site_key:projetos`). It never filters: the total is the same with or without it. It weighs less than the site's own [ranking expressions](/docs/semantic-navigation/#result-ranking), so they still decide the order. Up to five are read; a field the site does not configure, or a value with a quote or backslash, is ignored |

**Example (GET):**

```bash
curl "http://localhost:2700/api/sn/Sample/search?q=enterprise+search&p=1&_setlocale=en_US&rows=10" \
  -H "Accept: application/json"
```

#### Search response structure

The search response is a **self-describing navigational JSON**: every link a user might follow (apply a filter, remove a filter, paginate, filter by metadata) is pre-built and ready to use. The front-end does not need to construct query strings or manage filter state.

```json
{
  "pagination": [
    { "type": "CURRENT", "text": "1", "href": "...", "page": 1 },
    { "type": "NEXT",    "text": "Next", "href": "...", "page": 2 }
  ],
  "queryContext": {
    "count": 42,
    "index": "Sample",
    "limit": 10,
    "offset": 0,
    "page": 1,
    "pageCount": 5,
    "pageEnd": 10,
    "pageStart": 1,
    "responseTime": 23,
    "query": { ... },
    "defaultFields": { ... },
    "facetType": "AND",
    "facetItemType": "AND"
  },
  "results": {
    "document": [
      {
        "source": "TURING",
        "elevate": false,
        "fields": { "title": "...", "url": "...", ... },
        "metadata": [
          { "name": "type", "values": [ { "label": "article", "link": "..." } ] }
        ]
      }
    ]
  },
  "widget": {
    "facet": [ ... ],
    "secondaryFacet": [ ... ],
    "facetToRemove": { ... },
    "similar": [ ... ],
    "spellCheck": { ... },
    "spotlights": [ ... ],
    "locales": [ ... ],
    "cleanUpFacets": "...",
    "selectedFilterQueries": [ ... ]
  },
  "groups": [ ... ]
}
```

**Top-level sections:**

| Section | Description |
|---|---|
| **pagination** | Pre-built page links (`FIRST`, `PREVIOUS`, `CURRENT`, `NEXT`, `LAST`), the front-end follows them directly |
| **queryContext** | Result count, page info, response time, active facet operators, and default field mappings |
| **results.document** | Array of matched documents. Each contains `fields` (all indexed values), `metadata` (facet values with pre-built filter links), `source`, and `elevate` flag |
| **widget.facet** | Primary facet groups with counts and pre-built filter/clear links per value. Enabled by `Facet = true` |
| **widget.secondaryFacet** | Separate facet groups for fields promoted to Secondary Facet, independent from `facet`, for different UI treatment (e.g., tabs) |
| **widget.similar** | More Like This results. Enabled by `MLT = true` |
| **widget.spellCheck** | Spelling correction with `original`, `corrected` text, and `usingCorrectedText` flag. Enabled by `Spell Check = true` |
| **widget.spotlights** | Curated documents injected at configured positions when the query matches a spotlight term |
| **widget.locales** | All configured locales with pre-built links: use as valid values for `_setlocale` |
| **widget.cleanUpFacets** | Pre-built link to clear the active facet filters, keeping those of a secondary facet (the selected tab) |
| **groups** | Grouped results when the `group` parameter is used |

**Self-describing navigation** operates at three levels:

1. **Facet navigation**: Each facet value carries pre-built links for applying, removing, or clearing filters
2. **Document metadata navigation**: Each result's metadata values carry filter links (e.g., click a `type:article` tag to filter all articles)
3. **Pagination**: Next/previous/specific page links are included; no offset calculation needed

A Viglet Turing search UI can be built as a **pure rendering layer**: render results, facets, tags, pagination, and locale switchers directly from the response. Adding a new facet to the SN Site configuration propagates automatically, with no client code changes.

**Locale selection:**

```http
GET /api/sn/{siteName}/search?q=annual+report&_setlocale=pt_BR
```

**Keeping a search out of the metrics:** a request sent with an API key or a signed-in session can add `populateMetrics=false`, so a probe, a test or a monitoring check never shows up in the site's search insights. An anonymous request is counted whatever it sends, so a visitor cannot hide searches. Autocomplete and the answer stream are never counted as searches.

```http
GET /api/sn/{siteName}/search?q=annual+report&populateMetrics=false
```

**Saying where a search came from:** a page that starts a search itself, rather than a visitor typing it, can add `origin` with a short tag. A 404 page that searches the words of its broken address sends `origin=404`. The tag is stored with the search, and the [search insights](#search-insights-api) can read those searches apart from the typed ones. It takes letters, digits, `-` and `_`, up to 64 characters, and is stored in lower case. A value that is not such a tag is ignored, and the search still runs.

```http
GET /api/sn/{siteName}/search?q=exposicao+casarao&origin=404
```

#### POST body parameters

The POST endpoint accepts the same query parameters plus additional fields in the JSON body:

| Field | Type | Description |
|---|---|---|
| `userId` | `string` | User identifier (for metrics and latest searches) |
| `query` | `string` | Search query (alternative to `q` query param) |
| `locale` | `string` | Locale code (alternative to `_setlocale` query param) |
| `page` | `integer` | Page number |
| `rows` | `integer` | Results per page |
| `sort` | `string` | Sort field and direction |
| `group` | `string` | Group results by field |
| `fq` | `string[]` | Filter queries |
| `fqAnd` | `string[]` | AND filter queries |
| `fqOr` | `string[]` | OR filter queries |
| `fqOperator` | `string` | Filter query operator between facets |
| `fqItemOperator` | `string` | Filter query operator within facet values |
| `fieldList` | `string[]` | Restrict which fields are returned |
| `disableAutoComplete` | `boolean` | Disable autocomplete suggestions (default: `false`) |
| `populateMetrics` | `boolean` | Enable search metrics recording (default: `true`) |
| `origin` | `string` | Where the search came from, such as `404`, recorded with it for the search insights (see above) |
| `targetingRules` | `string[]` | Targeting rules: see [Targeting Rules](/docs/targeting-rules/) |
| `targetingRulesWithCondition` | `map` | Targeting rules with conditions |
| `targetingRulesWithConditionAND` | `map` | Targeting rules with AND conditions |
| `targetingRulesWithConditionOR` | `map` | Targeting rules with OR conditions |

**Example (POST with targeting rules):**

```bash
curl -X POST "http://localhost:2700/api/sn/Sample/search" \
  -H "Content-Type: application/json" \
  -d '{
    "query": "benefits",
    "locale": "en_US",
    "rows": 10,
    "targetingRules": ["department:HR", "department:Finance"]
  }'
```

For the full Targeting Rules reference (rule types, Solr query generation, fallback clause, and practical examples) see [Targeting rules](/docs/targeting-rules/).

---

<a id="post-native-search"></a>

### POST-native search

`POST /api/sn/{siteName}/search` above is the **authenticated** endpoint: it accepts
the impersonation fields (`userId`, the conditional targeting maps) and
`populateMetrics: true`, and returns `401` without a principal.

For public, client-side search there is a second, **anonymous** POST endpoint that
takes a clean read-only JSON body. A search's [origin](#search) goes on its query string, `POST /api/sn/{siteName}/search/query?origin=404`, or in the body as `"origin": "404"`; when both are sent, the query string wins:

```http
POST http://localhost:2700/api/sn/{siteName}/search/query
```

Use it when a filter value can contain a character that means something in a query
string: `&`, `=`, `+`, `#`, `%` or a space. A JSON body has no query-string
grammar, so a value like `section:RAG & Chat` cannot be mis-read as query
structure. `GET /search` and its links remain the right choice for deep-linkable,
bookmarkable, SEO-crawlable and no-JS search pages.

| Field | Type | Description |
|---|---|---|
| `q` (alias `query`) | `string` | Search query (default `*`) |
| `locale` | `string` | Locale code, e.g. `en_US` |
| `page` (alias `p`) | `integer` | Page number (default `1`) |
| `rows` | `integer` | Results per page |
| `sort` | `string` | `relevance`, `newest`, `oldest` or a custom sort name |
| `group` | `string` | Group results by field |
| `fq` / `fqAnd` / `fqOr` | `string[]` | Filter queries, each a raw `field:value` |
| `fqOperator` / `fqItemOperator` | `string` | Operators between / within facet groups |
| `fieldList` (alias `fl`) | `string[]` | Restrict which fields are returned |
| `excludeFacets` (alias `exf`) | `string[]` | Facet fields to leave out of this response: they are not computed or returned, a filter on them still applies, and unknown names are ignored. Echoed |
| `prefer` | `string[]` | `field:value` pairs ranked first among equally scored results, never filtered on; see the GET `prefer` above. Echoed, so the next page keeps them |
| `targetingRules` | `string[]` | Targeting rules (no conditional maps, read-only) |
| `autoCorrectionDisabled` | `boolean` | Skip spelling auto-correction (default `true`) |
| `responseFormat` | `string` | `LINKS` (default) or `STRUCTURED` (see below) |
| `includeSortOptions` | `boolean` | `false`. When `true`, a `STRUCTURED` response also carries `sortOptions` |
| `mode` | `string` | `standard` (default) or `instant`. Send `instant` from a search box that updates while the visitor types: the last term of `q` matches as a prefix (`work` finds "Workshop"), and the query is not recorded in the search metrics. A query that already uses syntax (a phrase, `field:value`, a wildcard, `AND`/`OR`/`NOT`) and a last term shorter than 2 characters run as typed. A colon after a word that is not one of the site's fields is not syntax: `Name: Subti` still finds "Name: Subtitle". `request.q` echoes what was typed |
| `populateMetrics` | `boolean` | `true`. Send `false` to keep a provisional search out of the search metrics while it still runs exactly as typed, for example a first search your client refines right after. Only `false` has an effect (`true` does not record an `instant` search), and the echoed `request` never carries `false`, so the refined search built from it is recorded |
| `relaxNoResults` | `boolean` | `false`. Send `true` to retry this search with its main words when nothing matches every word, as the site's [**Retry with the main words on no results**](/docs/semantic-navigation/#wildcard) does for every search. The response says `queryContext.relaxed`, and the search metrics record `q` as typed with the count returned. Ignored in `instant` mode. Echoed |

The endpoint is anonymous and **CSRF-exempt**, so a browser client needs no
`/csrf` priming round-trip.

```bash
curl -X POST "http://localhost:2700/api/sn/Sample/search/query"   -H "Content-Type: application/json"   -d '{
    "q": "chat",
    "locale": "en_US",
    "fq": ["section:RAG & Chat"],
    "responseFormat": "STRUCTURED"
  }'
```

#### The `STRUCTURED` response

`responseFormat: "LINKS"` (the default) returns the same link-bearing body as the
GET endpoint, so a client can move to POST without changing how it reads the
response.

`responseFormat: "STRUCTURED"` returns a **link-free** body instead. The contract
is: *take the echoed `request`, apply one structured change, send it back.*

```json
{
  "request": { "q": "chat", "page": 1, "locale": "en_US", "fq": ["section:RAG & Chat"] },
  "icon": "tabler:building-store",
  "queryContext": { "count": 42, "facetItemType": "OR" },
  "results": {
    "document": [
      {
        "elevate": false,
        "fields": { "id": "doc-1", "title": "Grounding a chat on your own content" },
        "metadata": [
          {
            "field": "author",
            "value": "Ada",
            "filterQuery": "author:Ada",
            "text": "Ada",
            "selected": false,
            "action": "ADD"
          }
        ]
      }
    ]
  },
  "pagination": [
    { "type": "CURRENT", "text": "1", "page": 1, "current": true },
    { "type": "NEXT",    "text": "Next", "page": 2, "current": false }
  ],
  "facets": [
    {
      "name": "section",
      "label": "Section",
      "multiValued": true,
      "clearFilterQueries": ["section:RAG & Chat"],
      "items": [
        {
          "field": "section",
          "value": "RAG & Chat",
          "filterQuery": "section:RAG & Chat",
          "label": "RAG & Chat",
          "count": 12,
          "selected": true,
          "action": "REMOVE"
        }
      ]
    }
  ],
  "selectedFilterQueries": ["section:RAG & Chat"],
  "spellCheck": { "correctedText": false, "usingCorrectedText": false },
  "locales": [{ "locale": "en_US", "selected": true }],
  "similar": [{ "id": "doc-2", "title": "Tuning your retrieval", "url": "/tuning" }],
  "spotlights": [{ "id": "sp-1", "position": 1, "title": "Start here", "link": "/start" }]
}
```

A few fields carry state rather than navigation, and are present only when the
site or the request produced them:

| Field | When it appears |
|---|---|
| `icon` | the site configured an icon. A plain [Iconify](https://icon-sets.iconify.design/) name (`tabler:building-store`). Render it as the search header's brand mark, falling back to your own logo when absent |
| `similar` | the request named a seed document: the "more like this" neighbours, each `{ id, title, type, url }` |
| `spotlights` | the site pinned documents for this query: each `{ id, position, title, type, referenceId, content, link }`, `position` being the 1-based slot to inject it at |
| `sortOptions` | the request asked for `includeSortOptions` (see below) |

`url` and `link` above are the **documents' own destinations**, the same kind of
value `results[].fields.url` carries, not search actions. Every *navigation*
the `LINKS` response spells as a URL is a value to put on the next request:

| Instead of following… | Do this |
|---|---|
| a facet item's `link` | apply `item.action` (`ADD` / `REMOVE` / `REPLACE`) to `request.fq` using `item.filterQuery` |
| a document's `metadata[].href` | apply the chip's own `action` to `request.fq` using its `filterQuery`, exactly as for a facet item, because it is the same action (chips are `{field, value, filterQuery, text, selected, action}` here) |
| a facet's `cleanUpLink` | remove `facet.clearFilterQueries` from `request.fq` |
| the widget's `cleanUpFacets` | clear `request.fq` (see `selectedFilterQueries`) |
| a pagination `href` | set `request.page = page.page` |
| a locale `link` | set `request.locale` |
| a spell-check `link` | set `request.q = spellCheck.correctedTextValue` |

An applied facet stays in `facets` whatever the site's facet item type. Its
selected value has `selected: true` and the facet's `clearFilterQueries` names
what to remove. In the `LINKS` response, a site whose item type is not `OR` drops an applied facet and
lists it under `widget.facetToRemove`.

Both JavaScript SDKs do this for you: see
[`@viglet/turing-sdk`](/docs/javascript-sdk/) (`toggleFacet`, `clearFacet`,
`clearAllFilters`, `goToPage`, `applySpellCheck`) and
[`@viglet/turing-react-sdk`](/docs/react-sdk/).

#### Sort options in one round-trip

The sort option list has its own endpoint
(`GET /api/sn/{siteName}/search/sort-options`) and is **not** part of the
response by default: the control is already rendered on every request after the
first. To paint it on the *first* frame without a second call, ask for it:

```json
{ "q": "chat", "responseFormat": "STRUCTURED", "includeSortOptions": true }
```

The response then carries a `sortOptions` array of `{ "value", "label" }`,
exactly what the dedicated endpoint serves. Put the chosen `value` on
`request.sort`.

The flag is **not** echoed back on `request`, so re-sending the echoed object
asks for results without re-fetching the list. It has no effect on a `LINKS`
response.

#### `responseFormat` on GET

`responseFormat` is a plain request field, not an `Accept` header, so the GET
search endpoint honours it too, handy for comparing the two shapes against one
query, or for a server-rendered page that wants facet *data* without parsing
links:

```http
GET http://localhost:2700/api/sn/{siteName}/search?q=chat&responseFormat=STRUCTURED
```

The value is case-insensitive (`structured` works). Omitting it returns the
regular link-bearing response, unchanged; an unrecognised value returns
`400 Bad Request` rather than silently falling back.

#### Autocomplete and select-list over POST

The same body works on the other two read endpoints, so a whole search surface can
be POST-only:

```http
POST http://localhost:2700/api/sn/{siteName}/ac/query
POST http://localhost:2700/api/sn/{siteName}/search/list/query
```

Both return exactly what their GET counterparts return (a list of suggestions and
a select-list projection). Neither carries links, so `responseFormat` does not
apply to them.

```bash
curl -X POST "http://localhost:2700/api/sn/Sample/ac/query"   -H "Content-Type: application/json"   -d '{ "q": "enter", "locale": "en_US", "rows": 10 }'
```

### Version 2 search path

`/api/v2/sn/{siteName}/search` answers search requests (`GET` and `POST`) as the endpoint
above does, with `GET /api/v2/sn/{siteName}/search/list`,
`GET /api/v2/sn/{siteName}/search/locales` and `POST /api/v2/sn/{siteName}/search/latest`
beside it. A locale left out defaults to the site's first one.

---

### Autocomplete

Returns suggestions for the given prefix. Ideal for search-as-you-type UIs.

```http
GET http://localhost:2700/api/sn/{siteName}/ac
```

| Parameter | Required | Description |
|---|---|---|
| `q` | ✅ | Prefix to complete |
| `_setlocale` | ✅ | Locale |
| `rows` | | Maximum number of suggestions |
| `fq[]`, `fq.and[]`, `fq.or[]` | | Keep only suggestions found in the documents these filters admit |

Suggestions are always terms, with no highlighting markup. With filters, or for an API key bound to a partition, they are still terms, but only those that occur in the documents inside the scope: `ac?q=works&fq[]=type:post` answers `workshop` when a post holds it, and leaves out terms that only other types hold.

**Example:**

```bash
curl "http://localhost:2700/api/sn/Sample/ac?q=enter&_setlocale=en_US"
```

**Response:**

```json
["enterprise", "enterprise search", "enterprise AI", "entries"]
```

A `POST /api/sn/{siteName}/ac/query` variant takes the same JSON body as
[POST-native search](#post-native-search): use it when a filter narrowing the
suggestions contains a query-string character.

---

### Latest searches

Returns the most recent search terms for a given user: useful for personalised search history UIs.

```http
POST http://localhost:2700/api/sn/{siteName}/search/latest
```

| Parameter | Location | Description |
|---|---|---|
| `q` | Query | Current query |
| `rows` | Query | Max results (default: `5`) |
| `_setlocale` | Query | Locale |
| `userId` | Body (JSON) | User identifier |

**Example:**

```bash
curl -X POST "http://localhost:2700/api/sn/Sample/search/latest?q=cloud&rows=5&_setlocale=en_US" \
  -H "Key: <API_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{ "userId": "user123" }'
```

**Response:**

```json
["cloud computing", "cloud storage", "cloud security"]
```

---

### Search locales

Lists all configured locales for a Semantic Navigation Site.

```http
GET http://localhost:2700/api/sn/{siteName}/search/locales
```

**Response:**

```json
[
  { "locale": "en_US", "link": "/api/sn/Sample/search?_setlocale=en_US" },
  { "locale": "pt_BR", "link": "/api/sn/Sample/search?_setlocale=pt_BR" }
]
```

---

### Spell check

Corrects a query against the site's indexed vocabulary.

```http
GET http://localhost:2700/api/sn/{siteName}/{locale}/spell-check
```

| Parameter | Required | Description |
|---|---|---|
| `q` | ✅ | Text to check |

**Example:**

```bash
curl "http://localhost:2700/api/sn/Sample/en_US/spell-check?q=entirprise"
```

---

<a id="natural-language-filters"></a>

### Natural-language filters

Turns a visitor's description into the `q` and `fq` of the site's own search, so a page can show the ranked, faceted results for "part-time job near the subway in Sao Paulo" instead of a chat answer.

```http
POST http://localhost:2700/api/sn/{siteName}/nl-filters
```

| Body field | Required | Description |
|---|---|---|
| `text` | ✅ | The visitor's request |
| `locale` | | Search locale; when left out, the site's first locale |
| `filters` | | Field to accepted values, for example `{"site_key": ["a"]}`: each value is checked only against the values these documents hold |

**Example:**

```bash
curl -X POST "http://localhost:2700/api/sn/jobs/nl-filters" \
  -H "Content-Type: application/json" \
  -d '{"text": "meio periodo em sao paulo, sem experiencia", "locale": "pt_BR"}'
```

```json
{
  "available": true,
  "text": "meio periodo em sao paulo, sem experiencia",
  "q": "sem experiencia",
  "filters": [
    { "field": "city", "values": ["São Paulo"], "rangeStart": null, "rangeEnd": null,
      "sourceWords": ["sao paulo"], "confidence": 1.0, "grounded": true },
    { "field": "workload", "values": ["Part-time"], "rangeStart": null, "rangeEnd": null,
      "sourceWords": [], "confidence": 0.6, "grounded": true }
  ],
  "fq": ["city:São Paulo", "workload:Part-time"],
  "dropped": []
}
```

Pass `q` and `fq` to the search ([`POST /api/sn/{site}/search/query`](#post-native-search)) as they are. Viglet Turing checks every value against the values the site actually holds and spells it the way the site indexes it (`sao paulo` becomes `São Paulo`). A value the site does not hold is left out of `fq` and listed in `dropped` with the reason (`NOT_IN_SITE`, or `UNKNOWN_FIELD` for a field the site does not have). Before a value is dropped, Viglet Turing looks for it in the site's other facet fields: when exactly one of them holds it, the filter moves there (`type:chat` becomes `kind:CHAT` on a site that declares `kind`). The same move applies to a value on a string field that is not a facet, which could not be checked otherwise. A short name the site does not hold as such grounds to the value that contains all its words: `Casarão` becomes `Casarão Educacao` when exactly one value of the field holds that word, compared without case or accents, as whole words, and ignoring stop words such as `e` and `de`. The filter's `confidence` is then `0.6`, and a name two values share stays in `dropped` as `NOT_IN_SITE`.

A word that is part of a longer proper name in the text is never read as a value on its own. In "O que é o Centro Cultural?", `Cultural` names the place, so it is not the event type `Cultural`: the value is listed in `dropped` with the reason `PART_OF_NAME` and its words stay in `q`. A name is two or more capitalised words, with a short connector such as `de` or `of` allowed between them. The whole name can still be a value (`Centro Cultural` on a location facet that holds it). Capitals count only when the text also has words in lower case, so a text typed in capitals or with every word capitalised has no names.

A word that names a value a facet field holds becomes that filter, not a search word: in "palestras sobre democracia", `palestras` becomes `tipo_evento:Palestra` and `q` is `sobre democracia`. The model is shown the values each facet field holds (the 30 most common per field), and after it answers, the words left in `q` are compared with every value the site holds, in any case, with or without accents, and singular or plural in the request's language. The words must spell a whole value (`lançamentos de livros` for `Lançamento de livro`), and exactly one value of one field must match, so a word two fields hold stays in `q`. So does a value named as the topic of something else ("livros sobre palestras", "books about lectures"), and another value of a field the request already filters. A word that names the value its field already filters leaves `q` without adding a second filter: when the model reads `tipo_evento:Palestra` from "palestras sobre democracia", `q` is `sobre democracia`, not the whole sentence. The filter's `confidence` is `1` when the request spells the value and `0.6` for another form of it, such as the plural.

Relative dates are resolved against today in the site's time zone (**Behavior → Time zone**, or the manifest's `timeZone`; the server's when the site names none), in English, Portuguese and Spanish: "last year", "this month", "last month", "the last 7 days", "since March", "since 2024" ("ano passado", "neste mês", "desde março", ...). "Last year" asked on 2026-10-24 becomes `[2025-01-01 TO 2025-12-31]`. What is still to come resolves too, as an events calendar is asked: "today", "tonight", "tomorrow", "this week", "this weekend", "next week", "next month", "the next 15 days" ("hoje", "esta noite", "amanhã", "esta semana", "este fim de semana", "semana que vem", "mês que vem", "próximos 15 dias", "hoy", "esta noche", "la semana que viene", ...). This week runs Monday to Sunday, including the days already past; this month and this year run to their last day.

A date phrase dates the request even when the model proposes no range: it lands on the site's date facet, the date field that is a facet or carries a custom facet, as long as there is only one (with several, only one can span two fields). On a custom facet with an end field (an event that starts on one date and ends on another), the filter is the overlap the facet's buckets apply: `data_inicio:[* TO <end of the period>]` and `data_fim:[<start of the period> TO *]`, so an exhibition that opened last month and is still on counts as this week's. A range the model puts on the end field instead names the same period and becomes the same pair. A month named after a preposition ("em novembro", "in March", "en marzo") is that month this year, or next year once this year's has ended; "de novembro de 2025" names the year. A month's name alone ("Maio") is read as a name, not a date. A date range the text neither phrases that way nor dates with a year is a guess, so it is left out of `fq` and listed in `dropped` as `UNGROUNDED_DATE`.

| Response field | Meaning |
|---|---|
| `q` | What is left to match as free text: the request without the words each filter was read from. Empty when nothing but stop words is left ("o que tem esta semana" gives `""` beside the week's filters), and the search reads an empty `q` as every document |
| `fq` | `field:value` per value and `field:[start TO end]` per range, the form the search takes |
| `filters[].sourceWords` | The words of the request each value was read from. For a range, the whole span: the bound phrase, the currency and the amount as the request formats it (`under $400`, `até R$ 2.200`, `from 2024`), and one span when both ends are named (`between $100 and $200`). Each span leaves `q` at its own position, so an amount repeated elsewhere in the request stays |
| `filters[].confidence` | `1` when the request spells the value, `0.6` when it was inferred (a synonym, a translation), `0.3` when the engine could not list the field's values to check it |
| `available` | `false` when no LLM is configured: nothing is filtered and `q` is the whole request |

The call spends one LLM completion, so it is gated like the site chat: a site in API-key mode requires its key, and anonymous calls share the chat's rate limit. From the SDKs, call `postNlFilters` ([JavaScript SDK](/docs/javascript-sdk/#low-level-api-functions)).

The site chat, `GET /api/sn/{site}/answer` and the catalog copilot read list-style questions ("quais vagas em São Paulo?") through the same extraction, so their answers are narrowed by the same checked values. A value read from the question narrows the AI index's search, but not the pages the site's own search finds for the question: those still reach the answer when they lack the field. So a topic word that is also a facet value (a "selection process" subject on repository items) does not leave a question about the published notice without its source. The chat and the answer endpoint also read a question that names a period ("o que tem esta semana?", "what is on tonight"). A date range cannot narrow the AI index directly, so the site's search finds the documents in the period (with the question's words, or without them when they find nothing there), and the answer is grounded only in those documents. The answer, and the strict-grounding check of an agent in `STRICT_RAG`, are told today's date in the site's time zone and the period the question resolved to, so "what is on this week" is answered from the events dated in that week instead of being refused. When none of the period's documents is in the AI index, the answer says the site has nothing for it rather than drawing on documents outside the period. To receive those filters in the chat stream, send `"includeFilters": true` in the body of `POST /api/sn/{siteName}/chat/conversation`: a list-style question then streams one `filters` event, carrying the same JSON as above, before the answer. It is off by default, because a client that does not handle the event would show it as answer text.

Filters sent with the chat turn are a scope, such as the `site_key` that one site of a shared SN site sends. The question's own filters are still read, inside that scope. On a field the turn already filters, a value the question names that is one of the turn's values narrows the turn to it: "o que o Blog publica?" with `site_key` `["portal", "blog"]` reads `site_key:blog` only. A value outside the turn's is left out, listed in `dropped` with the reason `OUTSIDE_SCOPE`, and its words stay in `q`. Every other filter the question names, a period included, is added to the scope. The `filters` event lists what was added.

The chat narrows only by values a word of the question names. A value the extraction inferred from meaning alone, with empty `sourceWords`, is left out of the chat's retrieval and listed in `dropped` with the reason `UNGROUNDED_VALUE`. `POST /api/sn/{site}/nl-filters` still returns such values with their `confidence`, for a client to apply as it chooses. A period is searched inside the scope too, so its documents are the scope's own. When nothing matches, the retry without the question's filters keeps the scope.

When the question's own values leave its period empty, the chat reads the period without them. "Que eventos acontecem esta semana na Educacao?" on a site whose location facet holds a value `Educacao` asks about the week, not about that one room. Each value left out is listed in the `filters` event's `dropped` with the reason `EMPTIES_PERIOD`. The period itself is never widened, and the turn's own filters are never left out.

**Asking about one document.** `POST /api/sn/{site}/chat/conversation` and `POST /api/sn/{site}/copilot` both take an optional `documentId`, the indexed id of the document the question is about (the product on the page). That document leads the answer's context and is always among its sources; whatever the question retrieves stays in the context, as alternatives the answer names as such. It is never a filter, and an id the site does not hold is ignored. From the SDKs, pass `documentId` in the chat options, or in the request of `postCopilot`.

**One site of a shared SN site.** When several sites index into one SN site, each document carries a field that names its site (for example `site_key`). `POST /api/sn/{site}/copilot`, `POST /api/sn/{site}/copilot/kit` and `POST /api/sn/{site}/nl-filters` take an optional `filters` body field, field to accepted values (`{"site_key": ["a"]}`, the same shape the chat's `filters` takes). Every read the call makes stays inside it: the documents the copilot cites and the kit stages, a pinned `documentId`, the hybrid reorder, and the values nl-filters checks against. Values of one field are alternatives, and all named fields must match. A call with no `filters` reads the whole site. This narrows what an anonymous browser sees; it is not access control, which is what a [partitioned API key](#partitioned-keys-for-a-shared-site) gives a server. From the SDKs, pass `filters` in the request of `postCopilot` and `postCopilotKit`, or in the options of `postNlFilters`.

---

## GenAI API

:::note[Streaming responses]
Both chat endpoints return **Server-Sent Events (SSE)** streams: content is delivered progressively as the model generates it. Clients should consume the response as an event stream rather than waiting for a single JSON payload.
:::

### RAG chat (SN site)

Sends a question to the GenAI engine of a Semantic Navigation Site. Returns a streaming SSE response grounded in the site's indexed content.

```http
GET http://localhost:2700/api/sn/{siteName}/chat?q={question}
```

**Example:**

```bash
curl "http://localhost:2700/api/sn/Sample/chat?q=What+are+the+main+features?" \
  -H "Key: <YOUR_API_TOKEN>"
```

### AI agent chat

Sends a message to a specific AI Agent. Returns a streaming SSE response.

```http
POST http://localhost:2700/api/v2/llm/agent/{agentId}/chat
```

**Example:**

```bash
curl -X POST "http://localhost:2700/api/v2/llm/agent/my-agent/chat" \
  -H "Key: <YOUR_API_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{ "message": "Summarise the latest quarterly report" }'
```

See [Chat](/docs/chat/) for the full chat interface documentation.

### Deep-dive research

A question whose answer is spread over many documents ("what has the school done on public health?") gets a sectioned overview instead of one paragraph. Viglet Turing plans 3 to 6 sub-questions, searches the site for each, and writes one section per sub-question the documents answer, each claim citing the source it comes from as `[n]`.

```http
POST http://localhost:2700/api/sn/{siteName}/research
```

| Field | Description |
|---|---|
| `question` | The question to research (required) |
| `locale` | The language of the overview; a locale the site has no index for falls back to its default indexed one |
| `filters` | Field to accepted values, e.g. `{"site_key": ["main"]}`. Every search the research makes stays inside them |
| `maxSteps` | How many sub-questions to plan, 3 to 6 (default 5) |

The response is a stream of named Server-Sent Events, in this order:

| Event | Data |
|---|---|
| `plan` | `summary` (the question restated) and `steps` (`index`, `question`, `query`) |
| `step` | One per sub-question once searched: `hits` (`0` when the site has nothing on it), the source numbers it brought, and `widenedBy` (`field=value`) when a thin search was retried inside the facet value its words name |
| `section` | `title`, `text` with `[n]` citations, and `citations` (the numbers the text cites) |
| `uncovered` | `items`: the plan's sub-questions the documents do not answer, in the plan's words, and the heading of a section left citing nothing (in the plan's words when it names one sub-question). A sub-question whose section was written is never listed, even when the model says the sources miss it. Items are reported, never filled from general knowledge, and never a restatement of the question |
| `timeline` | `entries` (`date`, `title`, `url`, `source`), oldest first: the cited documents that carry a date, read from a field named like one (`eventEnd`, `publicationDate`, `dataInicio`). A document's own date, such as an event's start, comes before its publication date, and the modification date is used last. A DATE field is read whatever the engine stores it as, epoch milliseconds on Lucene included. Sent only when at least two cited documents are dated |
| `sources` | `groups`: the cited documents by their `type` (`other` when a document has none), each with the `rank` the sections cite |
| `done` | The number of sections and sources |
| `declined` | `message`: the decline, when the documents answer nothing. It is followed by `error` with the same message |
| `error` | `message`, when the research is refused or fails; it ends the stream |

Every section cites at least one listed document: a section the model wrote without one is dropped and named in `uncovered`, and a citation to a number no source has is removed. When no sub-question finds anything, or no section is left citing a document, the research is declined as the site chat declines a question: a `declined` event carries the words the site's agent declines with (the official link of a topic set under [When the site has no answer](/docs/rag/#when-the-site-has-no-answer), the agent's own refusal text, or the standard sentence in the request's language), and the stream ends with `error` carrying the same message instead of an overview.

The research needs the same as the [answer stream](#rag-chat-sn-site): AI enabled on the site and a default LLM. It is metered as the `sn.research` stage, so it shows in the site's cost summary and counts against the site agent's monthly budget, and it is rate-limited like chat for anonymous callers. A partitioned API key is refused.

A research that finished is kept for a day (`turing.sn.research.cache-ttl` in the [configuration reference](/docs/configuration-reference/#search-cache)). The same question on the same site, locale, filters and `maxSteps` streams the same events again with no LLM call and nothing metered, as long as the site still has AI enabled. A research that was declined or failed is asked again.

```bash
curl -N -X POST "http://localhost:2700/api/sn/Sample/research" \
  -H "Content-Type: application/json" \
  -d '{ "question": "What has the school done on public health?", "locale": "pt_BR" }'
```

From JavaScript, `createResearchController(client, { site })` in `@viglet/turing-sdk` keeps the plan, steps, sections, `uncovered`, the timeline and the grouped sources in an observable store:

```js
const research = createResearchController(client, { site: "Sample", locale: "pt_BR" });
research.subscribe((state) => render(state.sections, state.uncovered, state.sourceGroups));
await research.ask("What has the school done on public health?", { filters: { site_key: ["main"] } });
```

A declined research ends with `status: "declined"` and the decline's words in `state.declined`, not as an error, so a view can show it as the site chat shows a decline. `postResearch` passes the same words to an `onDeclined` handler and in `result.declined`.

A section's `text` cites its sources as `[n]`, where n is a source's `rank`. `citationParts(text, state.sourceGroups)` splits the text into `{ type: "text", text }` and `{ type: "citation", rank, number, source }` parts, so a view can draw each marker as a link to its source. A marker whose number no source carries stays text, and so does a marker the stream has not closed yet (`[3` waits for its `]`).

The `rank` is the number the server gave the source, which follows retrieval, so a text with one source can cite `[3]`. The `number` is the one to show: 1 for the first source the text cites, 2 for the next, and a source cited twice keeps its first number. `citationNumbers(texts, sources)` gives one numbering for several texts, such as a research's sections, and `citationParts` takes it as a third argument. `citedSources(text, sources)` lists the cited sources in that order, each with its `number` and `rank`; with `{ uncited: true }` the sources the text never cites follow, numbered on, so a list of every source has no gaps. Keep `rank` for anything sent back to Viglet Turing. The React SDK exports the same three functions, and its `TuringAnswer` numbers its anchors and source cards this way.

```js
import { citationNumbers, citationParts, citedSources } from "@viglet/turing-sdk";

const texts = state.sections.map((section) => section.text);
const numbers = citationNumbers(texts, state.sourceGroups);
for (const part of citationParts(section.text, state.sourceGroups, numbers)) {
  if (part.type === "citation") appendLink(`[${part.number}]`, part.source.url, part.source.title);
  else appendText(part.text);
}
for (const { number, source } of citedSources(texts, state.sourceGroups)) {
  appendSource(number, source.title, source.url);
}
```

<a id="ai-capabilities"></a>

### AI capabilities of a site

Which AI features a site can use, read from its configuration. No model is called, so a page can ask before it shows an AI block. It needs no login; a site in `API_KEY` mode needs its key, as for search.

```http
GET http://localhost:2700/api/sn/{siteName}/ai/capabilities
```

```json
{
  "site": "Sample",
  "chat":            { "enabled": true,  "reason": "NONE" },
  "answer":          { "enabled": true,  "reason": "NONE" },
  "nlFilters":       { "enabled": true,  "reason": "NONE" },
  "copilot":         { "enabled": true,  "reason": "NONE" },
  "similarByVector": { "enabled": false, "reason": "VECTORLESS" },
  "summaries":       { "enabled": true,  "reason": "NONE" }
}
```

`chat` and `answer` always agree, and carry the same `reason` as `GET /api/sn/{siteName}/chat/enabled` (`NO_GENAI`, `NO_AGENT`, `RAG_DISABLED`, `MISSING_EMBEDDING`, ...). The features that only need a default LLM report `MISSING_DEFAULT_LLM` when none is set.

`similarByVector` is the one answer that looks past configuration: when the site is set up for RAG but its vector store holds none of its content, it reports `NOT_EMBEDDED`. That happens when the content was indexed before generative AI was turned on; **reindex the site** to fix it. Chat stays enabled meanwhile, but it will not find the content. The check lists one stored chunk per locale, never calls a model, and is cached for a minute; a store that cannot list chunks reports the site as ready. From [`@viglet/turing-sdk`](/docs/javascript-sdk/): `fetchAiCapabilities(client, site)`.

### Chat flows, slots and memory

The endpoints a chat front end calls besides the chat stream itself. They are public, like
the chat, and take the conversation id the chat stream returned (`conversationId`, in the
body or as a query parameter). See [chat flow](/docs/chat-flow/) for the flows that fill
slots.

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/sn/{siteName}/chat/slots` | The slots captured in the conversation, as one flat JSON map |
| `POST` | `/api/sn/{siteName}/chat/slots` | Write slot values into the conversation |
| `GET` | `/api/sn/{siteName}/chat/slots/stream` | SSE stream of the full slot map after every slot write |
| `GET` | `/api/sn/{siteName}/chat/slots/stream/delta` | The same stream as one snapshot, then `added`, `updated` and `removed` deltas |
| `GET` | `/api/sn/{siteName}/chat/state` | The active flow, its current node, guardrail method and experiment variant; no LLM call |
| `DELETE` | `/api/sn/{siteName}/chat/conversation-state` | Clear every flow state of the conversation, for a **New chat** button |
| `POST` | `/api/sn/{siteName}/chat/form-submit` | Submit the fields of a `formCapture` form step; each value goes to its slot and the flow moves on |
| `POST` | `/api/sn/{siteName}/chat/resume` | Resume a conversation parked at a `suspend` node, optionally with `slotUpdates` applied first |
| `POST` | `/api/sn/{siteName}/chat/slot-extract` | Upload a document (PDF, DOCX, TXT, RTF, HTML) and let the agent's LLM fill the requested slots from it |
| `POST` | `/api/sn/{siteName}/chat/slot-extract-multi` | The same across several documents at once, for slots that need all of them |
| `POST` | `/api/sn/{siteName}/chat/slot-upload` | Store an image, audio clip or file and write its URL into an `IMAGE`, `AUDIO` or `FILE` slot |
| `POST` | `/api/sn/{siteName}/chat/handoff` | Build a deep link (WhatsApp, email, SMS) that carries the conversation to a person, and set the `handoff_status` slot |
| `GET` | `/api/sn/{siteName}/chat/share/og` | An Open Graph share card built from the query parameters, redirecting people to `dest` |
| `GET` | `/api/sn/{siteName}/chat/intents` | The agent's enabled [intents](/docs/intent/), for quick-prompt chips; empty when there are none |
| `GET` | `/api/sn/{siteName}/chat/proactive/stream` | SSE stream of proactive suggestions, for agents with proactive mode on; empty otherwise |
| `GET` | `/api/sn/{siteName}/chat/workspace/stream` | SSE stream of the conversation's [workspace](/docs/agent-workspace/) files, one event per change |
| `GET` | `/api/sn/{siteName}/user-memory?userId=` | What the assistant remembers about a visitor across conversations |
| `POST` | `/api/sn/{siteName}/user-memory` | Remember a fact: `{ "userId", "key", "value" }` |
| `DELETE` | `/api/sn/{siteName}/user-memory/{id}?userId=` | Forget one fact; without `{id}`, forget everything about the visitor |
| `GET` | `/api/sn/{siteName}/answer/share/{shareId}` | A shared [answer](/docs/answer/) |
| `GET` | `/api/sn/{siteName}/answer/share/{shareId}/og` | The Open Graph card for a shared answer |

---

## Token usage API

Returns token consumption statistics for a given month.

```http
GET http://localhost:2700/api/v2/llm/token-usage?month=YYYY-MM
```

**Example:**

```bash
curl "http://localhost:2700/api/v2/llm/token-usage?month=2025-01" \
  -H "Key: <YOUR_API_TOKEN>"
```

Authentication required. See [Token Usage](/docs/token-usage/) for details.

---

## Search insights API

What visitors searched for, and what they did not find. The endpoints take the site's **id** and the same window, and need authentication (a `Key` header or a session).

```http
GET /api/sn/{siteId}/metrics/failed-searches?from=&to=&period=&rows=&origin=
GET /api/sn/{siteId}/metrics/content-gaps?from=&to=&period=&rows=&origin=
GET /api/sn/{siteId}/metrics/searched-terms?from=&to=&period=&rows=&origin=
```

| Parameter | Meaning |
|---|---|
| `from`, `to` | ISO-8601 instants. `to` defaults to now; without `from` the report covers all time |
| `period` | Shorthand for `from`: `today`, `this-week`, `this-month` or `all-time` |
| `rows` | How many terms, 1 to 50 (default 10) |
| `origin` | Only the searches sent with this [origin](#search), such as `404`. Without it, every search counts |

`failed-searches` lists the queries that returned nothing every time they ran. `content-gaps` lists the queries searched often whose average result count is under 3: what to write next. `searched-terms` lists every query searched in the window, with and without results. With `origin=404` it is the list of broken addresses a site still has to redirect. All three answer `{ from, to, terms: [{ term, searches, avgResults, lastSeen }], metricsEnabled }`, most searched first; terms searched equally often come back most recently searched first, so a new gap is not cut off by older ones. These are the same reports the MCP tools `top_failed_searches` and `content_gaps` read.

Searches are counted together when they differ only by case, spacing or accents (`emergência` and `emergencia` are one term), and each term is shown in the spelling visitors typed most, accents included. Letters are never dropped, so a search in Cyrillic, Greek, Arabic or Japanese is listed as typed. Searches logged by an earlier version keep the grouping key they were logged with, which dropped every letter outside basic Latin.

`metricsEnabled` is `false` when the server does not record searches (`turing.search.metrics.enabled` is off). An empty report then says nothing about the site's traffic, so show the user that metrics are off rather than an empty list.

```bash
curl "http://localhost:2700/api/sn/<SITE_ID>/metrics/failed-searches?period=this-month&rows=20" \
  -H "Key: <YOUR_API_TOKEN>"
```

From [`@viglet/turing-sdk`](/docs/javascript-sdk/): `fetchFailedSearches(client, siteId, { period: "this-month" })` and `fetchContentGaps(...)`, with a client created with an `apiKey`.

<a id="click-through-rates"></a>

### Click-through rates

The clicks your search page reports to `POST /api/sn/{site}/click` are read back here. The window and authentication are the same as above, plus an optional `locale` (`pt_BR` or `pt-BR`) that narrows both the searches and the clicks to one locale.

```http
GET /api/sn/{siteId}/metrics/clicks?from=&to=&period=&locale=&rows=
```

```json
{
  "from": "2026-09-26T00:00:00Z", "to": "2026-10-26T00:00:00Z", "locale": null,
  "searches": 1240, "clicks": 410, "ctr": 0.3306,
  "terms": [
    { "term": "workshop", "searches": 96, "clicks": 41, "ctr": 0.4271, "avgPosition": 1.8, "avgResults": 12.0 }
  ],
  "neverClicked": [
    { "term": "pricing", "searches": 30, "clicks": 0, "ctr": 0.0, "avgPosition": null, "avgResults": 4.5 }
  ],
  "metricsEnabled": true
}
```

`ctr` is clicks per search, so it can pass 1 when visitors open several results. `terms` are the most searched terms first. `neverClicked` lists terms that found results nobody opened: a relevance problem, unlike `failed-searches`, which is a content problem. The console's **Top search terms** page shows the same numbers as a click-through column.

Clicks are recorded only when `turing.search.metrics.enabled` is on (env `TURING_SEARCH_METRICS_ENABLED=true`). When it is off, `POST /click` drops the click and answers `204` with the header `X-Turing-Metrics: disabled`, so a client can tell why nothing is counted. When it is on, the answer is `202`. The reports say the same in their body: `metricsEnabled` on `clicks`, `failed-searches` and `content-gaps`.

From the vanilla SDK: `fetchClickThrough(client, siteId, { period: "this-month", locale: "pt-BR" })`.

<a id="clearing-metrics"></a>

### Clearing a site's metrics

Probes, tests and evaluation runs are logged like any visitor's search, so before a demo they can fill the insights above. Clear them:

```http
DELETE /api/sn/{siteId}/metrics?before=
```

It removes the site's recorded searches and clicks, all of them, or with `before` (an ISO-8601 instant) only those recorded earlier. The answer says how many went: `{ "searches": 412, "clicks": 37 }`. It needs authentication, a key bound to a [partition](#partitioned-keys) is refused, and every clear is logged with the user who made it. It cannot be undone.

In the console, the **Top search terms** page has a **Clear metrics** button beside the period picker, which asks before clearing.

---

## Integration API

The Integration API provides a **reverse-proxy** endpoint that forwards requests to a configured external integration instance (e.g., an AEM connector or Web Crawler). All HTTP methods are supported. The proxy validates the target host and path to prevent SSRF attacks.

### Proxy endpoint

```http
GET|POST|PUT|DELETE  http://localhost:2700/api/v2/integration/{integrationId}/**
```

The `{integrationId}` maps to an Integration Instance configured in Administration. The remainder of the path (`**`) is forwarded to the instance's endpoint URL.

**Example:**

```bash
curl -X POST "http://localhost:2700/api/v2/integration/my-aem-instance/index" \
  -H "Content-Type: application/json" \
  -d '{ "url": "https://example.com/content/page.html" }'
```

This endpoint is **public** (no authentication required).

### Integration instance CRUD (admin)

Manage integration instances. Authentication required.

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/integration` | List all integration instances |
| `GET` | `/api/integration/{id}` | Get an integration instance |
| `POST` | `/api/integration` | Create an integration instance |
| `PUT` | `/api/integration/{id}` | Update an integration instance |
| `DELETE` | `/api/integration/{id}` | Delete an integration instance |
| `GET` | `/api/integration/vendor` | List available integration vendors |

---

## Assets API

Manage files and the RAG Knowledge Base. All endpoints require authentication.

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/asset?prefix=` | List files and folders in a prefix (folder) |
| `POST` | `/api/asset` | Upload one or more files (`multipart/form-data`) |
| `GET` | `/api/asset/download?objectName=` | Download a file (`Content-Disposition: attachment`) |
| `GET` | `/api/asset/preview?objectName=` | Preview a file inline (`Content-Disposition: inline`) |
| `GET` | `/api/asset/metadata?objectName=` | Retrieve file metadata (size, type, date) |
| `POST` | `/api/asset/folder?path=` | Create a new folder |
| `DELETE` | `/api/asset?objectName=` | Delete a file or folder |
| `POST` | `/api/asset/train` | Start batch AI Training |
| `GET` | `/api/asset/train/status` | Poll current training status |
| `GET` | `/api/asset/train/records?objectNames=` | Get training timestamps for specific files |

After upload, an asynchronous event triggers AI indexing for each file. When a file is deleted, its embeddings are automatically removed from the vector store.

For full details, see [Assets](/docs/assets/).

---

## AI agent API

### Agent management

Manage AI Agents. Authentication required.

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/ai-agent` | List all agents (ordered by title) |
| `GET` | `/api/ai-agent/structure` | Get empty structure template for a new agent |
| `GET` | `/api/ai-agent/{id}` | Get a specific agent |
| `POST` | `/api/ai-agent` | Create a new agent |
| `PUT` | `/api/ai-agent/{id}` | Update an existing agent |
| `DELETE` | `/api/ai-agent/{id}` | Delete an agent |

### Agent chat

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/v2/ai-agent/{agentId}/chat` | Stream chat response (SSE). Request body: `{ llmInstanceId, messages[] }` |
| `GET` | `/api/v2/ai-agent/{agentId}/chat/context-info` | Get LLM context window size. Query param: `llmInstanceId` |

### Native tools

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/native-tool` | List all available tool groups with tool names and descriptions |

For full details, see [AI Agents](/docs/ai-agents/).

---

## Administration API

The following endpoints manage SN Sites, fields, and spotlights. All require authentication via the `Key` header. For full details, explore the Swagger UI at `http://localhost:2700/swagger-ui.html`.

### SN site management

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/sn` | List all SN Sites |
| `GET` | `/api/sn/{id}` | Get an SN Site |
| `POST` | `/api/sn` | Create an SN Site |
| `PUT` | `/api/sn/{id}` | Update an SN Site |
| `DELETE` | `/api/sn/{id}` | Delete an SN Site (removes index cores) |
| `GET` | `/api/sn/{id}/monitoring` | Site monitoring status (document count, indexing queue size, import batches still waiting for RAG embedding) |
| `GET` | `/api/sn/{id}/genai/missing` | Per locale, the indexed documents with no RAG chunk ([RAG § Semantic Navigation sites](/docs/rag/#semantic-navigation-sites)) |
| `POST` | `/api/sn/{id}/genai/reembed-missing` | Sends those documents to the embedding queue from the index's own text |
| `GET` | `/api/sn/{id}/export` | Export an SN Site configuration |
| `GET` | `/api/sn/export` | Export all SN Site configurations |

**Example: list sites:**

```bash
curl "http://localhost:2700/api/sn" \
  -H "Key: <YOUR_API_TOKEN>"
```

### Field management

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/sn/{snSiteId}/field` | List fields for a site |
| `GET` | `/api/sn/{snSiteId}/field/{id}` | Get a field |
| `POST` | `/api/sn/{snSiteId}/field` | Create a field |
| `PUT` | `/api/sn/{snSiteId}/field/{id}` | Update a field |
| `DELETE` | `/api/sn/{snSiteId}/field/{id}` | Delete a field |

### Spotlight management

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/sn/{snSiteId}/spotlight` | List spotlights for a site |
| `GET` | `/api/sn/{snSiteId}/spotlight/{id}` | Get a spotlight |
| `POST` | `/api/sn/{snSiteId}/spotlight` | Create a spotlight |
| `PUT` | `/api/sn/{snSiteId}/spotlight/{id}` | Update a spotlight |
| `DELETE` | `/api/sn/{snSiteId}/spotlight/{id}` | Delete a spotlight |

### Intent management

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/intent` | List all intents |
| `GET` | `/api/intent/enabled` | List enabled intents (sorted by display order) |
| `GET` | `/api/intent/{id}` | Get an intent with its actions |
| `POST` | `/api/intent` | Create an intent |
| `PUT` | `/api/intent/{id}` | Update an intent |
| `DELETE` | `/api/intent/{id}` | Delete an intent |

For full details, see [Intent](/docs/intent/).

### Search-index migration

The endpoints behind [`turing migrate`](/docs/cli/). See [migrating from Algolia or Elasticsearch](/docs/migration/).

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/sn/migrate/elasticsearch` | Derive the field manifest from an Elasticsearch index, provision the SN site and import every document; `dryRun` returns the manifest only |
| `POST` | `/api/sn/migrate/algolia` | The same from an Algolia index |
| `POST` | `/api/sn/migrate/compare` | Run a list of queries against the source and the SN site and compare the results |

### Import and export

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/import` | Import SN Site configurations from a ZIP file |
| `POST` | `/api/sn/import` | Import content (JSON job items) |
| `POST` | `/api/sn/import/zip` | Import content from a ZIP with file attachments |

For full details, see [Import & Export](/docs/import-export/).

### Logging

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/logging` | Server logs (paginated, filterable) |
| `GET` | `/api/logging/indexing` | Indexing pipeline logs |
| `GET` | `/api/logging/aem` | AEM connector logs |

For full details, see [Logging](/docs/logging/).

---

## GraphQL API

Viglet Turing exposes a GraphQL endpoint that provides the same Semantic Navigation search capabilities as the REST API using GraphQL queries. The endpoint is **public** (no authentication required).

```http
POST http://localhost:2700/graphql
```

| Query | Description |
|---|---|
| `siteNames` | Returns all configured SN Site names as a string array |
| `siteSearch(siteName, searchParams, locale)` | Performs a search against an SN Site |

An interactive GraphQL IDE is available at `/graphiql` with schema introspection, auto-completion, and query validation.

**Example:**

```bash
curl -X POST "http://localhost:2700/graphql" \
  -H "Content-Type: application/json" \
  -d '{
    "query": "query { siteSearch(siteName: SAMPLE, searchParams: { q: \"enterprise search\", rows: 10 }, locale: \"en_US\") { queryContext { count } results { document { fields { title url } } } } }"
  }'
```

For the full schema reference, query examples, dynamic fields, filter operators, and response types, see **[GraphQL API](/docs/graphql/)**.

---

## OCR API

Extracts text from documents via OCR. Two endpoints are available, one for file uploads and one for URLs. Both are **public** (no authentication required).

### Extract text from a file

```http
POST http://localhost:2700/api/ocr/file
```

Accepts a `multipart/form-data` request with a `file` parameter.

**Example:**

```bash
curl -X POST "http://localhost:2700/api/ocr/file" \
  -F "file=@/path/to/document.pdf"
```

### Extract text from a URL

```http
POST http://localhost:2700/api/ocr/url
```

Accepts a JSON body with a `url` field pointing to a remote document.

**Example:**

```bash
curl -X POST "http://localhost:2700/api/ocr/url" \
  -H "Content-Type: application/json" \
  -d '{ "url": "https://example.com/report.pdf" }'
```

Both endpoints return a JSON object containing the extracted text and file metadata.

---

## Related pages

| Page | Description |
|---|---|
| [Authentication](/docs/security-authentication/) | How to create and use API Tokens |
| [Semantic Navigation](/docs/semantic-navigation/) | SN Site configuration and the search response structure |
| [Chat](/docs/chat/) | Front-end chat interface and GenAI API |
| [AI Agents](/docs/ai-agents/) | Agent composition, tool selection, and MCP Servers |
| [Assets](/docs/assets/) | File management and RAG Knowledge Base |
| [Intent](/docs/intent/) | Chat prompt suggestions API |
| [Import & Export](/docs/import-export/) | Site configuration and content import |
| [Logging](/docs/logging/) | Application and indexing log API |
| [Token Usage](/docs/token-usage/) | Token consumption reporting |

---


