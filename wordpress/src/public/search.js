/**
 * `viglet-turing/search`: the Turing JS SDK, configured for this WordPress site.
 *
 * A theme's own search blocks import this module instead of vendoring the SDK:
 *
 *     import { createSiteSearch } from 'viglet-turing/search';
 *     const search = createSiteSearch();
 *     search.subscribe( ( state ) => render( state.documents ) );
 *     await search.searchQuery( 'workshop' );
 *
 * The configuration comes from viglet_turing_public_config() (Turing's public URL, the SN
 * site, the locale and this site's key); it never holds the API key. Searches are filtered
 * to this site's key, so a SN site shared with other sites returns only this one's posts.
 */
import {
	TURING_ANALYTICS_EVENTS,
	citedSources,
	createAutoComplete,
	createSearchController,
	createTuringAnalytics,
	createTuringClient,
	googleAnalyticsSink,
	postClick,
	// The browser resolves it: PHP registers `@viglet/turing-sdk` as a script module built from
	// frontend/packages/sdk (bin/copy-sdk.mjs), so there is no npm package to resolve here.
	// eslint-disable-next-line import/no-unresolved
} from '@viglet/turing-sdk';
import { getConfig, store } from '@wordpress/interactivity';

// eslint-disable-next-line import/no-unresolved
export * from '@viglet/turing-sdk';

/** viglet_turing_public_config(): { url, site, locale, siteKey, home, aiPaused, facets, analytics }. */
export const config = getConfig( 'viglet-turing' );

/** The filter that keeps a search to this site's documents. */
export const siteFilter = `site_key:${ config.siteKey }`;

/** The field every document's site key is in. */
export const siteField = siteFilter.split( ':' )[ 0 ];

/**
 * The other sites of a shared SN site this one also searches (D303, "Also search these
 * sites"): each one's key, label and address. Empty for a site that searches itself alone.
 */
export const siblingSites = Object.freeze( config.sites || [] );

/** The site keys a search reads: this site's own first, then its siblings'. */
export const scopeKeys = Object.freeze( [
	config.siteKey,
	...siblingSites.map( ( site ) => site.key ),
] );

/**
 * Every filter that keeps a search to the documents this site searches (D303). The one seam
 * every read path takes: this site's key and the sibling keys it also searches. Their values
 * are alternatives, which the client says to Turing (`fqi.op=OR`, see createClient).
 */
export const scopeFilters = Object.freeze(
	scopeKeys.map( ( key ) => `${ siteField }:${ key }` )
);

/**
 * Whether a filter query is the site's scope rather than a filter the visitor chose.
 *
 * @param {string} fq A filter query, `<field>:<value>`.
 */
export const isScopeFilter = ( fq ) => scopeFilters.includes( fq );

/**
 * The sites a request's filters narrow it to (D303): the scope's keys its `site_key` filters
 * name, when they are fewer than the whole scope; empty when the search reads every site.
 *
 * @param {string[]} fq A request's filter queries.
 * @return {string[]} The site keys picked, in scope order.
 */
export function siteSelection( fq ) {
	const named = new Set(
		( fq || [] )
			.filter( ( f ) => f.startsWith( `${ siteField }:` ) )
			.map( ( f ) => f.slice( siteField.length + 1 ) )
	);
	const picked = scopeKeys.filter( ( key ) => named.has( key ) );
	return picked.length < scopeKeys.length ? picked : [];
}

/**
 * A request's filters kept inside the scope (D303): its `site_key` filters that name keys in
 * scope narrow it to those, any other `site_key` is dropped (a filter in the URL cannot widen
 * the search), and with none left the whole scope applies. The rest is kept as it is.
 *
 * @param {string[]} fq A request's filter queries.
 * @return {string[]} The filters to send.
 */
export function scoped( fq ) {
	const rest = ( fq || [] ).filter(
		( f ) => ! f.startsWith( `${ siteField }:` )
	);
	const picked = siteSelection( fq );
	return [
		...( picked.length
			? picked.map( ( key ) => `${ siteField }:${ key }` )
			: scopeFilters ),
		...rest,
	];
}

/**
 * The label a site key goes by on a card and in the site facet (D303): a sibling's label,
 * this site's name for its own key, and empty for any other key.
 *
 * @param {string} key A site key.
 * @return {string} The label.
 */
export function siteLabel( key ) {
	if ( key === config.siteKey ) {
		return config.siteLabel || key;
	}
	return siblingSites.find( ( site ) => site.key === key )?.label || '';
}

/**
 * The label of the sibling site a document comes from, by its id (`<site key>:…`): what a
 * result card shows as its origin (D303). Empty for this site's own documents.
 *
 * @param {string} documentId Turing's id of the document.
 * @return {string} The label, or empty.
 */
export function originOf( documentId ) {
	const id = String( documentId || '' );
	return (
		siblingSites.find( ( site ) => id.startsWith( `${ site.key }:` ) )
			?.label || ''
	);
}

/**
 * The other copies of one work a result stands for (Turing T1479): the members of its
 * `duplicateCluster` other than itself, each with its link and the site it is on. A site
 * that folds by key puts the copies there, as T390's duplicate clustering does; a result
 * with no duplicate gives none.
 *
 * The label is the site the copy's id names (`<site key>:…`), else its `source`, else its
 * host.
 *
 * @param {Object|undefined} cluster The result's `duplicateCluster`.
 * @param {string}           ownId   The result's own document id.
 * @return {Array<{key: string, url: string, label: string}>} The copies, in cluster order.
 */
export function alsoIn( cluster, ownId ) {
	if ( ! cluster?.duplicate || ! Array.isArray( cluster.members ) ) {
		return [];
	}
	const own = String( ownId ?? '' );
	return cluster.members
		.filter( ( member ) => member?.url && String( member.id ) !== own )
		.map( ( member ) => {
			const id = String( member.id ?? '' );
			const key = id.includes( ':' )
				? id.slice( 0, id.indexOf( ':' ) )
				: '';
			return {
				key: id || member.url,
				url: siteUrl( member.url, id ),
				label:
					siteLabel( key ) ||
					String( member.source ?? '' ) ||
					hostOf( member.url ) ||
					member.url,
			};
		} );
}

/**
 * The parameter a search sent to a results page on another site carries: the key of the site
 * it was typed on (Turing T1410), so that page ranks this site's documents first among equals.
 */
export const fromParam = 'from';

/**
 * A results page's address with this site's key as `from`, when that page is on another
 * site (D304); an address on this site is returned as it is.
 *
 * @param {URL} url The results page's address, with its query.
 * @return {URL} The same URL, marked with where the search started.
 */
export function withOrigin( url ) {
	if ( url.host !== window.location.host && config.siteKey ) {
		url.searchParams.set( fromParam, config.siteKey );
	}
	return url;
}

/**
 * What a search on this page prefers (Turing T1410): the documents of the sibling site the
 * visitor came from, named by `from`. A preference only orders equals and never filters; a
 * key outside the scope, or this site's own, asks for nothing.
 *
 * @param {string|null} from The `from` the address carries.
 * @return {string[]} The `prefer` to send, at most one.
 */
