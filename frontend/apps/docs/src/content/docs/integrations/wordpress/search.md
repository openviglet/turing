---
title: "Search on a WordPress site"
description: "Serve a WordPress site's search from Viglet Turing: the theme's search page, the instant search, the search and Ask this site blocks, and the SDK."
---

This page is for the administrator or theme developer deciding how visitors search a
WordPress site through the Viglet Turing Search plugin: the theme's own search page, the
instant search, the plugin's blocks, and the SDK for a search of your own. Which features
need a language model is listed in [Viglet Turing on WordPress](/docs/integrations/wordpress/features/).

## The theme's search page

**Replace WordPress search with Viglet Turing** (Settings → Search) is off on a fresh install.
With it on, the results page is the **theme's own**: Viglet Turing answers WordPress's main search
query and the theme's search template renders the results, so a block theme keeps its
header, footer and styles. Only this site key's documents come back. If Viglet Turing does not
answer, WordPress searches its own database. The plugin's older results page (with
facets, for classic themes) remains available as **Results page → The plugin's results
page**.

### When Viglet Turing is down

A page a visitor is waiting on (the theme's search, the search
block's first page, Related, popular searches, the plugin's results page) waits at most
three seconds for Viglet Turing. When it gets no answer at all, it renders without it and marks
Viglet Turing down for a minute, so the pages after it do not wait: the theme's search falls back
to WordPress's own at once, and Related shows nothing. An HTTP error from Viglet Turing does not
set the mark. Admin screens, Index All and the queue keep their longer waits. The
`viglet_turing_render_timeout` filter changes the three seconds.

## The instant search

With **Instant search from anywhere** on, Ctrl+K (⌘K on a Mac) and the theme's own search
box open a search that answers as the visitor types, and Enter takes the query to the full
search page. **Instant search layout** picks how it looks:

- **A list of titles**: the first six results, each with its type, its site when it is another site's, and its date.
- **Immersive**: up to twelve results grouped by type ("Posts", "Pages", "PDF files"), each
  with its image, date and first card field, and a **See all** per type that opens the
  results page filtered to that type. Before anything is typed it lists this browser's
  recent searches and the site's popular ones. On a desktop the highlighted result shows
  beside the list, with its image, snippet and card fields. Ctrl+Enter (⌘+Enter) opens the
  full results page whatever is highlighted. On a phone it fills the screen.

  **Explore links** adds a row of the site's own links to that empty state, below the
  recent and popular searches, and Tab reaches them. Write one `Label | URL` per line, at
  most eight, for example `Events | /events/`. The URL must be a full `http://` or
  `https://` address or a path on this site that starts with `/`. A line with any other URL,
  or with no label, is dropped when the settings are saved. The row hides once the visitor
  types.

  With **Answer questions on top of the immersive layout** on, a question that rests for a
  moment gets Viglet Turing's answer above the results. Each answer is an LLM call, so it is off
  by default, and it needs the site's answers working in Viglet Turing (Health shows whether they
  are).

