---
title: "Viglet Turing on WordPress"
description: "Each Viglet Turing feature on a WordPress site: which plugin block shows it and whether it needs a language model."
---

The [Viglet Turing Search plugin](/docs/integrations/wordpress/) brings Viglet Turing's search and generative
features to a WordPress site as blocks. This page lists each feature, the block that shows it,
and whether it needs a language model in Viglet Turing. **Health → AI features** in wp-admin checks the
generative ones against your Viglet Turing and names, for each, the block a visitor meets it in.

## The features

| Feature | Where a visitor meets it | Needs a language model |
|---|---|---|
| Search as you type | **Viglet Turing search** block; the instant search (Ctrl+K and the theme's search box) | No |
| Filters from the catalog | **Viglet Turing search** block: the facets your field mapping declares | No |
| Popular searches | **Viglet Turing search** block, with "Show popular searches" on | No |
| [People, organisations and places](/docs/integrations/wordpress/indexing/#fields-and-facets) | **Viglet Turing search** block: facets of the names each post holds, with "Find people, organisations and places in posts" on | Yes |
| An answer with its sources | **Viglet Turing search** block, with "Answer questions from this site's content" on | Yes |
| Filters a sentence names | **Viglet Turing search** block, with "Suggest the filters a sentence names" on | Yes |
| Related content | **Related content** block, or after the content of chosen post types | No |
| Ask the catalog | **Ask the catalog** block: answers with the items it cites; on WooCommerce, with price and Add to cart | Yes |
| Site assistant | **Site assistant** block, or a button in the corner of every page | Yes (Viglet Turing's chat) |
| Compare products | **Compare products** block on WooCommerce: the table; its summary needs a language model | For the summary |

A block whose feature needs a language model stays hidden while Viglet Turing reports that feature
off, so a page can hold it before Viglet Turing is set up.

## Search as you type

![Search as you type, with its note from the tour](/docs/img/screenshots/wordpress-tour-search.png)

Suggestions come from what the index holds, a misspelling is offered its correction, and
synonyms set in Viglet Turing apply to every search. The search box is the **Viglet Turing search** block's,
or the instant search's.

## Filters from the catalog

![Filters from the catalog, with its note from the tour](/docs/img/screenshots/wordpress-tour-filters.png)

The fields you mark as facets on the **Fields** screen are sent to Viglet Turing with each post, and
the block shows them beside the results with a count for the current search. On WooCommerce,
category, price and attributes are facets too.

Each filter is named as its applied-filter chip names it: the label you gave it on the
**Fields** screen, and the content type filter is **Type** in the site's language, each value
by its post type's name ("Post", "PDF") rather than its key. In the block's settings, under
**Show filters (facets)**:

- **Filters first, in this order** takes field names (`type`, `author`, a mapped facet such as
  `event_type`). Those filters come first, in that order, and the others follow in Viglet
  Turing's order.
- **Hide a filter with a single value** leaves out a filter whose results all share one value,
  since it cannot narrow them. A filter the visitor has already chosen still shows.

## Ask the catalog

![Ask the catalog, with its note from the tour](/docs/img/screenshots/wordpress-tour-copilot.png)

A visitor describes what they need in a sentence. Viglet Turing's catalog copilot answers from the
site's content and lists the items it cites. On a WooCommerce shop each cited product shows the
shop's price, and **Add to cart** puts it in the cart; the copilot never adds anything by itself.

## Site assistant

![The Site assistant, with its note from the tour](/docs/img/screenshots/wordpress-tour-assistant.png)

A button opens a chat over the site's content. Answers stream in, labelled as generated, with the
sources they used as links and a **Was this helpful?** that reaches Viglet Turing. The conversation
lasts across the pages of the visitor's tab, so a cited page can be opened without losing it;
**New conversation** starts again. The only action the assistant may take on the page is
opening another page of the same site, or of a site it [also searches](/docs/integrations/wordpress/indexing/#searching-other-sites-too)
whose address the setting gives.

A link the answer writes opens as a link, whether the model wrote it as a Markdown link or as
a plain web address: when the agent declines a question with an
[official link for its topic](/docs/rag/#when-the-site-has-no-answer), the visitor clicks
through to that page. A period or comma right after a plain address is not part of it. Only
`http` and `https` addresses become links; any other stays text.

Place the **Site assistant** block where you want it, or turn on **Settings → Search →
Generative AI → Site assistant on every page** for a button in the corner of every page.
To keep the button only on some pages, such as the ones with their own suggested questions,
return `false` from the `viglet_turing_assistant_launcher` filter on the others (see the
[filters reference](/docs/integrations/wordpress/reference/#filters)).

To keep one conversation on the site, set **The button opens** to **The search page in AI
mode**: the corner button then leads to the [search page's AI mode](/docs/integrations/wordpress/search/)
instead of opening the chat over the page. AI mode offers the first questions the assistant
would have offered on the page the visitor came from. This needs a search page whose Turing
search block has **AI mode** on; without one, the button opens the chat. The search
page itself shows no button. Like the chat, the button shows only while generative AI is on
for the site in Turing.

The first questions are the block's **Suggested questions**, else the week's popular searches. To ask
different ones per page, return them from the `viglet_turing_assistant_suggestions`
[filter](/docs/integrations/wordpress/reference/#filters), which gets the page and serves the
chat and AI mode alike.

The note under the heading says the answers are generated by AI from this site's content. To
word it for your site (for example, naming what the answers cite), fill the block's **AI
notice**, or return your text from the `viglet_turing_assistant_disclaimer`
[filter](/docs/integrations/wordpress/reference/#filters), which also reaches the corner button
and the search page's AI mode, so the note is written once for all three. Its second argument
says where the note shows, `panel` or `ai_mode`, if you want to word them apart. Left empty,
the plugin's note stays.

## See them together

The plugin's Docker stack has a demo storefront, Tarnfell, with a **Showcase** page holding the
search, the catalog copilot and the Site assistant. **How it works** in its footer (`?tour=1`)
numbers each Viglet Turing feature on the page and opens a note on it:

```bat
run-docker.cmd demo     :: the demo on http://localhost:38082, the showcase at /showcase/
```

`npm run e2e:tour` in the plugin's `wordpress/` folder walks that page and records a video and
the screenshots on this page. See [Try it locally](/docs/integrations/wordpress/#try-it-locally).