export function preferenceFrom( from ) {
	const key = String( from || '' );
	return key !== config.siteKey &&
		siblingSites.some( ( site ) => site.key === key )
		? [ `${ siteField }:${ key }` ]
		: [];
}

/**
 * The same filter as a field-to-values map, for Turing's generative calls (the assistant's
 * turns, the copilot, the kit and nl-filters: Turing T1086, T1213), so on an SN site several
 * WordPress sites share, each reads only its own documents (D287) and the sibling sites' it
 * also searches (D303): values of one field are alternatives there.
 */
export const siteFilters = {
	[ siteField ]: [ ...scopeKeys ],
};

// A card's dates, as the page's language writes them (D305).
const cardDate = new Intl.DateTimeFormat(
	document.documentElement.lang || undefined,
	{ dateStyle: 'medium' }
);
const cardDay = new Intl.DateTimeFormat(
	document.documentElement.lang || undefined,
	{ dateStyle: 'medium', timeZone: 'UTC' }
);

/**
 * A card's date as the page's language writes it (D305). A date with no time of day (a
 * day-only meta, indexed as midnight UTC) is that day everywhere: read in the visitor's own
 * zone it would show the day before west of Greenwich, as the server's card_day() knows.
 *
 * @param {Date} at The date.
 */
export function formatCardDate( at ) {
	return ( 0 === at.getTime() % 86400000 ? cardDay : cardDate ).format( at );
}

/**
 * The text of a value Turing may have highlighted with markup.
 *
 * @param {string} html The value.
 */
function cardText( html ) {
	return (
		new window.DOMParser().parseFromString( html || '', 'text/html' ).body
			.textContent || ''
	);
}

/**
 * A document's value for a card's date or image field, its first when a list, as the
 * server's card_override() reads it; undefined for the default or nothing there (D305).
 *
 * @param {Object} fields The document's fields.
 * @param {string} field  The mapped field, or empty for the default.
 */
export function cardOverride( fields, field ) {
	const raw = field ? fields[ field ] : undefined;
	const value = Array.isArray( raw ) ? raw[ 0 ] : raw;
	return value === undefined ||
		value === null ||
		value === '' ||
		false === value
		? undefined
		: value;
}

/**
 * A document's type as a badge, a label and a card's looks read it, as the server's
 * Viglet_Turing_Mapping::document_type() does: the first value when Turing holds several (a
 * catalog record's `dc:type`, D327), without the highlight a type filter puts on it.
 *
 * @param {Object} fields The document's fields.
 * @return {string} The type, or empty.
 */
export function documentType( fields ) {
	const raw = fields?.type;
	const value = Array.isArray( raw ) ? raw[ 0 ] : raw;
	return cardText( String( value ?? '' ) ).trim();
}

/**
 * A document's type as a result element's `data-type` carries it (T1367): the raw type as a
 * key, the same in every locale and whatever label the site gives it. Viglet_Turing_Mapping::
 * type_key() reads it the same way on the server.
 *
 * @param {Object} fields The document's fields.
 * @return {string} Lower case letters, digits, dashes and underscores.
 */
export function typeKey( fields ) {
	return documentType( fields )
		.toLowerCase()
		.replace( /[^a-z0-9_-]/g, '' );
}

/**
 * The date a result card shows: the type's own card date field where Fields chose one
 * (`cardTypes`), else the publication date (D305).
 *
 * @param {Object} fields The document's fields.
 * @return {string|number|undefined} The raw value, or undefined.
 */
export function cardWhen( fields ) {
	const type = documentType( fields );
	return (
		cardOverride( fields, config.cardTypes?.[ type ]?.date ) ??
		fields.publication_date
	);
}

/**
 * A result's card lines (D305): each mapped field marked "Show on result cards" that the
 * document carries, as the server's card_values() writes it. A date in the page's language,
 * a list joined, and a URL never shown raw.
 *
 * @param {Object} fields The document's fields.
 * @return {Array<{field: string, label: string, value: string}>} The lines.
 */