The instant search takes its background and text colours from the theme's `base` and
`contrast` colours. Its supporting text (the keyboard hint, the result count and each
result's type and date) is a solid grey mixed three quarters of the way from the background to
the text, so it keeps its contrast with a theme's own colours. A theme can set another in
`--viglet-turing-overlay-muted` on `.viglet-turing-overlay`.

A query of three words or more, or one that reads as a question, often finds nothing as
typed, because Viglet Turing requires every word. The instant search then searches again for any
of its words and puts the best matches first, in both layouts, as the search block does.

## The Viglet Turing search block

![The Viglet Turing search block](/docs/img/screenshots/wordpress-search-block.png)

The **Viglet Turing search** block is a complete search UI for any page. It has a box with
suggestions, "did you mean", the mapped facets, results and pages. It is built with the
Interactivity API on Viglet Turing's JS SDK and takes its colours and type from the theme. It
reads `?q=` (or `?s=`), so a page holding it can serve as the site's search page.

With **AI mode** on, an **AI mode** tab shows beside **All** once Viglet Turing reports chat on
for the site. It turns the page into a conversation over the same query, asked in the words the
visitor typed: when the box read filters out of the sentence (see below), AI mode still asks the
whole sentence, so a question such as "talks in December" keeps its period. Each answer comes with the
sources it cites beside it (below it on a phone), suggested follow-ups as buttons, and a box for
the next question. When a question names filters Viglet Turing can read ("events in Recife next
week"), they show as chips under it, with a **See these results** link to the results page
with those filters applied. Removing a chip asks the question again without that filter.
This needs Viglet Turing 2026.3.8 or later, which reads a question's filters inside the
site's scope. The address carries `mode=ai` and a token for the conversation, which this
browser tab keeps, so reloading and Back find it again. Opened in another tab, the link asks
the query again, since Viglet Turing keeps no transcript of an anonymous visitor. A new search
in the box starts a new conversation, and so does **New conversation**, shown once there is an
answer: it empties the thread, takes the question out of the address, and starts over on
Viglet Turing's side too, as the Site assistant's button of the same name does. With **Keep a
history** on as well, each conversation is saved after every answer to a **History** list in
AI mode, newest first, up to 30 (the `viglet_turing_ai_history` filter turns it on or off and
sets the number). Opening one brings its turns back to go on from; each can be deleted, and
**Clear history** deletes them all. The list lives in the visitor's browser only, in
`localStorage`, never on the server, so it stays on that device; say so in the site's privacy
text. A block with **Always filter by** answers only from what
it scopes to. In a block built from its parts, the tab sits under the search box and the
filters, results and pages parts step aside while AI mode shows. The search box steps aside
too, since AI mode asks in its own field, and **All** brings it back with the query; turn
off **Hide the search box in AI mode** (`aiModeHidesBox`) to keep it. With chat off, there is no
tab, and an AI mode link shows the results. Each answer is an LLM call. When the site's search
page has AI mode on, the **Site assistant** offers **Continue in AI mode**: it opens that page
in AI mode with the conversation so far, where each answer has room for its sources.
Opened with no question (`mode=ai` and no query), AI mode asks for one: no AI notice until
there is an answer, the box labelled **Ask a question**, and the Site assistant's first
questions as buttons.

**The question field.** In AI mode the field for the next question stays at the foot of the
screen while the conversation scrolls above it, as in a chat app: one row, with **Send** as an
icon at the end of the field, and the AI note and **New conversation** on a small line above
it. Each new question scrolls its turn to the top, so the answer has the room in between. A
site with floating buttons at the bottom of the screen (an accessibility widget, a chat
bubble) sets `--viglet-turing-ai-composer-offset` on `.viglet-turing-search` (for example
`4.5rem`) to keep them clear of the field; `--viglet-turing-ai-composer-background` sets its
background, the theme's base colour by default. Inside a theme wrapper with
`overflow: hidden`, where a sticky element cannot stick, the field is pinned over the block's
column instead.

**Clearing the search.** The box's clear button empties the whole search, not only the box:
the results, the filters, the sort and the page come off the screen and out of the address,
and a screen reader hears "Search cleared." In AI mode it also starts a new conversation and
stays in AI mode. A theme's own control can do the same by dispatching
`viglet-turing:reset` on `window`; with `detail.block` set to a block's input id, only that
block clears. Each time a block enters or leaves AI mode it dispatches `viglet-turing:mode`
on `window`, with `detail.mode` (`ai` or `all`) and `detail.block`, so a theme can hide its
own chrome while AI mode shows.

**Citation numbers.** In the block's answer, in AI mode, in a research and in the **Site
assistant**, each `[n]` in the text is a link to its source, and the citations are numbered 1, 2, 3 in the order the text
first cites them, the same numbers as the source list beside it. An answer that uses a single
source cites it as [1], whatever its place in Viglet Turing's retrieval. This needs the JS SDK
of Viglet Turing 2026.3.8 or later, which the plugin ships with.

**How the answer looks.** The block's answer and a research are drawn as AI mode draws its
answers: each source a card with its title and its site's host, beside the answer on a wide
screen and below it on a phone, a research's sources in as many columns as fit, and **Was
this helpful?** on a line of its own with its answers as small buttons. A research's timeline
writes its dates the way the page's language writes the results' dates. While an answer is
on its way, its place shimmers in the theme's primary colour until the first words arrive. A
research runs a bar along its top, says **Planning the research…** until its steps arrive,
and its steps not yet read pulse. A browser set to reduce motion shows these without moving.

**Go deeper.** When the block shows an answer, the answer ends with **Go deeper**. It runs a
[deep-dive research](/docs/rest-api/#deep-dive-research) on the same question, inside the
sites the block searches, and opens it under the answer. The steps show first, each crossed
out when the site has nothing on it. Then come the sections, where each `[n]` is a link to
source n, named by its title for screen readers, then the numbered sources, a timeline when
at least two sources carry a date, and what the sources don't cover. A click on a `[n]`
reaches Viglet Turing as a citation click, as one on an answer's source does. A
question the site's content does not answer shows the site agent's decline instead. A
finished research ends with **Was this helpful?**, whose vote reaches Viglet Turing with the
answers' votes, under an id of its own. The research runs only when the visitor clicks, since
each one is several LLM calls, and Viglet Turing keeps a finished one for a day, so opening it
again costs nothing. Its address carries `research=` with the question, so it can be shared,
and Back closes it. Search engines are told not to index that address. When the site's search
page has a block showing an answer, the immersive instant search's answer and the **Site
assistant** offer **Go deeper** too: it opens that page with the research of the question.
This needs Viglet Turing 2026.3.8 or later, which sends the decline.

**One work from several sources.** On a site that [folds results by
key](/docs/semantic-navigation/#fold-results-by-key), a result that stands for a work indexed
by several sources shows **Also on** under its card, with a link to each other copy, named by
its site's label, else its source, else its host. The instant search adds the same "Also on"
to the result's line. A result with no other copy shows nothing.

**The snippet shows why a result matched.** A card's snippet is the result's description. When
the words were found elsewhere, such as in a post's body or a scanned document's pages, the
card shows that passage instead, with the words marked, cut around them if it is long. The
instant search's preview does the same. A theme names the fields to try first with the
`viglet_turing_search_snippet_field` filter, and sets a passage's page or section label apart
with `viglet_turing_search_snippet_label`, so a hit on page 3 reads "p. 3 · …" (see the
[reference](/docs/integrations/wordpress/reference/)). Page labels need Viglet Turing 2026.3.8
or later, which returns the page that matched whole.

**Placeholder** sets the box's hint, and **Button text** the words on its button. The button
says "Search" by default, as a verb, so it reads "Buscar" in Portuguese.

**Always filter by** scopes a block to one section of the site: a box on the events page
set to `type:event` searches only events, and one set to a mapped facet's value
(`publisher:sociology`) only what carries it. Each filter is `field:value`. Every search
the block makes stays inside them, the first page drawn on the server included, and so do
the terms it suggests as the visitor types: a box set to `type:event` never offers a word
only posts hold. Scoped suggestions need a Viglet Turing that answers a filtered autocomplete with
terms (2026.3.9 or later); an earlier one answers it with document titles. Visitors
never see them as a filter they can remove. Under the box a line names the scope ("In
Events") with a **Search the whole site** link to the site's search page, keeping the query.
A scoped block with only a search box takes its scope to the search page, where the same
line shows. Its form names that page and carries the scope, so it does this before its
script loads and with JavaScript off. A scoped block shows no popular searches, since they may find nothing inside it.

The scope line names each filter the way a visitor reads it: a post type by its name, a
range by its bounds, a date in the site's date format, and a range of whole years as the
years. `publication_date:[1950-01-01T00:00:00Z TO 1959-12-31T23:59:59Z]` reads "In
1950–1959". A theme words it its own way with the `viglet_turing_search_scope_label` filter
(see the [reference](/docs/integrations/wordpress/reference/)).

**List everything before a search** makes the block show every document of its scope while
nothing is typed: a page that lists one section or one period, with the box empty and its
hint showing. Typing searches as usual, and clearing the box brings the full list back.
A theme gets the same by returning `*` from `viglet_turing_search_initial_query`.

With **Suggest the filters a sentence names** on, a search that reads as a sentence ("posts
about php from last year") also asks Viglet Turing's natural-language filters which filters it
names. The ones Viglet Turing checked against the site, on a mapped facet or on the post type or
publication date, show as chips under the box; a click applies one and takes the words it
was read from out of the query. Nothing is applied without a click. Each sentence is an LLM
call, and with no language model in Viglet Turing nothing is offered.

With **Apply them instead of suggesting** on as well, the filters are applied straight away
and a line under the box says what was read: "Understood: Color: Red, Price: ≤ 200", with
**Undo** to put the search back as it was typed. When the filters read find nothing, the
block searches again without them and says so: "Nothing found with Event type: Exhibition:
showing results without it", with **Apply them anyway**. A period or a price read from the
sentence stays applied, and the sentence counts once in the search log. On a WooCommerce shop a price the sentence
names ("under $400", "até R$ 400", "entre 100 e 300 reais", "over $50") is read by the block
itself and filters the shop's price field, so it works even with no language model in
Viglet Turing. Only an amount marked as money counts: "under 2 kg" is left alone. A size works
the same way ("size M", "tamanho 42") on a facet whose field or name says size, and only
when that value is one the site's products have: "size XXXL" sets nothing.

A period is read the same way, on a date field that has a period facet (an agenda's first):
"em novembro", "in March 2027", "next week", "semana que vem", "amanhã", "this month". A
month with no year is the next one to come on an agenda and the last one gone on past dates.
"May" and "March" need "in", "em" or a year beside them, since both are also verbs. So
"debates em novembro" on an agenda filters the event dates to November with no language
model, and searches "debates".

A site with its own search blocks turns the block off:

```php
add_filter( 'viglet_turing_register_blocks', '__return_false' );
```

## The **Ask this site** block

The **Ask this site** block is a conversation with Viglet Turing's copilot. It speaks as the site
does: on a WooCommerce shop it is headed **Ask the catalog** and offers a kit of products;
anywhere else it is headed **Ask this site**, names no catalog, and offers a plan only when
switched on. A visitor
asks in plain words, and the answer comes from this site's content and cites the items it
used. On a WooCommerce shop each cited product shows the shop's price and an **Add to cart**
button; the copilot never puts anything in the cart by itself. The block appears only when
Viglet Turing has a language model for the copilot.

On a product's page (or any indexed post's), the box reads **Ask about** and the product's
name, and the question goes to Viglet Turing with that product's document: Viglet Turing answers about it
first and always cites it, with other products only as alternatives. The Site assistant does
the same: a question asked in it on a product's page is about that product, and one asked
after moving to another page is about that page. This needs Viglet Turing 2026.3.8 or later, which takes the document; an earlier one
answers from the whole catalog.

**From the search answer to the assistant and back.** When the page also has the Site
assistant (its block, or its launcher on every page), the Viglet Turing search block's answer ends
with **Ask a follow-up in the assistant**. It opens the assistant with the search and its
answer, sources included, as the conversation's first exchange, so "and on Saturdays?" is
read as a follow-up instead of starting over. The other way, an assistant answer that cites
more than three posts ends with **See every result for this question**, which opens the
site's results page for that question, filtered to the posts' type when they all share one
(all products, say). The type comes from Viglet Turing with each source (2026.3.9 or later, for a site that
indexes a `type` field); without it the page opens unfiltered.

**Guided conversations.** A [chat flow](/docs/chat-flow/) built for the SN site's chat runs
in the Site assistant as it does in Viglet Turing: the choices a step offers show as buttons (typing
an answer still works), and a form step shows its fields as a labelled form, sent only when
the visitor submits it; the browser checks required fields and email, phone, number and date
fields first. **New conversation** also clears the flow's place on Viglet Turing, so the next
question starts it from the beginning.

**Build my kit.** With **Offer Build my kit** on (the default, in the block's settings), the
block has a second mode, **Plan a kit**. The visitor describes a plan ("two days crossing the
mountains in July, first time") and Viglet Turing answers with the needs the plan implies, each
with the products it found for it and a one-line reason drawn from the product's own
attributes:

- Prices come from WooCommerce, and so does stock: a product the shop cannot sell is marked
  **Out of stock** and left out of the cart, whatever the index says.
- A need the catalog has nothing for is named ("Nothing in the catalog yet for: shelter")
  rather than filled with something unrelated.
- Journal posts that cover the plan are listed as **Guides for this plan**.
- A need's products are alternatives: the first one the shop can sell starts ticked, and the
  visitor can tick another or untick it. **Add N products to the cart** puts the ticked ones
  in the cart at once, and the confirmation shows the cart's total as WooCommerce computes it.

The kit needs a Viglet Turing that has the kit call (`POST /api/sn/{site}/copilot/kit`), which
2026.3.6 does not, and the **Stock** field mapped, which a WooCommerce site has by default.

**A plan on a site that is not a shop.** Turn on **Offer a plan** in the block's settings
and say, under **What the plan uses**, what it works with:

| Setting | What it takes | Blank means |
|---|---|---|
| Types it proposes | Indexed types, comma-separated, e.g. `course, event` | Products on a shop; any type elsewhere |
| Types it cites as guides | Indexed types, e.g. `page` | Posts on a shop; none elsewhere |
| Availability field | An indexed field saying whether an item can be taken, e.g. `seats_left` | `stock_status` on a shop; none elsewhere |

The mode is then **Make a plan** and its button **Build my plan**. A school that stages
`event` gets the events a plan needs, grouped by need, as links; there is no cart, and an
item Viglet Turing marks unavailable reads **Unavailable**.

## Building your own search on the SDK

The plugin registers [`@viglet/turing-sdk`](https://www.npmjs.com/package/@viglet/turing-sdk)
as WordPress script modules, so a theme imports it instead of bundling a copy:

- `@viglet/turing-sdk`: the SDK as published;
- `viglet-turing/search`: the SDK already configured for this site, with searches filtered
  to its site key.

```js
// A theme module registered with 'viglet-turing/search' as a dependency.
import { createSiteSearch, createSiteAutoComplete, config } from 'viglet-turing/search';

const search = createSiteSearch();      // search-only; { controller: { chat: true } } adds answers
search.subscribe( ( state ) => render( state ) );
await search.searchQuery( 'workshop' );
```

The configuration it reads is public and holds no key: Viglet Turing's public URL, the SN site,
the locale, the site key and the mapped facets. PHP reads it with
`viglet_turing_public_config()`, and anything else with
`GET /wp-json/viglet-turing/v1/public-config`.

:::caution[CORS]
Browser search calls Viglet Turing directly, so Viglet Turing must allow the WordPress site's origin:
add it to Viglet Turing's allowed origins (`TURING_ALLOWEDORIGINS` in a container). When browsers
reach Viglet Turing at another address than the server does, set `VIGLET_TURING_PUBLIC_URL`.
:::

## Related pages

| Page | What it covers |
|---|---|
| [What the plugin indexes](/docs/integrations/wordpress/indexing/) | The facets and card fields these blocks show |
| [Viglet Turing on WordPress](/docs/integrations/wordpress/features/) | Each feature and the block that shows it |
| [JavaScript SDK](/docs/javascript-sdk/) | The SDK the blocks are built on |
| [Chat flow](/docs/chat-flow/) | Guided conversations in the Site assistant |