export function cardLines( fields ) {
	return ( config.cards || [] )
		.map( ( { field, label, type } ) => {
			const raw = fields[ field ];
			const value = ( Array.isArray( raw ) ? raw : [ raw ] )
				.map( ( v ) => cardText( String( v ?? '' ) ).trim() )
				.filter( ( v ) => v && ! /^https?:\/\//i.test( v ) )
				.map( ( v ) => {
					if ( 'DATE' !== type ) {
						return v;
					}
					const at = new Date( /^\d+$/.test( v ) ? Number( v ) : v );
					return isNaN( at ) ? '' : formatCardDate( at );
				} )
				.filter( Boolean )
				.join( ', ' );
			return { field, label, value };
		} )
		.filter( ( line ) => line.value );
}

// The most characters a passage from another field shows on a card (Turing T1484).
const SNIPPET_LENGTH = 280;

/**
 * Which value a result card's snippet comes from (Turing T1484), as the server's
 * card_snippet() chooses it. The description when it holds a match; else the first value
 * holding one among the fields the `viglet_turing_search_snippet_field` filter names, in its
 * order, then `text`, then any other field by name, past the fields a card shows elsewhere.
 * A document matched only inside its body or its pages then says why it is there.
 *
 * @param {string} description The result's description, as Turing highlighted it.
 * @param {Object} fields      The document's fields.
 * @param {Object} rule        `config.snippet`: `fields`, `skip`.
 * @return {{html: string, passage: boolean}} The value, and whether it is another field's.
 */
export function snippetSource( description, fields, rule ) {
	const own = String( description ?? '' );
	if ( own.includes( '<mark>' ) ) {
		return { html: own, passage: false };
	}
	const named = ( rule?.fields || [] ).map( String );
	const skip = new Set( [ ...( rule?.skip || [] ), ...named, 'text' ] );
	const others = Object.keys( fields || {} )
		.filter( ( name ) => ! skip.has( name ) )
		.sort();
	for ( const name of [ ...named, 'text', ...others ] ) {
		const html = []
			.concat( fields?.[ name ] ?? [] )
			.map( String )
			.find( ( value ) => value.includes( '<mark>' ) );
		if ( html ) {
			return { html, passage: true };
		}
	}
	return { html: own, passage: false };
}

/**
 * A passage from another field, ready for the card (Turing T1484): the leading label the
 * `viglet_turing_search_snippet_label` pattern matches is set apart (`p. 3: ` reads `p. 3`),
 * and a long value is cut to a window around its first match, with an ellipsis where cut.
 *
 * @param {Array<{text: string, mark: boolean}>} parts The passage's runs.
 * @param {Object}                               rule  `config.snippet`: `label`.
 * @return {{parts: Array<{text: string, mark: boolean}>, label: string}} The runs and label.
 */
export function snippetParts( parts, rule ) {
	let label = '';
	let runs = parts;
	const text = runs.map( ( part ) => part.text ).join( '' );
	let pattern = null;
	try {
		pattern = rule?.label ? new RegExp( rule.label, 'u' ) : null;
	} catch {
		pattern = null;
	}
	const found = pattern?.exec( text );
	if ( found && 0 === found.index && found[ 0 ] ) {
		label = found[ 0 ].replace( /[\s:·–—-]+$/u, '' ).trim();
		runs = sliceRuns( runs, found[ 0 ].length, text.length );
	}
	return { parts: around( runs ), label };
}

/**
 * The runs cut to {@link SNIPPET_LENGTH} characters around the first match, on word
 * boundaries, an ellipsis on each side that was cut.
 *
 * @param {Array<{text: string, mark: boolean}>} runs The runs.
 */
function around( runs ) {
	const text = runs.map( ( part ) => part.text ).join( '' );
	if ( text.length <= SNIPPET_LENGTH ) {
		return runs;
	}
	let first = 0;
	for ( const part of runs ) {
		if ( part.mark ) {
			break;
		}
		first += part.text.length;
	}
	let start = Math.max( 0, first - Math.floor( SNIPPET_LENGTH / 3 ) );
	if ( start > 0 ) {
		const space = text.indexOf( ' ', start );
		start = space >= 0 && space < first ? space + 1 : start;
	}
	let end = Math.min( text.length, start + SNIPPET_LENGTH );
	if ( end < text.length ) {
		const space = text.lastIndexOf( ' ', end );
		end = space > first ? space : end;
	}
	const cut = sliceRuns( runs, start, end );
	return [
		...( start > 0 ? [ { text: '…', mark: false } ] : [] ),
		...cut,
		...( end < text.length ? [ { text: '…', mark: false } ] : [] ),
	];
}

/**
 * The runs between two character offsets of their joined text.
 *
 * @param {Array<{text: string, mark: boolean}>} runs  The runs.
 * @param {number}                               start Where to start.
 * @param {number}                               end   Where to stop.
 */
function sliceRuns( runs, start, end ) {
	const out = [];
	let at = 0;
	for ( const part of runs ) {
		const from = Math.max( start, at );
		const to = Math.min( end, at + part.text.length );
		if ( to > from ) {
			out.push( {
				text: part.text.slice( from - at, to - at ),
				mark: part.mark,
			} );
		}
		at += part.text.length;
	}
	return out;
}

// The words a question starts with, in the languages the plugin ships (en, pt_BR).
const questionWords =
	/^(how|what|why|when|where|who|which|can|does|do|is|are|should|como|o que|qual|quais|quando|onde|por que|porque|quem|posso|existe)\b/i;

/**
 * Whether a query reads as a question worth an answer rather than a lookup: it ends with a
 * question mark, starts with a question word, or runs to five words or more. The search
 * block and the immersive instant search ask Turing only for these (D166, D311).
 *
 * @param {string} query What the visitor searched for.
 */
export function isQuestion( query ) {
	const typed = query.trim();
	return (
		/\?$/.test( typed ) ||
		questionWords.test( typed ) ||
		typed.split( /\s+/ ).length >= 5
	);
}

// Words a sentence carries that name nothing wanted, in the languages the plugin ships: searched
// as any-of, each would match half the catalog (D258).
const fillerWords = new Set(
	(
		'a an and at by for from in into of on or the to with ' +
		'a as com da das de do dos e em na nas no nos o os ou para pra por um uma'
	).split( ' ' )
);

/**
 * A sentence as a search for any of its words (D258), best match first: Turing requires every
 * word of a query, so a question as typed ("When do applications close?") finds nothing. Filler
 * words are left out, and a question's closing mark with them. Empty for fewer than two words.
 *
 * @param {string} query What the visitor typed.
 * @return {string} The any-of query, or empty.
 */
export function anyOfWords( query ) {
	const words = String( query || '' )
		.split( /\s+/ )
		.map( ( word ) => word.replace( /[?!.,;:]+$/, '' ) )
		.filter( ( word ) => word && ! fillerWords.has( word.toLowerCase() ) );
	return words.length < 2 ? '' : words.join( ' OR ' );
}

/**
 * Whether an AI call was refused with HTTP 429, from the error a call threw or the `error`
 * text a controller keeps ("HTTP 429", with the reason phrase when the server sent one).
 *
 * @param {unknown} error What the call threw, or the controller's error text.
 * @return {boolean} Whether it is a 429.
 */
function is429( error ) {
	if ( 'string' === typeof error ) {
		return /^HTTP 429\b/.test( error );
	}
	return 429 === error?.status;
}

/**
 * Whether Turing refused an AI call because the site's AI budget is spent (D332): a 429 whose
 * problem `type` ends in `quota-exhausted` (Turing T1234). Turing T1424: a visitor who asked
 * too often in a short time gets a 429 too, typed `rate-limited`, and a proxy's 429 has no
 * problem at all; neither is a spent budget, and neither is reported to the server.
 *
 * @param {unknown} error   What the call threw, or the controller's error text.
 * @param {Object}  problem The controller's `errorProblem`; a thrown error carries its own.
 * @return {boolean} Whether the AI budget is spent.
 */
export function isAiPaused( error, problem ) {
	const type = String( ( problem ?? error?.problem )?.type ?? '' );
	return is429( error ) && type.endsWith( 'quota-exhausted' );
}

/**
 * Whether Turing refused an AI call with 429 for anything but a spent budget: the visitor
 * asked too often in a short time (Turing T1424), or a proxy in front of it throttled. It
 * clears in seconds, so the visitor is told to try again shortly.
 *
 * @param {unknown} error   What the call threw, or the controller's error text.
 * @param {Object}  problem The controller's `errorProblem`; a thrown error carries its own.
 * @return {boolean} Whether it is a short-lived 429.
 */
export function isRateLimited( error, problem ) {
	return is429( error ) && ! isAiPaused( error, problem );
}

/**
 * What a visitor reads for a spent AI budget (D336): the line with the reset date the 429
 * carried (the SDK's `error.problem.resetsAt`, Turing T1234), else the page's own line, which
 * already names the date when this site knew it at render.
 *
 * @param {unknown} error The error the call threw; a controller's text has no problem body.
 * @param {string}  line  The page's line, e.g. state.paused.
 * @param {string}  until The line with `%s` for the date, e.g. state.pausedUntil.
 * @return {string} What to show.
 */
export function pausedText( error, line, until ) {
	const resets = error?.problem?.resetsAt;
	const at = resets ? new Date( resets ) : null;
	if ( ! until || ! at || isNaN( at ) ) {
		return line;
	}
	const when = new Intl.DateTimeFormat(
		document.documentElement.lang || undefined,
		{ dateStyle: 'medium', timeStyle: 'short' }
	).format( at );
	return until.replace( '%s', when );
}

// Once per page is enough: the server asks Turing itself, at most every ten minutes.
let pausedReported = false;

/**
 * Tell this WordPress that Turing refused an AI call with 429 (D332). The report carries
 * nothing: the server asks Turing once to confirm it and read when the budget resets, which
 * Health then shows. Sent with `keepalive`, so it outlives a page the visitor leaves.
 */
export function reportAiPaused() {
	if ( pausedReported || ! config.aiPaused ) {
		return;
	}
	pausedReported = true;
	window
		.fetch( config.aiPaused, {
			method: 'POST',
			keepalive: true,
			credentials: 'omit',
		} )
		.catch( () => {} );
}

/**
 * An SDK client for this site's Turing.
 *
 * @param {Object} options Extra TuringClientConfig fields, e.g. headers.
 */
export function createClient( options = {} ) {
	const client = createTuringClient( {
		baseURL: `${ config.url }/api`,
		...options,
	} );
	if ( ! siblingSites.length ) {
		return client;
	}
	return {
		...client,
		get: ( path, init ) => client.get( across( path ), init ),
		post: ( path, body, init ) =>
			client.post( path, acrossBody( path, body ), init ),
	};
}

/**
 * What the search block's AI mode asks (T1408): the visitor's own sentence. Once a reading
 * took the filter words out of the query ("palestras em dezembro" searched as "palestras"
 * plus a December filter), that is the sentence before it, so Turing reads the filters again,
 * a date range included, which a chat filter cannot carry. After a reload it is the sentence
 * the address bar kept, while the query is still the one it was kept with.
 *
 * @param {?{q: string}}                before  What the applied reading replaced, if any.
 * @param {?{asked: string, q: string}} address The address bar's `asked` and its query.
 * @param {string}                      query   The query in the box.
 * @return {string} The question.
 */
export function askedSentence( before, address, query ) {
	const sentence = String( before?.q || '' ).trim();
	if ( sentence && '*' !== sentence ) {
		return before.q;
	}
	if ( address?.asked && address.q === query ) {
		return address.asked;
	}
	return query;
}

/**
 * A structured search body (`POST …/search/query`, the search controller's) that reads
 * across the sites in scope (D303), as across() does a GET path: its `site_key` filters
 * scoped(), and with more than one of them `fqItemOperator: 'OR'`.
 *
 * The path is matched without its query string, since a search with an origin posts to
 * `…/search/query?origin=…` (T1388c), and an operator of `NONE` counts as unset: it is what
 * Turing echoes for a request that sent none, and a search that copies the echoed request
 * (the block's send()) would otherwise keep the keys ANDed for good (T1402).
 *
 * @param {string} path The path the SDK posts to.
 * @param {Object} body The request body.
 * @return {Object} The body to send.
 */
export function acrossBody( path, body ) {
	if (
		! /\/search(\/list)?\/query$/.test(
			String( path ).split( '?' )[ 0 ]
		) ||
		! Array.isArray( body?.fq ) ||
		! body.fq.some( ( f ) => f.startsWith( `${ siteField }:` ) )
	) {
		return body;
	}
	const fq = scoped( body.fq );
	const sites = fq.filter( ( f ) => f.startsWith( `${ siteField }:` ) );
	return {
		...body,
		fq,
		...( sites.length > 1 && unsetOperator( body.fqItemOperator )
			? { fqItemOperator: 'OR' }
			: {} ),
	};
}

/**
 * Whether a request's item operator leaves the choice to Turing: absent, empty or `NONE`,
 * which is what Turing echoes back for a request that named none.
 *
 * @param {string|undefined|null} op The operator a request carries.
 * @return {boolean} True when it says nothing.
 */
function unsetOperator( op ) {
	return ! op || String( op ).toUpperCase() === 'NONE';
}

/**
 * A GET search or autocomplete path that reads across the sites in scope (D303): its
 * `site_key` filters kept inside the scope (scoped()), and with more than one of them
 * `fqi.op=OR`, without which Turing intersects one field's values. The published SDK's
 * search does not send `fqItemOperator` yet (Turing T1223), so it is added here; a path that
 * carries it already, or names no site key, is left as it is.
 *
 * @param {string} path The path the SDK asks for.
 * @return {string} The path to ask for.
 */
export function across( path ) {
	const [ base, query ] = String( path ).split( '?' );
	if ( ! query || ! /\/(search|ac)$/.test( base ) ) {
		return path;
	}
	const params = new URLSearchParams( query );
	const fq = params.getAll( 'fq[]' );
	if ( ! fq.some( ( f ) => f.startsWith( `${ siteField }:` ) ) ) {
		return path;
	}
	params.delete( 'fq[]' );
	const kept = scoped( fq );
	kept.forEach( ( f ) => params.append( 'fq[]', f ) );
	const sites = kept.filter( ( f ) => f.startsWith( `${ siteField }:` ) );
	if ( sites.length > 1 && unsetOperator( params.get( 'fqi.op' ) ) ) {
		params.set( 'fqi.op', 'OR' );
	}
	return `${ base }?${ params.toString().replaceAll( '%5B%5D', '[]' ) }`;
}

/**
 * A search controller over this site's documents, search-only by default (no AI answer).
 *
 * With `track`, the controller reports to the analytics bus (D188): the searches the visitor
 * settles on (never an as-you-type one, which runs in instant mode), and, when the site counts
 * clicks, a search left without opening a result. Only with the visitor's consent, and with
 * no session cookie.
 *
 * @param {Object}  options            Overrides.
 * @param {Object}  options.params     Initial SearchParams, merged over the site filter.
 * @param {Object}  options.controller SearchControllerOptions, e.g. { chat: true }.
 * @param {boolean} options.track      Report this controller's searches.
 */
export function createSiteSearch( {
	params = {},
	controller = {},
	track = false,
} = {} ) {
	return createSearchController(
		createClient(),
		{ site: config.site, locale: config.locale },
		{ fq: [ ...scopeFilters ], ...params },
		{
			chat: false,
			...( track
				? {
						analytics: bus(),
						consent: trackingAllowed,
						sessionCookie: false,
						// A click disarms it through the controller, which happens only when
						// clicks are counted (trackResultClick()); otherwise every opened result
						// would read as a search left behind.
						abandonment: !! config.analytics?.clicks,
					}
				: {} ),
			...controller,
		}
	);
}

/**
 * An autocomplete controller for this site's SN site.
 *
 * @param {number} debounceMs Milliseconds to wait after the last keystroke.
 */
export function createSiteAutoComplete( debounceMs = 250 ) {
	return createAutoComplete(
		createClient(),
		{ site: config.site, locale: config.locale },
		debounceMs
	);
}

/**
 * Whether this visitor may be counted: the site turned reporting on, and the visitor allows
 * statistics. A consent plugin speaking the WP Consent API decides that whenever it is
 * present; without one, nothing is sent unless the site opted in (the
 * `viglet_turing_tracking_consent` filter, off by default). Asked
 * at every event, so a choice made on the page applies from the next one.
 */
export function trackingAllowed() {
	if ( ! config.analytics ) {
		return false;
	}
	if ( 'function' === typeof window.wp_has_consent ) {
		return !! window.wp_has_consent( 'statistics' );
	}
	return ! config.analytics.requireConsent;
}

let analytics = null;

// The last search trackSearch() reported, so the next one can be told apart as a refinement.
let reported = '';

/**
 * Report a search the visitor settled on, for a theme's own block that searches without a
 * tracked controller (createSiteSearch( { track: true } ) reports by itself, D188). Nothing
 * personal: the query and a count.
 *
 * @param {string} query   What was searched for; `*` (browse everything) is not reported.
 * @param {number} results How many results Turing found.
 */
export function trackSearch( query, results ) {
	const typed = query.trim();
	if ( ! typed || '*' === typed || ! trackingAllowed() ) {
		return;
	}
	const events = TURING_ANALYTICS_EVENTS;
	if ( reported && reported !== typed ) {
		bus().emit( events.searchRefined, { from: reported, to: typed } );
	}
	bus().emit( events.search, { query: typed, results } );
	if ( 0 === results ) {
		bus().emit( events.searchNoResults, { query: typed } );
	}
	reported = typed;
}

/**
 * The SDK's analytics bus, with Google Analytics as its sink when the site sends events
 * there: the turing_* events, and GA4's own `search` and `select_content` beside them so its
 * site-search reports fill (Turing T1130). The search controllers report through it
 * (createSiteSearch( { track: true } )), which report a search when its query changes and
 * treat a filter, a sort or a page on it as the same search (Turing T1155, D224).
 */
function bus() {
	if ( ! analytics ) {
		const { ga, measurementId } = config.analytics || {};
		analytics = createTuringAnalytics( {
			sinks: ga
				? [
						googleAnalyticsSink( {
							measurementId: measurementId || undefined,
							recommended: true,
						} ),
					]
				: [],
			context: { site: config.site },
		} );
	}
	return analytics;
}

/**
 * The WordPress post id a Turing document stands for: its id ends in it,
 * `<site key>:post:<id>`.
 *
 * @param {string} documentId Turing's id of the document.
 * @return {number} The post id, or 0 for a document the plugin did not index.
 */
export function postIdOf( documentId ) {
	const match = String( documentId || '' ).match( /:post:(\d+)$/ );
	return match ? Number( match[ 1 ] ) : 0;
}

/**
 * Where a result opens (D239): its indexed URL, unless that URL is on another origin and the
 * document is one of this site's own posts (`<site key>:post:<id>`), which then opens here as
 * `?p=<id>`. An index built by another WordPress, such as the hosted one a WordPress Playground
 * demo searches, holds that WordPress's addresses.
 *
 * @param {string} url        The URL Turing indexed.
 * @param {string} documentId Turing's id of the document.
 * @return {string} The URL to link to.
 */
export function siteUrl( url, documentId ) {
	const prefix = `${ config.siteKey }:post:`;
	const id = String( documentId || '' );
	if (
		! id.startsWith( prefix ) ||
		! /^\d+$/.test( id.slice( prefix.length ) )
	) {
		return url;
	}
	try {
		if (
			new URL( String( url || '' ), window.location.href ).origin ===
			window.location.origin
		) {
			return url;
		}
	} catch {
		// Not a URL at all: the post on this site is the better link.
	}
	const here = new URL( config.home || '/', window.location.href );
	here.searchParams.set( 'p', id.slice( prefix.length ) );
	return here.href;
}

/**
 * The picture a result shows (D239): its indexed image, unless the document is one of this
 * site's own posts indexed by another WordPress and the image is that WordPress's upload (on
 * the same foreign origin as its URL), which this site asks for by the post's id instead. An
 * image on any other host (a CDN, a mapped field) is shown as indexed.
 *
 * @param {string} image      The image Turing indexed.
 * @param {string} url        The URL Turing indexed.
 * @param {string} documentId Turing's id of the document.
 * @return {string} The image to show.
 */
export function siteImage( image, url, documentId ) {
	const prefix = `${ config.siteKey }:post:`;
	const id = String( documentId || '' ).slice( prefix.length );
	if (
		! image ||
		! String( documentId || '' ).startsWith( prefix ) ||
		! /^\d+$/.test( id )
	) {
		return image || '';
	}
	try {
		const base = window.location.href;
		const from = new URL( String( image ), base ).origin;
		if (
			from === window.location.origin ||
			from !== new URL( String( url || '' ), base ).origin
		) {
			return image;
		}
	} catch {
		return image;
	}
	const here = new URL( config.home || '/', window.location.href );
	here.searchParams.set( 'viglet_turing_image', id );
	return here.href;
}

/**
 * Write a model's answer into an element as the small Markdown it is written in (D247):
 * paragraphs, line breaks, bulleted and numbered lists, bold, italic, `[label](url)` links
 * and bare http(s) addresses (T1423). Built from DOM nodes and text nodes only, never
 * from HTML, so nothing the model writes becomes markup: a `<script>` in an answer is the
 * text "<script>". A link is an anchor whose label is text, only to an http(s) address (any other stays text), with
 * `rel="noopener nofollow"`; that is how an agent's declined answer sends the visitor to the
 * page that answers it (T1395). Images stay text.
 *
 * With `cite`, the SDK's `citationParts` over the text's sources (Turing T1427), each `[n]`
 * that names a source with a web address is an anchor to it, labelled `[n]` and named by the
 * source's title for screen readers, carrying `data-citation="n"` for a click handler. Turing
 * T1440: the anchor reads the part's `number`, 1..n in the order the text first cites, while
 * `data-citation` keeps the source's rank.
 *
 * @param {HTMLElement}                                                                                                                   element Where the answer goes; its children are replaced.
 * @param {string}                                                                                                                        text    The answer.
 * @param {(text: string) => Array<{type: string, text?: string, rank?: number, number?: number, source?: {title: string, url: string}}>} [cite]
 *                                                                                                                                                Text to its parts: text, or a citation of one source.
 */
export function renderMarkdown( element, text, cite ) {
	const doc = element.ownerDocument;
	// One `[n]` as an anchor to its source, only to a web address; the marker stays otherwise.
	const citation = ( parent, piece ) => {
		const marker = `[${ piece.number ?? piece.rank }]`;
		let url = null;
		try {
			url = new URL( piece.source?.url );
		} catch {
			// No address: the marker stays text.
		}
		if ( ! url || ! [ 'http:', 'https:' ].includes( url.protocol ) ) {
			parent.append( doc.createTextNode( marker ) );
			return;
		}
		const a = doc.createElement( 'a' );
		a.href = url.href;
		a.className = 'viglet-turing-search__citation';
		a.dataset.citation = String( piece.rank );
		a.setAttribute( 'aria-label', piece.source.title || url.href );
		a.textContent = marker;
		parent.append( a );
	};
	// Plain text, with its `[n]` markers as citations when there is a `cite`.
	const plain = ( parent, part ) => {
		if ( ! cite ) {
			parent.append( doc.createTextNode( part ) );
			return;
		}
		for ( const piece of cite( part ) ) {
			if ( 'citation' === piece.type ) {
				citation( parent, piece );
			} else {
				parent.append( doc.createTextNode( piece.text ) );
			}
		}
	};
	// An anchor labelled `label` to `href`, only to a web address; `fallback` stays otherwise.
	const anchor = ( parent, label, href, fallback ) => {
		let url = null;
		try {
			url = new URL( href );
		} catch {
			// Not an absolute address: no link.
		}
		if ( ! url || ! [ 'http:', 'https:' ].includes( url.protocol ) ) {
			parent.append( doc.createTextNode( fallback ) );
			return;
		}
		const a = doc.createElement( 'a' );
		a.href = url.href;
		a.rel = 'noopener nofollow';
		a.textContent = label;
		parent.append( a );
	};
	// [label](url) as an anchor, only to a web address; anything else stays the text it was.
	const link = ( parent, part ) => {
		const match = part.match( /^\[([^\]]+)\]\(([^)\s]+)\)$/ );
		anchor( parent, match[ 1 ], match[ 2 ], part );
	};
	// A bare http(s) address as an anchor labelled with itself (T1423), on the same rules as
	// a [label](url) link. A trailing sentence mark is not part of it, nor a closing
	// parenthesis the address does not open.
	const bare = ( parent, part ) => {
		let address = part;
		let tail = '';
		for (;;) {
			const last = address.slice( -1 );
			const unopened =
				')' === last &&
				( address.match( /\(/g ) || [] ).length <
					( address.match( /\)/g ) || [] ).length;
			if ( ! /[.,;:!?'"]/.test( last ) && ! unopened ) {
				break;
			}
			tail = last + tail;
			address = address.slice( 0, -1 );
		}
		anchor( parent, address, address, address );
		if ( tail ) {
			parent.append( doc.createTextNode( tail ) );
		}
	};
	// Links, bare addresses, **bold**, then *italic* or _italic_; a link inside bold or italic
	// is one too. An address is matched where it starts, so its own `_` or `*` is never read
	// as emphasis.
	const inline = ( parent, line ) => {
		const parts = String( line ).split(
			/(\[[^\]]+\]\([^)\s]+\)|https?:\/\/[^\s<>[\]]+|\*\*[^*]+\*\*|\*[^*\s][^*]*\*|_[^_\s][^_]*_)/
		);
		for ( const part of parts ) {
			if ( ! part ) {
				continue;
			}
			const bold = part.match( /^\*\*([^*]+)\*\*$/ );
			const italic = part.match( /^(?:\*([^*]+)\*|_([^_]+)_)$/ );
			if ( /^\[[^\]]+\]\([^)\s]+\)$/.test( part ) ) {
				link( parent, part );
			} else if ( /^https?:\/\/\S+$/.test( part ) ) {
				bare( parent, part );
			} else if ( bold || italic ) {
				const node = doc.createElement( bold ? 'strong' : 'em' );
				inline(
					node,
					bold ? bold[ 1 ] : ( italic[ 1 ] ?? italic[ 2 ] )
				);
				parent.append( node );
			} else {
				plain( parent, part );
			}
		}
	};
	const item = /^\s*(?:([-*+])|(\d+)[.)])\s+(.*)$/;
	element.replaceChildren();
	let list = null;
	let paragraph = null;
	for ( const raw of String( text || '' ).split( /\r?\n/ ) ) {
		const line = raw.replace( /^#{1,6}\s+/, '' );
		const match = line.match( item );
		if ( ! line.trim() ) {
			// A blank line ends a paragraph but not a list (T1413): items the model writes
			// apart are one loose list, as CommonMark reads them, not one list per item.
			paragraph = null;
		} else if ( match ) {
			const tag = match[ 1 ] ? 'ul' : 'ol';
			if ( ! list || list.tagName.toLowerCase() !== tag ) {
				list = doc.createElement( tag );
				// A list resumed after a paragraph keeps the number its first item was given.
				const start = match[ 2 ] ? Number( match[ 2 ] ) : 1;
				if ( start !== 1 ) {
					list.start = start;
				}
				element.append( list );
			}
			const li = doc.createElement( 'li' );
			inline( li, match[ 3 ] );
			list.append( li );
			paragraph = null;
		} else if ( list && /^\s{2,}\S/.test( raw ) ) {
			// An indented line under a list item continues it.
			const last = list.lastElementChild;
			last.append( doc.createElement( 'br' ) );
			inline( last, line.trim() );
		} else {
			list = null;
			if ( paragraph ) {
				paragraph.append( doc.createElement( 'br' ) );
			} else {
				paragraph = doc.createElement( 'p' );
				element.append( paragraph );
			}
			inline( paragraph, line );
		}
	}
}

/**
 * Put one of a WooCommerce product in the visitor's cart through the Store API (D173), on a
 * site running WooCommerce (`config.shop`). WooCommerce says why when it cannot (out of
 * stock, say); nothing throws.
 *
 * @param {number} productId The product's post id.
 * @return {Promise<{ok: boolean, message: string}>} Whether it was added, and WooCommerce's
 *                                                    reason when not.
 */
export async function addToCart( productId ) {
	if ( ! config.shop || ! productId ) {
		return { ok: false, message: '' };
	}
	try {
		const response = await window.fetch(
			`${ config.shop.storeApi }cart/add-item`,
			{
				method: 'POST',
				credentials: 'same-origin',
				headers: {
					'Content-Type': 'application/json',
					Nonce: config.shop.nonce,
				},
				body: JSON.stringify( {
					id: await cartItemId( productId ),
					quantity: 1,
				} ),
			}
		);
		const body = await response.json().catch( () => ( {} ) );
		return { ok: response.ok, message: String( body.message || '' ) };
	} catch {
		return { ok: false, message: '' };
	}
}

/**
 * What goes in the cart for a product (D245): itself, or for a variable product (one sold in
 * colours or sizes) its first variation the shop can sell, since WooCommerce adds a variation
 * and never the product it belongs to. Without one, the product itself, and WooCommerce says
 * why it cannot be added.
 *
 * @param {number} productId The product's post id.
 * @return {Promise<number>} The id to add.
 */
async function cartItemId( productId ) {
	const read = async ( id ) => {
		const response = await window.fetch(
			`${ config.shop.storeApi }products/${ id }`,
			{ credentials: 'same-origin' }
		);
		return response.ok ? response.json() : null;
	};
	const product = await read( productId );
	if ( 'variable' !== product?.type ) {
		return productId;
	}
	for ( const { id } of product.variations || [] ) {
		const variation = await read( id );
		if ( variation?.is_purchasable && variation?.is_in_stock ) {
			return id;
		}
	}
	return productId;
}

/**
 * An amount the Store API gives in minor units, formatted in the shop's currency.
 *
 * @param {number|string} minor    The amount, in minor units.
 * @param {Object}        currency The Store API's currency_code and currency_minor_unit.
 * @return {string} The amount as the page's language writes it.
 */
function shopMoney( minor, currency ) {
	return new Intl.NumberFormat( document.documentElement.lang || undefined, {
		style: 'currency',
		currency: currency.currency_code || config.shop.currency,
	} ).format(
		Number( minor ) / 10 ** Number( currency.currency_minor_unit ?? 2 )
	);
}

/**
 * The visitor's cart total as WooCommerce computes it (D201), never added up here: taxes,
 * coupons and shipping are the shop's to apply.
 *
 * @return {Promise<string>} The total, formatted; empty when there is no shop or no answer.
 */
export async function cartTotal() {
	if ( ! config.shop ) {
		return '';
	}
	try {
		const response = await window.fetch( `${ config.shop.storeApi }cart`, {
			credentials: 'same-origin',
		} );
		if ( ! response.ok ) {
			return '';
		}
		const totals = ( await response.json() ).totals || {};
		return shopMoney( totals.total_price, totals );
	} catch {
		return '';
	}
}

/**
 * WooCommerce products as the shop sells them now, from the Store API: each one's price in the
 * shop's currency (and the regular one when on sale) and whether it can be bought. One request
 * for every id (D288): the list answers with the products among them and leaves out the rest,
 * such as a cited guide, where asking for each by id would log a failed request per guide.
 * The copilot passes only the citations Turing does not type as something else (T1212); for
 * the rest, and for a Turing too old to type them, the shop is what tells.
 *
 * @param {number[]} productIds Post ids, products or not.
 * @return {Promise<Map<number, {price: string, regular: string, buyable: boolean}>>} The
 *                                                                                     products found, by id.
 */
export async function shopProducts( productIds ) {
	const found = new Map();
	const ids = [ ...new Set( productIds.filter( Boolean ) ) ];
	if ( ! config.shop || ! ids.length ) {
		return found;
	}
	try {
		const url = new URL( `${ config.shop.storeApi }products` );
		url.searchParams.set( 'include', ids.join( ',' ) );
		url.searchParams.set(
			'per_page',
			String( Math.min( 100, ids.length ) )
		);
		const response = await window.fetch( url, {
			credentials: 'same-origin',
		} );
		if ( ! response.ok ) {
			return found;
		}
		for ( const product of await response.json() ) {
			const prices = product.prices || {};
			const money = ( minor ) => shopMoney( minor, prices );
			found.set( Number( product.id ), {
				price: money( prices.price ),
				regular:
					prices.regular_price &&
					prices.regular_price !== prices.price
						? money( prices.regular_price )
						: '',
				buyable: !! product.is_purchasable && !! product.is_in_stock,
			} );
		}
	} catch {
		// No prices is not an error the visitor needs to see: the products stay links.
	}
	return found;
}

// The products ticked for comparison (D200), for this tab only. One list for every card that
// offers Compare (search results, Related, the copilot: D212), so a choice made in one
// counts in the others; it lives in a store of its own so each block's getters follow it.
const compareKey = 'viglet-turing-compare';
const compareMax = 4;
const compared = store( 'viglet-turing/compare', {
	state: { ids: loadCompare() },
} ).state;

/**
 * The products this tab ticked for comparison; none where storage is blocked.
 *
 * @return {number[]} Product ids, in the order ticked.
 */
function loadCompare() {
	try {
		const kept = JSON.parse( window.sessionStorage.getItem( compareKey ) );
		return Array.isArray( kept )
			? kept.map( Number ).filter( Boolean ).slice( 0, compareMax )
			: [];
	} catch {
		return [];
	}
}

/**
 * Compare, for a card that shows a product (D200, D212): offered once a page holds the
 * compare block (`config.shop.comparePage`), at most four products at a time.
 */
export const compare = {
	/** @return {boolean} Whether cards offer Compare at all. */
	get available() {
		return !! config.shop?.comparePage;
	},
	/** @return {number[]} The ticked product ids, in the order ticked. */
	get ids() {
		return compared.ids;
	},
	/** @return {boolean} Whether two or more are ticked, so the compare link is worth showing. */
	get ready() {
		return compare.available && compared.ids.length >= 2;
	},
	/** @return {string} The compare page, asked for the ticked products. */
	get url() {
		const url = new URL(
			config.shop?.comparePage || '/',
			window.location.href
		);
		url.searchParams.set( 'compare', compared.ids.join( ',' ) );
		return url.href;
	},
	/**
	 * @param {number} productId The product's post id.
	 * @return {boolean} Whether it is ticked.
	 */
	has( productId ) {
		return compared.ids.includes( productId );
	},
	/**
	 * @param {number} productId The product's post id.
	 * @return {boolean} Whether it cannot be ticked, four others being ticked already.
	 */
	full( productId ) {
		return ! compare.has( productId ) && compared.ids.length >= compareMax;
	},
	/**
	 * Tick the product, or untick it, and keep the list for this tab.
	 *
	 * @param {number} productId The product's post id.
	 */
	toggle( productId ) {
		compared.ids = compare.has( productId )
			? compared.ids.filter( ( id ) => id !== productId )
			: [ ...compared.ids, productId ].slice( 0, compareMax );
		try {
			window.sessionStorage.setItem(
				compareKey,
				JSON.stringify( compared.ids )
			);
		} catch {
			// Storage blocked: the choice lasts as long as the page.
		}
	},
};

// One Compare button per page (D302): every block that offers Compare draws a bar over the same
// list, so where several share a page the first in reading order keeps its bar and the others
// are marked as repeats, which each block's stylesheet hides.
const compareBars =
	'.viglet-turing-search__compare-bar, .viglet-turing-copilot__compare-bar, .viglet-turing-related__compare-bar';

/** Mark every compare bar after the first as a repeat. */
function markRepeatedCompareBars() {
	document
		.querySelectorAll( compareBars )
		.forEach( ( bar, n ) =>
			bar.classList.toggle( 'viglet-turing-compare-bar--repeat', n > 0 )
		);
}

if ( 'loading' === document.readyState ) {
	document.addEventListener( 'DOMContentLoaded', markRepeatedCompareBars );
} else {
	markRepeatedCompareBars();
}

/**
 * Report the result a visitor opened: to Turing (`POST /api/sn/{site}/click`, which its
 * click-through rates read) and to the analytics bus. The SDK sends it with `keepalive`, so it
 * outlives the navigation the click starts (T1128). Opened from a search controller's results,
 * it goes through that controller, which also disarms the search's abandonment (D188).
 *
 * @param {Object} click            The click.
 * @param {string} click.documentId Turing's id of the document opened.
 * @param {number} click.position   Its rank in the results, from 1 across pages.
 * @param {string} click.term       The query that listed it.
 * @param {Object} controller       The search controller that listed it, if any.
 */
export function trackResultClick(
	{ documentId, position, term },
	controller = null
) {
	if ( ! documentId || ! trackingAllowed() ) {
		return;
	}
	if ( ! config.analytics.clicks ) {
		bus().emit( TURING_ANALYTICS_EVENTS.searchResultClick, {
			query: term,
			document_id: documentId,
			position,
		} );
		return;
	}
	if ( controller ) {
		controller.trackResultClick( documentId, position, term );
		return;
	}
	void postClick( createClient(), config.site, {
		term,
		documentId,
		position,
		locale: config.locale,
	} );
	bus().emit( TURING_ANALYTICS_EVENTS.searchResultClick, {
		query: term,
		document_id: documentId,
		position,
	} );
}

/**
 * The search page's address that opens a research of `question` (Turing T1404b): the
 * question searched, and `research` set, which that page's search block opens under its
 * answer. A page on another site is told where the visitor came from too.
 *
 * @param {string} page       The search page.
 * @param {string} queryParam The parameter the page reads the query from.
 * @param {string} question   What the visitor asked.
 * @return {string} The address, or '' without a page or a question.
 */
export function researchUrl( page, queryParam, question ) {
	const asked = String( question || '' ).trim();
	if ( ! page || ! asked ) {
		return '';
	}
	try {
		const url = new URL( page, window.location.href );
		url.searchParams.set( queryParam || 'q', asked );
		url.searchParams.set( 'research', asked );
		return withOrigin( url ).href;
	} catch {
		return '';
	}
}

/**
 * Turing T1439: the filters a sentence's reading added to a search, split into the values it
 * read (a type, a place), which a search that found nothing leaves out, and the ranges (a
 * period, a price), which it keeps, as Turing's chat keeps a period (T1421).
 *
 * @param {string[]} applied The search's filter queries.
 * @param {string[]} before  The filter queries from before the reading.
 * @return {{values: string[], ranges: string[]}} The reading's own filters.
 */
export function readingFilters( applied, before ) {
	const reading = ( applied || [] ).filter(
		( fq ) => ! ( before || [] ).includes( fq )
	);
	const range = ( fq ) => /:\s*[[{]\S* TO \S*[\]}]$/.test( fq );
	return {
		values: reading.filter( ( fq ) => ! range( fq ) ),
		ranges: reading.filter( range ),
	};
}

/**
 * The spotlights to draw as featured cards (Turing T1455): not the ones the results already
 * lead with. With "spotlight with results" on, Turing puts a pinned document in the results,
 * first and marked `elevate`, and lists it in `spotlights` too; drawn from both, the reader
 * saw it twice. A spotlight is the same document when its `referenceId` is an elevated
 * result's id, or else its URL is that result's. A page that does not carry the pinned
 * document (page 2, or the setting off) keeps its featured card. The server's
 * Viglet_Turing_Native_Search does the same for the first page it draws.
 *
 * @param {Array<{url?: string, referenceId?: string}>}               spotlights The response's spotlights.
 * @param {Array<{url?: string, elevate?: boolean, fields?: Object}>} documents  The page's results, as Turing sends them.
 * @return {Array} The spotlights the results do not already show.
 */
export function featuredSpotlights( spotlights, documents ) {
	const elevated = ( documents || [] ).filter( ( d ) => d?.elevate );
	const ids = new Set(
		elevated.map( ( d ) => String( d.fields?.id ?? '' ) ).filter( Boolean )
	);
	const urls = new Set(
		elevated
			.map( ( d ) => String( d.fields?.url ?? d.url ?? '' ) )
			.filter( Boolean )
	);
	return ( spotlights || [] ).filter(
		( spot ) =>
			! (
				( spot.referenceId && ids.has( String( spot.referenceId ) ) ) ||
				( spot.url && urls.has( String( spot.url ) ) )
			)
	);
}

/**
 * The facets to show, in the block's order and, when it asks, without one that has a single
 * value and nothing chosen in it (Turing T1443): it cannot narrow anything. The order is
 * stable: a facet the order does not name keeps its place among the rest. The server's
 * Viglet_Turing_Search_Block::arrange_facets() does the same for the first page.
 *
 * @param {Array<{name: string, items: Array, selectedCount: number}>} facets The facets.
 * @param {string[]}                                                   order  The fields first, in order.
 * @param {boolean}                                                    single Whether a facet with a single value shows.
 * @return {Array} The facets to show.
 */
export function arrangeFacets( facets, order, single ) {
	const rank = new Map( ( order || [] ).map( ( name, i ) => [ name, i ] ) );
	const place = ( name ) => rank.get( name ) ?? Infinity;
	return facets
		.filter(
			( facet ) =>
				single || facet.items.length > 1 || facet.selectedCount > 0
		)
		.map( ( facet, i ) => ( { facet, i } ) )
		.sort(
			( a, b ) =>
				place( a.facet.name ) - place( b.facet.name ) || a.i - b.i
		)
		.map( ( { facet } ) => facet );
}

/**
 * The host a source card names under its title (T1375, Turing T1441): the address's host name,
 * or empty for one that is not an address.
 *
 * @param {string} url The source's address.
 * @return {string} The host name.
 */
export function hostOf( url ) {
	try {
		return new URL( url, window.location.href ).hostname;
	} catch {
		return '';
	}
}

/**
 * What the search block's research view draws from the SDK's research state (Turing T1220,
 * T1404): the plan's steps, each marked done and empty once its retrieval ran, the cited
 * sections, the dated sources, what the sources don't cover, and every cited source once, by
 * the `[n]` the sections cite, linked as a result card links it. Turing T1440: the sources are
 * numbered 1..n in the order the sections first cite them, the uncited after them.
 *
 * @param {Object} research The research controller's state.
 * @return {{summary: string, steps: Object[], sections: Object[], timeline: Object[], uncovered: string[], sources: Object[]}} The view.
 */
export function researchView( research ) {
	// Turing T1441: a timeline date as the page's language writes it, the ISO kept for <time>.
	const dateLabel = ( date ) => {
		const at = new Date( date );
		return isNaN( at ) ? String( date ?? '' ) : formatCardDate( at );
	};
	const sources = citedSources(
		( research.sections || [] ).map( ( section ) => section.text ),
		Object.values( research.sourceGroups || {} )
			.flat()
			.filter( ( source ) => source.url ),
		{ uncited: true }
	).map( ( { number, rank, source } ) => ( {
		key: `${ rank }`,
		rank,
		number,
		title: source.title || source.url,
		url: siteUrl( source.url, source.id ),
		host: hostOf( siteUrl( source.url, source.id ) ),
	} ) );
	return {
		summary: research.summary || '',
		steps: ( research.steps || [] ).map( ( step ) => ( {
			key: `${ step.index }`,
			question: step.question,
			done: undefined !== step.hits,
			empty: 0 === step.hits,
		} ) ),
		sections: ( research.sections || [] ).map( ( section, i ) => ( {
			key: `${ i }`,
			title: section.title,
			text: section.text,
		} ) ),
		timeline: ( research.timeline || [] ).map( ( entry ) => ( {
			key: `${ entry.source }-${ entry.date }`,
			date: entry.date,
			label: dateLabel( entry.date ),
			title: entry.title,
			url: entry.url,
		} ) ),
		uncovered: [ ...( research.uncovered || [] ) ],
		sources,
	};
}
