/**
 * The Turing search block in the browser: an Interactivity API store over the SDK's search
 * and autocomplete controllers (from `viglet-turing/search`, already configured for this
 * site). render.php prints the markup and the directives; this keeps the state they read.
 */
import { getContext, getElement, store } from '@wordpress/interactivity';
/* eslint-disable import/no-unresolved -- a script module id, resolved by WordPress's import map at runtime. */
import {
	addToCart,
	anyOfWords,
	askedSentence,
	compare,
	config,
	createAnswerController,
	createChatController,
	createClient,
	createResearchController,
	recordAnswerSignal,
	createSiteAutoComplete,
	createSiteSearch,
	fetchSpellCheck,
	cardLines,
	cardOverride,
	cardWhen,
	citationNumbers,
	citationParts,
	citedSources,
	clearTurSession,
	documentType,
	featuredSpotlights,
	formatCardDate,
	isAiPaused,
	isRateLimited,
	isQuestion,
	isScopeFilter,
	originOf,
	alsoIn,
	postIdOf,
	renderMarkdown,
	reportAiPaused,
	scoped,
	scopeKeys,
	siblingSites,
	siteField,
	siteFilters,
	siteLabel,
	siteImage,
	siteSelection,
	arrangeFacets,
	fromParam,
	hostOf,
	preferenceFrom,
	readingFilters,
	researchView,
	siteUrl,
	snippetParts,
	snippetSource,
	trackResultClick,
	typeKey,
} from 'viglet-turing/search';
/* eslint-enable import/no-unresolved */

let search = null;
let autocomplete = null;
let client = null;
// Turing's grounded answer, when the block's Answer setting is on (D166).
let answerer = null;
// The question the answer is for, and its sources as Turing gave them, for the assistant
// to continue from (T1258).
let answeredQuestion = '';
let answeredSources = [];
// The answer's sources its `[n]` markers can name (Turing T1440), each with its rank.
let answerCitable = [];
// The deep-dive research behind Go deeper (Turing T1404), made on the first click: each one
// costs several LLM calls, so it runs only when the visitor asks.
let researcher = null;
// The id a research's vote is recorded under, apart from the answer's (Turing T1404b).
let researchId = '';
// The parameter that keeps an open research in the address, so it can be shared.
const researchParam = 'research';
// Whether the results on the page are the server's (D209), not yet answered by the script.
let prerendered = false;
// Turing T1473: the box was cleared, so the page shows no search until the next one is sent.
let cleared = false;
// Turing T1473: the mode the page last told the theme about (`viglet-turing:mode`).
let toldAiMode = null;
// The query last sent, so a late spell-check answer for an older one is dropped.
let lastQuery = '';
// The pending instant search, restarted by every keystroke.
let instant = null;
// The page's own title, which retitle() puts the query in front of.
let baseTitle = '';
// The sentence last sent to Turing's nl-filters, so a late reading of an older one is dropped.
let reading = '';
// D259: set while the block searches a correction itself, so that search keeps its notice; and
// the query the visitor asked to search as typed, which is not corrected again.
let correcting = false;
let keepAsTyped = '';
// D286: a correction that was searched and found nothing, never offered again.
let fruitless = '';
// The sentence last searched uncounted while its filters are read (D267), counted again if none are.
let uncounted = '';
// What an applied reading replaced (D199), so Undo puts the search back as the visitor typed it.
let beforeReading = null;
// Turing T1439: the reading left out because its filters found nothing, to put back on request.
let fallback = null;
// T1408: the sentence the address bar carried (`asked`) and the words it went with, so a
// reload of AI mode asks what the visitor typed, not the words left after the reading.
let addressAsked = null;
// The readings this page already paid for, by sentence: each one is an LLM call.
const readings = new Map();
// Whether the box asks its suggestions inside its scope (D318); off, for this page, once the
// Turing answering is older than T1226.
let scopedSuggestions = true;
// AI mode (T1375): the conversation over the query, kept in this tab under its token, and the
// question it starts from once Turing says chat is on.
let aiChat = null;
let aiToken = '';
let aiPending = '';
// A conversation the Site assistant handed over (T1375), waiting under its token.
const AI_HANDOFF = 'viglet-turing-aimode-handoff';
// Turing T1472: past conversations, in this browser's localStorage only, one list per site;
// the history entry the conversation under a token saves to, in this tab; and how many of its
// messages are saved already, so restoring a thread does not save it again.
const AI_HISTORY = 'viglet-turing-ai-history';
const AI_HISTORY_ID = 'viglet-turing-ai-history-id';
let aiHistoryId = '';
let aiSavedCount = 0;

/**
 * Every filter this block's searches stay inside: the site's scope (scopeFilters, or the
 * sites the visitor picked among them, D303) and the block's own fixed filters (D306), which
 * a visitor never sees as a filter to remove.
 *
 * @param {string[]} extra Filters to search with too, a site among them narrowing the scope.
 */
function blockScope( extra = [] ) {
	return scoped( [ ...( state.fixedFilters || [] ), ...extra ] );
}

/**
 * Whether a filter query is the block's scope rather than one the visitor chose.
 *
 * @param {string} fq A filter query, `<field>:<value>`.
 */
function inScope( fq ) {
	return isScopeFilter( fq ) || ( state.fixedFilters || [] ).includes( fq );
}

/**
 * The filters of a request the visitor chose: neither the block's fixed ones nor the site's
 * scope, except the sites picked in the site facet when they narrow it (D303).
 *
 * @param {string[]} fq A request's filter queries.
 * @return {string[]} The visitor's filters.
 */
function visitorFilters( fq ) {
	const picked = siteSelection( fq );
	return ( fq || [] ).filter( ( f ) =>
		f.startsWith( `${ siteField }:` )
			? picked.includes( f.slice( siteField.length + 1 ) )
			: ! inScope( f )
	);
}

/**
 * Pick or drop a site in the site facet (D303). The SDK's own toggle cannot: the site's
 * scope already holds every site's filter, so adding one changes nothing and removing one
 * would drop it from the scope too. Dropping the last site picked reads every site again.
 *
 * @param {string} filterQuery The site's filter, `site_key:<key>`.
 */
function toggleSite( filterQuery ) {
	const fq = search.getState().request?.fq || blockScope();
	const key = filterQuery.slice( siteField.length + 1 );
	const picked = siteSelection( fq );
	const next = picked.includes( key )
		? picked.filter( ( k ) => k !== key )
		: [ ...picked, key ];
	const rest = fq.filter( ( f ) => ! f.startsWith( `${ siteField }:` ) );
	send( {
		fq: scoped( [
			...next.map( ( k ) => `${ siteField }:${ k }` ),
			...rest,
		] ),
		page: 1,
	} );
}

/**
 * Apply a facet value or remove a filter: a site through toggleSite(), anything else through
 * the SDK.
 *
 * @param {Object} target The value's target: action, field and filterQuery.
 */
function toggle( target ) {
	if (
		siblingSites.length &&
		target.filterQuery?.startsWith( `${ siteField }:` )
	) {
		toggleSite( target.filterQuery );
	} else {
		search.toggleFacet( target );
	}
}

/**
 * The block's scope as a field-to-values map, for Turing's generative calls (nl-filters:
 * Turing T1213): values of one field are alternatives, fields are all required.
 */
function scopeMap() {
	const map = {};
	for ( const fq of blockScope() ) {
		const at = fq.indexOf( ':' );
		const field = fq.slice( 0, at );
		map[ field ] = [ ...( map[ field ] || [] ), fq.slice( at + 1 ) ];
	}
	return map;
}

// Each facet as Turing last described it unfiltered, by field (see facets()).
const facetMemory = new Map();
// The search learnFacets() last asked about, so it asks once per search.
let learning = '';
// How many values a facet shows before "Show more".
const facetValuesShown = 5;

// How long typing must pause before the results follow it.
const instantMs = 300;
// Recent searches live in this browser only and are never sent anywhere.
const recentKey = 'viglet-turing-recent-searches';
const recentMax = 5;

const { state, actions } = store( 'viglet-turing/search', {
	state: {
		// Turing T1460: AI mode reads as a conversation only once one is under way.
		get aiAsked() {
			return state.aiTurns.length > 0;
		},
		// Turing T1476: the composer's field says what it asks, its label kept for screen readers.
		get aiPlaceholder() {
			return state.aiAsked ? state.aiFollowUpLabel : state.aiAskLabel;
		},
		// Before the first question, the ones the Site assistant would offer, as chips.
		get aiStarting() {
			return (
				! state.aiAsked &&
				! state.aiStreaming &&
				( state.aiStarters || [] ).length > 0
			);
		},
		// Compare on a product's card (D200), over the list every block shares (D212).
		get canCompare() {
			return compare.available;
		},
		get compared() {
			return compare.has( getContext().result.productId );
		},
		get compareFull() {
			return compare.full( getContext().result.productId );
		},
		get compareReady() {
			return compare.ready;
		},
		get compareUrl() {
			return compare.url;
		},
		get compareText() {
			return state.compareLabel.replace( '%d', compare.ids.length );
		},
		// A card's cart status, kept by product rather than on the card (D250): the block
		// replaces the cards it rendered on the server once its own search answers, and a
		// status written on the old card would never show.
		cartByProduct: {},
		get resultAdding() {
			return !! state.cartByProduct[ getContext().result.productId ]
				?.adding;
		},
		get resultCartStatus() {
			return (
				state.cartByProduct[ getContext().result.productId ]?.status ||
				''
			);
		},
		// The result's picture again, blurred behind it where its shape leaves the frame
		// empty (style.css), so a portrait photo in a landscape frame is shown whole.
		get resultBackdrop() {
			const { image } = getContext().result;
			return image ? `url(${ JSON.stringify( String( image ) ) })` : '';
		},
		// What the list offers: suggestions for what is typed, or recent searches for an
		// empty box. The part already typed is split off so it can be shown in bold.
		get options() {
			const typed = state.query.trim();
			const source = typed.length > 1 ? state.suggestions : state.recent;
			return source.map( ( text, i ) => {
				const prefix = text
					.toLowerCase()
					.startsWith( typed.toLowerCase() )
					? text.slice( 0, typed.length )
					: '';
				return {
					id: `${ state.listId }-${ i }`,
					text,
					prefix,
					rest: text.slice( prefix.length ),
					active: i === state.active,
				};
			} );
		},
		get isExpanded() {
			return state.open && state.options.length > 0;
		},
		get activeId() {
			return state.isExpanded && state.active >= 0
				? state.options[ state.active ]?.id
				: null;
		},
		get showsRecent() {
			return state.isExpanded && state.query.trim().length < 2;
		},
		get optionsAnnouncement() {
			// Turing T1473: with no list open, what the box last did (cleared the search).
			return state.isExpanded
				? counted( state.optionsLabels, state.options.length )
				: state.boxNote;
		},
		get hasQuery() {
			return '' !== state.query;
		},
		// "Search the whole site" from a scoped block (D306): the same query, no scope.
		get wholeSiteHref() {
			if ( ! state.wholeSiteUrl ) {
				return '';
			}
			const url = new URL( state.wholeSiteUrl, window.location.href );
			if ( state.query.trim() ) {
				url.searchParams.set(
					state.wholeSiteParam || 'q',
					state.query.trim()
				);
			}
			return url.href;
		},
		get hasSpotlights() {
			return state.spotlights.length > 0;
		},
		get hasFacets() {
			return state.facets.length > 0;
		},
		get filtersLabel() {
			return state.applied.length
				? state.filtersLabelN.replace(
						'%d',
						String( state.applied.length )
					)
				: state.filtersLabel0;
		},
		// Read inside a facet's template: whether this one shows all its values.
		get facetExpanded() {
			return state.expanded.includes( getContext().facet.name );
		},
		get itemHidden() {
			return getContext().item.extra && ! state.facetExpanded;
		},
		get moreLabel() {
			return state.facetExpanded
				? state.fewerLabel
				: state.moreValues.replace(
						'%d',
						String( getContext().facet.more )
					);
		},
		get hasPages() {
			return state.pages.length > 1;
		},
		get hasApplied() {
			return state.applied.length > 0;
		},
		// An answer is drawn only with the sources it cites: Turing returning none, or the
		// site having no AI (the stream's error), leaves the panel hidden.
		get showAnswer() {
			return (
				state.answerEnabled &&
				'error' !== state.answerStatus &&
				'' !== state.answer &&
				state.answerSources.length > 0
			);
		},
		// Turing refused the answer with 429 (D332): a line says answers are paused, in place of
		// a panel that would otherwise just stay hidden.
		get showAnswerPaused() {
			return (
				state.answerEnabled &&
				( state.answerPaused || state.answerRateLimited )
			);
		},
		// The line in that place: a spent budget, or asking too often (Turing T1424).
		get answerRefusedLabel() {
			return state.answerRateLimited
				? state.rateLimitedLabel
				: state.pausedLabel;
		},
		get hasSuggested() {
			return state.suggestEnabled && state.suggested.length > 0;
		},
		get answerStreaming() {
			return 'loading' === state.answerStatus;
		},
		// T1258: a finished answer can go on in the page's Site assistant, when there is one.
		get canContinue() {
			return (
				state.assistantHere &&
				state.showAnswer &&
				'success' === state.answerStatus &&
				'' !== answeredQuestion
			);
		},
		// Turing T1404: a finished answer can be researched in depth, from the same question.
		get canGoDeeper() {
			return (
				state.showAnswer &&
				'success' === state.answerStatus &&
				'' !== answeredQuestion &&
				! state.researchOpen
			);
		},
		get researchStreaming() {
			return 'loading' === state.researchStatus;
		},
		// Turing T1442: a research says it is planning until its plan's steps arrive.
		get researchPlanning() {
			return state.researchStreaming && ! state.research.steps.length;
		},
		get researchFailed() {
			return 'error' === state.researchStatus;
		},
		get researchRefusalShown() {
			return 'declined' === state.researchStatus;
		},
		// Turing T1404b: a finished research takes a vote, once.
		get canRateResearch() {
			return 'success' === state.researchStatus && ! state.researchRated;
		},
		get hasResearchTimeline() {
			return state.research.timeline.length > 1;
		},
		get hasResearchUncovered() {
			return state.research.uncovered.length > 0;
		},
		get hasResults() {
			return 'success' === state.status && state.total > 0;
		},
		get hasCorrection() {
			return '' !== state.corrected;
		},
		// A sentence whose every word found nothing, searched again for any of them (D258).
		get hasCloseMatches() {
			return state.closeMatches && state.hasResults;
		},
		// A misspelling that found nothing, searched again as Turing corrected it (D259).
		get hasShowingFor() {
			return '' !== state.showingFor;
		},
		get isLoading() {
			return 'loading' === state.status;
		},
		// Placeholders only for a first search: a later one dims the results it replaces. A
		// sentence being read is still loading for the shopper: its words as typed found
		// nothing and the search its filters make is next, so the placeholders stay through the
		// reading instead of going out between the two searches and coming back (a flicker).
		get showSkeleton() {
			return (
				( state.isLoading || state.readingSentence ) &&
				0 === state.results.length
			);
		},
		// A sentence still being read is not empty yet: its words as typed found nothing,
		// and the filters read from them are about to search again (D262).
		get isEmpty() {
			return (
				'success' === state.status &&
				0 === state.total &&
				! state.readingSentence &&
				! state.typingSentence
			);
		},
		get isError() {
			return 'error' === state.status;
		},
		get wordpressSearchUrl() {
			const url = new URL( state.homeUrl );
			url.searchParams.set( 's', state.query );
			return url.toString();
		},
		get summary() {
			if ( 'error' === state.status ) {
				return state.errorLabel;
			}
			if ( 'success' !== state.status ) {
				return '';
			}
			if ( state.total > 0 ) {
				return counted( state.foundLabels, state.total );
			}
			if ( state.typingSentence ) {
				return '';
			}
			return state.readingSentence ? state.readingLabel : state.noneLabel;
		},
	},
	actions: {
		type( event ) {
			state.query = event.target.value;
			state.boxNote = '';
			state.open = true;
			state.active = -1;
			// A reading of the previous sentence is not one of this one.
			reading = '';
			state.readingSentence = false;
			state.suggested = [];
			window.clearTimeout( instant );
			if ( state.query.trim().length > 1 ) {
				// Suggestions stay inside the block's scope (D318): the site keys it searches
				// and its fixed filters, so a box scoped to events never offers a term only
				// posts hold. Turing answers a scoped autocomplete with terms (T1226); an older
				// one answers it with highlighted titles, so there the box asks as before.
				autocomplete.fetch(
					state.query,
					scopedSuggestions ? { fq: blockScope() } : {}
				);
				// Results follow the typing once it pauses; the SDK drops any answer a
				// newer search has overtaken.
				instant = window.setTimeout(
					() => run( state.query, true ),
					instantMs
				);
			} else {
				autocomplete.clear();
			}
		},
		focus() {
			state.recent = loadRecent();
			state.open = true;
		},
		blur() {
			close();
		},
		// A click on an option must not blur the field first, or the list closes under it.
		keepFocus( event ) {
			event.preventDefault();
		},
		keydown( event ) {
			const count = state.options.length;
			switch ( event.key ) {
				case 'ArrowDown':
					event.preventDefault();
					state.open = true;
					state.active = count ? ( state.active + 1 ) % count : -1;
					break;
				case 'ArrowUp':
					event.preventDefault();
					state.open = true;
					state.active = count
						? ( state.active - 1 + count ) % count
						: -1;
					break;
				case 'Enter':
					if ( state.activeId ) {
						event.preventDefault();
						choose( state.options[ state.active ].text );
					}
					break;
				case 'Escape':
					// Closing the list comes first; only a closed list lets the browser
					// clear the field.
					if ( state.isExpanded ) {
						event.preventDefault();
						close();
					}
					break;
				case 'Delete':
					if (
						event.shiftKey &&
						state.showsRecent &&
						state.activeId
					) {
						event.preventDefault();
						forget( state.options[ state.active ].text );
					}
					break;
			}
		},
		submit( event ) {
			event.preventDefault();
			if ( ! goElsewhere( state.query ) ) {
				choose( state.query );
			}
		},
		pick() {
			const { option } = getContext();
			if ( ! goElsewhere( option.text ) ) {
				choose( option.text );
			}
		},
		// Turing T1473: clearing the box clears the search it drives, and AI mode's thread.
		clear() {
			clearSearch();
			focusInput();
		},
		clearRecent() {
			saveRecent( [] );
			state.recent = [];
			focusInput();
		},
		applyCorrection() {
			state.query = state.corrected;
			run( state.corrected );
		},
		// The visitor meant what they typed: search it as it is, and do not correct it again.
		searchInstead() {
			const original = state.insteadOf;
			keepAsTyped = original;
			state.query = original;
			run( original );
		},
		// The facets re-render from the answer, which would leave the focus nowhere; the
		// search box is where the next step starts. In the drawer the visitor may pick more
		// than one, so the focus stays there.
		toggleFacet() {
			const { item } = getContext();
			toggle( item.target );
			writeUrl( true );
			if ( ! state.drawerOpen ) {
				focusInput();
			}
		},
		toggleMore() {
			const { facet } = getContext();
			state.expanded = state.facetExpanded
				? state.expanded.filter( ( name ) => name !== facet.name )
				: [ ...state.expanded, facet.name ];
		},
		openDrawer() {
			state.drawerOpen = true;
			// The first control in the drawer, once it shows.
			window.requestAnimationFrame( () =>
				document
					.querySelector(
						`#${ state.inputId }-facets summary, #${ state.inputId }-facets input`
					)
					?.focus()
			);
		},
		closeDrawer() {
			state.drawerOpen = false;
			document
				.querySelector( '.viglet-turing-search__filters-toggle' )
				?.focus();
		},
		drawerKeydown( event ) {
			if ( 'Escape' === event.key && state.drawerOpen ) {
				event.preventDefault();
				actions.closeDrawer();
			}
		},
		removeFilter() {
			const { filter } = getContext();
			toggle( filter.target );
			writeUrl( true );
			focusInput();
		},
		toggleCompare() {
			compare.toggle( getContext().result.productId );
		},
		// One of the product through WooCommerce's Store API, which answers why when it cannot
		// (out of stock, say); the page and the results stay as they are.
		async addToCart() {
			const { productId } = getContext().result;
			state.cartByProduct[ productId ] = { adding: true, status: '' };
			const added = await addToCart( productId );
			state.cartByProduct[ productId ] = {
				adding: false,
				status: added.ok
					? state.cartAdded
					: plain( added.message ) || state.cartFailed,
			};
		},
		// The words Turing read as the filter leave the query, so they no longer match as text.
		applySuggestion() {
			const { suggestion } = getContext();
			const fq = search.getState().request?.fq || blockScope();
			state.suggested = state.suggested.filter(
				( s ) => s.fq !== suggestion.fq
			);
			state.query = suggestion.q;
			lastQuery = suggestion.q.trim() || '*';
			clearCorrection();
			send( {
				q: lastQuery,
				fq: fq.includes( suggestion.fq )
					? fq
					: [ ...fq, suggestion.fq ],
				page: 1,
			} );
			writeUrl( true );
			focusInput();
		},
		// The search as it was before the sentence was read: its words back, its filters back.
		undoUnderstood() {
			if ( ! beforeReading ) {
				return;
			}
			const { q, fq } = beforeReading;
			beforeReading = null;
			forgetFallback();
			state.understood = '';
			state.query = '*' === q ? '' : q;
			lastQuery = q;
			clearCorrection();
			send( { q, fq, page: 1 } );
			writeUrl( true );
			focusInput();
		},
		// Turing T1439: the reading the block left out because it found nothing, put back.
		reapplyReading() {
			if ( ! fallback ) {
				return;
			}
			// The fallback stays set, so this search finding nothing is not left out again.
			const { q, fq, understood } = fallback;
			state.withoutReading = '';
			state.understood = understood;
			send( { q, fq, page: 1, populateMetrics: false } );
			writeUrl( true );
		},
		clearFilters() {
			// The SDK's clearAllFilters would drop the site filter too; keep it.
			send( { fq: blockScope(), page: 1 } );
			writeUrl( true );
		},
		retry() {
			send( {} );
		},
		goToPage() {
			const { page } = getContext();
			search.goToPage( page.page );
			writeUrl( true );
			focusInput();
		},
		answerHelpful() {
			answerer?.signal( 'THUMBS_UP' );
			state.answerRated = true;
		},
		answerNotHelpful() {
			answerer?.signal( 'THUMBS_DOWN' );
			state.answerRated = true;
		},
		citationClicked() {
			answerer?.signal( 'CITATION_CLICKED' );
		},
		// Turing T1440: an answer's `[n]` link counts as a citation click, as its source list's do.
		answerCitationClicked( event ) {
			if ( event.target?.closest?.( 'a[data-citation]' ) ) {
				answerer?.signal( 'CITATION_CLICKED' );
			}
		},
		// T1258: the question and the answer become the assistant's first exchange.
		continueInAssistant() {
			window.dispatchEvent(
				new window.CustomEvent( 'viglet-turing:assistant-open', {
					detail: {
						question: answeredQuestion,
						answer: state.answer,
						sources: answeredSources,
					},
				} )
			);
		},
		// Turing T1404: the answer's question as a research, in its own entry of the history.
		goDeeper() {
			research( answeredQuestion, true );
		},
		closeResearch() {
			closeResearch();
			writeResearchUrl( true );
		},
		researchHelpful() {
			rateResearch( 'THUMBS_UP' );
		},
		researchNotHelpful() {
			rateResearch( 'THUMBS_DOWN' );
		},
		// Turing T1427: a research's `[n]` link counts as a citation click, as the answer's do.
		researchCitationClicked( event ) {
			if ( event.target?.closest?.( 'a[data-citation]' ) ) {
				recordResearchSignal( 'CITATION_CLICKED' );
			}
		},
		// AI mode (T1375): the conversation over the query, in its own entry of the history.
		showAi() {
			if ( ! state.aiAvailable || state.aiActive ) {
				return;
			}
			state.aiActive = true;
			writeAiUrl( true );
			if ( ! aiChat.getState().messages.length ) {
				aiAsk( visitorSentence() );
			}
			focusAiQuestion();
		},
		showAll() {
			if ( ! state.aiActive ) {
				return;
			}
			state.aiActive = false;
			writeAiUrl( true );
		},
		// Turing T1471: start over with an empty thread, as the Site assistant's panel does.
		aiRestart() {
			if ( state.aiStreaming ) {
				return;
			}
			aiRestart( { keepQuery: false } );
			state.aiStatus = state.aiRestarted;
			focusAiQuestion();
		},
		// Turing T1472: AI mode's history, kept in this browser only.
		aiHistoryToggle() {
			state.aiHistoryOpen = ! state.aiHistoryOpen;
		},
		aiHistoryOpenEntry() {
			const { entry } = getContext();
			const stored = loadAiHistory().find( ( e ) => e.id === entry.id );
			if ( ! stored || state.aiStreaming ) {
				return;
			}
			state.aiHistoryOpen = false;
			aiRestart( {
				push: true,
				messages: stored.messages,
				historyId: stored.id,
			} );
			state.aiStatus = state.aiHistoryOpened;
			focusAiQuestion();
		},
		aiHistoryDelete() {
			const { entry } = getContext();
			writeAiHistory(
				loadAiHistory().filter( ( e ) => e.id !== entry.id )
			);
		},
		aiHistoryClear() {
			writeAiHistory( [] );
			state.aiHistoryOpen = false;
			state.aiStatus = state.aiHistoryCleared;
		},
		aiType( event ) {
			state.aiQuestion = event.target.value;
		},
		aiAsk( event ) {
			event.preventDefault();
			if ( aiAsk( state.aiQuestion ) ) {
				state.aiQuestion = '';
			}
		},
		aiDropFilter() {
			const { turn, chip } = getContext();
			aiDropFilter( turn, chip.index );
		},
		aiFollowup() {
			aiAsk( getContext().followup );
		},
		// Turing T1460: a first question, chosen from the ones AI mode offers before any.
		aiStart() {
			aiAsk( getContext().starter );
		},
		// A left click, or a middle click opening it in a new tab.
		resultClicked( event ) {
			if ( 'auxclick' === event.type && 1 !== event.button ) {
				return;
			}
			const { result } = getContext();
			trackResultClick(
				{
					documentId: result.id,
					position: result.position,
					term: lastQuery,
				},
				search
			);
		},
		sortBy( event ) {
			state.sort = event.target.value;
			send( { page: 1 } );
			writeUrl( true );
		},
	},
	callbacks: {
		// The answer's Markdown as lists and emphasis (D247), from text nodes, never HTML.
		// Turing T1440: each `[n]` a link to its source, numbered as the source list is.
		renderAnswer() {
			const sources = state.answerSources.length ? answerCitable : [];
			renderMarkdown( getElement().ref, state.answer, ( text ) =>
				citationParts( text, sources )
			);
		},
		// A research section's Markdown and a research's decline, link included (T1404).
		// Turing T1427: each `[n]` a link to source n, once the sources have arrived; T1440:
		// numbered across every section, as the source list is.
		renderResearchSection() {
			const sources = state.research.sources;
			const numbers = citationNumbers(
				state.research.sections.map( ( section ) => section.text ),
				sources
			);
			renderMarkdown(
				getElement().ref,
				getContext().section.text,
				( text ) => citationParts( text, sources, numbers )
			);
		},
		renderResearchDecline() {
			renderMarkdown( getElement().ref, state.researchRefusal );
		},
		// An AI mode answer's Markdown (T1375), the same way.
		// Turing T1440: its `[n]` markers numbered as its source list is.
		renderAiAnswer() {
			const { turn } = getContext();
			renderMarkdown( getElement().ref, turn.answer, ( text ) =>
				citationParts( text, turn.citable )
			);
		},
		// The snippet keeps Turing's highlight: built from text nodes and <mark>, never HTML.
		snippet() {
			const { result } = getContext();
			const { ref } = getElement();
			// A passage's page or section, set apart before it (Turing T1484).
			const label = [];
			if ( result.snippetLabel ) {
				const span = document.createElement( 'span' );
				span.className = 'viglet-turing-search__snippet-label';
				span.textContent = result.snippetLabel;
				label.push( span, document.createTextNode( ' · ' ) );
			}
			ref.replaceChildren(
				...label,
				...result.snippet.map( ( part ) => {
					if ( ! part.mark ) {
						return document.createTextNode( part.text );
					}
					const mark = document.createElement( 'mark' );
					mark.textContent = part.text;
					return mark;
				} )
			);
		},
		init() {
			prerendered = 'success' === state.status;
			search = createSiteSearch( {
				track: true,
				params: { fq: blockScope() },
			} );
			if ( state.answerEnabled ) {
				answerer = createAnswerController( createClient(), {
					site: config.site,
					locale: config.locale,
				} );
				answerer.subscribe( ( s ) => {
					state.answer = s.answer;
					state.answerStatus = s.status;
					state.answerPaused =
						'error' === s.status &&
						isAiPaused( s.error, s.errorProblem );
					if ( state.answerPaused ) {
						reportAiPaused();
					}
					// Turing T1424: asking too often says to wait, in the same line.
					state.answerRateLimited =
						'error' === s.status &&
						isRateLimited( s.error, s.errorProblem );
					// T1261: only what the answer's text cites by its [n] footnotes. Turing
					// fails open to every retrieved document when the text has no marker, and
					// retrieval is wider than the answer; with none cited the panel stays
					// hidden, as the block's setting says. Turing T1431: a text that names
					// none can still get the sources that support it, attributed after it
					// ended; the trace says so, and those are listed as they come.
					// Turing T1440: numbered 1..n in the order the text first cites them.
					const attributed = 'attributed' === s.trace?.citedBy;
					answerCitable = (
						s.citations.length ? s.citations : s.sources
					)
						.map( ( source, i ) => ( {
							...source,
							rank: Number(
								source.rank ?? source.footnote ?? i + 1
							),
						} ) )
						.filter( ( source ) => source.url );
					const cited = citedSources( s.answer, answerCitable, {
						uncited: attributed,
					} );
					answeredSources = cited.map( ( { source } ) => ( {
						sourceId: source.sourceId,
						title: source.title || source.url,
						url: source.url,
					} ) );
					state.answerSources = cited.map(
						( { number, rank, source } ) => ( {
							key: `${ source.url }#${ rank }`,
							rank,
							number,
							title: source.title || source.url,
							url: siteUrl( source.url, source.sourceId ),
							host: hostOf(
								siteUrl( source.url, source.sourceId )
							),
						} )
					);
				} );
			}
			// Whether a Site assistant on the page can continue the answer (T1258): what it
			// said before this block started, then what it says from now on.
			state.assistantHere = !! window.vigletTuringAssistant?.available;
			window.addEventListener( 'viglet-turing:assistant', ( event ) => {
				state.assistantHere = !! event.detail?.available;
			} );
			autocomplete = createSiteAutoComplete();
			client = createClient();
			search.subscribe( sync );
			autocomplete.subscribe( ( s ) => {
				// A Turing older than T1226 answers a scoped autocomplete with document titles,
				// marked up or not, never a term: a word typed alone comes back as several words.
				// Ask unscoped from then on, for this page, and again for what was typed (D318).
				const oneWord = ! /\s/.test( state.query.trim() );
				if (
					scopedSuggestions &&
					s.suggestions.some(
						( t ) =>
							/<\/?[a-z]/i.test( t ) ||
							( oneWord && /\s/.test( t.trim() ) )
					)
				) {
					scopedSuggestions = false;
					state.suggestions = [];
					if ( state.query.trim().length > 1 ) {
						autocomplete.fetch( state.query );
					}
					return;
				}
				state.suggestions = s.suggestions.slice( 0, 8 );
			} );
			baseTitle = document.title;
			const params = new URL( window.location.href ).searchParams;
			// Turing T1480: a browse start lists every document of the scope with the box empty.
			if (
				state.query ||
				state.browse ||
				[ 'fq[]', 'pg', 'sort' ].some( ( key ) => params.has( key ) )
			) {
				readUrl();
				// Once, for the page as opened; Back and Forward do not ask again.
				ask( state.query );
			}
			window.addEventListener( 'popstate', readUrl );
			// Turing T1473: a theme whose own box drives this block clears it from outside; an
			// event naming another block is that block's.
			window.addEventListener( 'viglet-turing:reset', ( event ) => {
				const named = event.detail?.block;
				if ( ! named || named === state.inputId ) {
					clearSearch();
				}
			} );
			if ( state.aiEnabled ) {
				showAiHistory( loadAiHistory() );
				readAiUrl();
				window.addEventListener( 'popstate', readAiUrl );
			}
			if ( state.answerEnabled ) {
				readResearchUrl();
				window.addEventListener( 'popstate', readResearchUrl );
			}
		},
	},
} );

// The page language's plural rule, which picks between a count's forms (D184).
const plurals = new Intl.PluralRules(
	document.documentElement.lang || undefined
);

/**
 * A count in words: the form for one or for more, as the page's language counts.
 *
 * @param {{one: string, other: string}} labels Both forms, each with `%d`.
 * @param {number}                       n      The count.
 */
function counted( labels, n ) {
	const form = 'one' === plurals.select( n ) ? labels.one : labels.other;
	return form.replace( '%d', String( n ) );
}

/**
 * Close the list and forget which option was active.
 */
function close() {
	state.open = false;
	state.active = -1;
}

/**
 * Research a question in depth (Turing T1404) and open the view that streams it: the steps,
 * then the cited sections, the dated sources and what the sources don't cover, inside the
 * site's scope (D303). A question no document answers shows the decline, as the assistant does.
 *
 * @param {string}  question The question.
 * @param {boolean} push     A new history entry (the visitor's click) rather than a replacement.
 */
function research( question, push ) {
	const asked = String( question || '' ).trim();
	if ( ! asked ) {
		return;
	}
	if ( ! researcher ) {
		researcher = createResearchController( createClient(), {
			site: config.site,
			locale: config.locale,
		} );
		researcher.subscribe( ( s ) => {
			state.researchStatus = s.status;
			state.researchRefusal = s.declined || '';
			state.research = researchView( s );
		} );
	}
	state.researchOpen = true;
	state.researchAsked = asked;
	state.researchRated = false;
	researchId = `research-${ Date.now().toString( 36 ) }`;
	if ( push ) {
		writeResearchUrl( true );
	}
	researcher.ask( asked, { locale: config.locale, filters: siteFilters } );
}

/**
 * Record the visitor's vote on the research with the answer signals (Turing T1404b), under
 * an id of its own, so the site's self-tuning reads it apart from an answer's.
 *
 * @param {string} signal `THUMBS_UP` or `THUMBS_DOWN`.
 */
function rateResearch( signal ) {
	recordResearchSignal( signal );
	state.researchRated = true;
}

/**
 * Record a signal on the open research with the answer signals, under the research's id.
 *
 * @param {string} signal `THUMBS_UP`, `THUMBS_DOWN` or `CITATION_CLICKED`.
 */
function recordResearchSignal( signal ) {
	void recordAnswerSignal( createClient(), config.site, {
		signal,
		conversationId: researchId,
		query: state.researchAsked,
	} );
}

/**
 * Close the research view and stop a research still streaming.
 */
function closeResearch() {
	researcher?.stop();
	state.researchOpen = false;
	state.researchAsked = '';
}

/**
 * Keep the open research in the address bar (`?research=`), or take it out once closed.
 *
 * @param {boolean} push A new history entry rather than a replacement.
 */
function writeResearchUrl( push ) {
	const url = new URL( window.location.href );
	url.searchParams.delete( researchParam );
	if ( state.researchOpen ) {
		url.searchParams.set( researchParam, state.researchAsked );
	}
	if ( url.href !== window.location.href ) {
		window.history[ push ? 'pushState' : 'replaceState' ]( null, '', url );
	}
}

/**
 * Open the research the address bar names, on load (a shared link) and on Back and Forward.
 */
function readResearchUrl() {
	const asked = (
		new URL( window.location.href ).searchParams.get( researchParam ) || ''
	).trim();
	if ( ! asked ) {
		if ( state.researchOpen ) {
			closeResearch();
		}
		return;
	}
	if ( asked !== state.researchAsked ) {
		research( asked, false );
	}
}

/**
 * Ask Turing for a grounded answer to a question the visitor settled on, or clear the
 * panel for a query that is not one. Never while typing: each answer is an LLM call.
 *
 * @param {string} query What the visitor searched for.
 */
function ask( query ) {
	void suggestFilters( query );
	if ( ! answerer ) {
		return;
	}
	state.answerRated = false;
	if ( isQuestion( query ) ) {
		answeredQuestion = query.trim();
		answerer.ask( answeredQuestion, { locale: config.locale } );
	} else {
		answeredQuestion = '';
		answerer.reset();
	}
}

// Words that name a period, in the languages the plugin ships (en, pt_BR): backward, forward
// (D324) and the months.
const dateWords =
	/(?<![\p{L}\p{N}])(\d{4}|today|yesterday|tomorrow|tonight|weekend|week|month|year|ago|since|last|next|upcoming|hoje|ontem|amanh[aã]|semana|m[eê]s|ano|desde|passad[oa]|[uú]ltim[oa]s?|pr[oó]xim[oa]s?|january|february|march|april|may|june|july|august|september|october|november|december|janeiro|fevereiro|mar[cç]o|abril|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro)(?![\p{L}\p{N}])/iu;

/**
 * Whether a query reads as a sentence that may name filters rather than a lookup: a
 * question, three words or more, or a word that names a period or a post type.
 *
 * @param {string} query What the visitor searched for.
 */
function readsAsSentence( query ) {
	const words = query.toLowerCase().split( /\s+/ ).filter( Boolean );
	const types = Object.values( state.typeLabels ).map( ( label ) =>
		String( label ).toLowerCase()
	);
	return (
		isQuestion( query ) ||
		words.length >= 3 ||
		dateWords.test( query ) ||
		words.some(
			( word ) =>
				types.includes( word ) ||
				types.includes( word.replace( /s$/, '' ) )
		)
	);
}

/**
 * Ask Turing which filters a sentence names (nl-filters, D170) and offer them as chips: only
 * the ones it checked against the site's values, on a field the visitor can filter by, and
 * not already applied. Never while typing and never applied here: each reading is an LLM call,
 * and a guess is the visitor's to take. The results do not wait for it.
 *
 * @param {string} query What the visitor searched for.
 */
async function suggestFilters( query ) {
	const text = query.trim();
	// Only a reading that applies itself replaces the search the visitor sees.
	state.readingSentence =
		state.suggestEnabled &&
		state.applyEnabled &&
		'*' !== text &&
		readsAsSentence( text );
	try {
		await readFilters( text );
	} finally {
		if ( reading === text ) {
			state.readingSentence = false;
			// Read as no filters: the words as typed, which found nothing, are the search (D258).
			relaxSentence();
		}
	}
}

/**
 * The reading itself, for suggestFilters.
 *
 * @param {string} text The sentence, trimmed.
 */
async function readFilters( text ) {
	reading = text;
	state.suggested = [];
	state.understood = '';
	beforeReading = null;
	forgetFallback();
	if ( ! state.suggestEnabled || '*' === text || ! readsAsSentence( text ) ) {
		return;
	}
	let answer = readings.get( text );
	if ( ! answer ) {
		try {
			// The SDK's postNlFilters is not published yet; this is its request (T1085).
			answer = await client.post(
				`/sn/${ encodeURIComponent( config.site ) }/nl-filters`,
				// Values checked against this site's documents only (D287, T1213).
				{ text, locale: config.locale, filters: scopeMap() },
				{ csrf: false }
			);
		} catch ( error ) {
			// No reading is not an error the visitor needs to see; a spent AI budget is the
			// server's to know (D332), and the search goes on as typed.
			answer = null;
			if ( isAiPaused( error ) ) {
				reportAiPaused();
			}
		}
		// Each reading is an LLM call: the same sentence again, in this page, is not another.
		if ( answer?.available ) {
			readings.set( text, answer );
		}
	}
	// A newer search overtook this one.
	if ( reading !== text ) {
		return;
	}
	const applied = search.getState().request?.fq || [];
	let q = text;
	let fqs = [];
	// No language model in Turing leaves the price, which is read in code below.
	if ( answer?.available ) {
		const grounded = new Set(
			( answer.filters || [] )
				.filter( ( filter ) => filter.grounded )
				.map( ( filter ) => filter.field )
		);
		q = answer.q || '';
		fqs = ( answer.fq || [] ).filter( ( fq ) => {
			const field = fq.split( ':' )[ 0 ];
			return (
				grounded.has( field ) &&
				filterable( field ) &&
				! applied.includes( fq )
			);
		} );
		q = keptWords( text, q, answer.filters || [], fqs );
	}
	const size = await readSize( text );
	if ( reading !== text ) {
		return;
	}
	if (
		size &&
		! applied.includes( size.fq ) &&
		! fqs.some( ( fq ) => fq.startsWith( `${ size.field }:` ) )
	) {
		fqs.push( size.fq );
		q = q.replace( size.words, ' ' ).replace( /\s+/g, ' ' ).trim();
	}
	const price = readPrice( text );
	if (
		price &&
		! applied.includes( price.fq ) &&
		! fqs.some( ( fq ) => fq.startsWith( `${ state.priceField }:` ) )
	) {
		fqs.push( price.fq );
		q = q.replace( price.words, ' ' ).replace( /\s+/g, ' ' ).trim();
	}
	// A period (D324), on the date Turing did not already read one for.
	const period = readPeriod( text );
	if (
		period &&
		! applied.includes( period.fq ) &&
		! fqs.some(
			( fq ) =>
				fq.startsWith( `${ period.field }:` ) ||
				fq.startsWith( `${ period.field }_range:` )
		)
	) {
		fqs.push( period.fq );
		q = q.replace( period.words, ' ' ).replace( /\s+/g, ' ' ).trim();
	}
	if ( ! fqs.length ) {
		countAsTyped( text );
		return;
	}
	uncounted = '';
	answerUnderstood( text );
	if ( state.applyEnabled ) {
		applyReading( q, fqs );
		return;
	}
	state.suggested = fqs.map( ( fq ) => ( {
		fq,
		q,
		label: filterLabel( fq ),
	} ) );
}

/**
 * The words a reading leaves to search (D285). Turing's `q` is the sentence without the words of
 * every filter it read, the ones this block drops included: a price it reads as "400" out of
 * "under $400" leaves "under $", and the block's own price reader then finds no "under $400" in
 * it to remove. So when a filter that took words is dropped, the query is the typed sentence
 * without the words of the filters kept; otherwise Turing's `q` stands.
 *
 * @param {string}   text    The sentence, trimmed.
 * @param {string}   q       Turing's query without the filters' words.
 * @param {Object[]} filters Turing's filters, each with the `sourceWords` it was read from.
 * @param {string[]} kept    The filter queries this block applies.
 */
function keptWords( text, q, filters, kept ) {
	const keptFields = new Set( kept.map( ( fq ) => fq.split( ':' )[ 0 ] ) );
	const dropsWords = filters.some(
		( filter ) =>
			! keptFields.has( filter.field ) &&
			( filter.sourceWords || [] ).length
	);
	if ( ! dropsWords ) {
		return q;
	}
	return filters
		.filter( ( filter ) => keptFields.has( filter.field ) )
		.flatMap( ( filter ) => filter.sourceWords || [] )
		.reduce(
			( rest, word ) =>
				rest.replace(
					new RegExp(
						`(?<![\\p{L}\\p{N}])${ word.replace(
							/[.*+?^${}()|[\]\\]/g,
							'\\$&'
						) }(?![\\p{L}\\p{N}])`,
						'iu'
					),
					' '
				),
			text
		)
		.replace( /\s+/g, ' ' )
		.trim();
}

/**
 * A sentence searched uncounted that no filter was read from is the search the shopper made:
 * send it again, counted (D267). The echoed request carries no `populateMetrics`.
 *
 * @param {string} text The sentence, trimmed.
 */
function countAsTyped( text ) {
	if ( uncounted !== text ) {
		return;
	}
	uncounted = '';
	send( {} );
}

/**
 * Answer a sentence filters were read from (D260): it is about a need, whatever its length, so
 * "rain jacket under $400" is answered as "a rain jacket under $400" is. ask() left it alone
 * when it ran short of a question's five words; the five-word rule stays for a query nothing
 * was read from. The sentence is asked as typed, with the words the filters came from.
 *
 * @param {string} text The sentence, trimmed.
 */
function answerUnderstood( text ) {
	if ( answerer && ! isQuestion( text ) ) {
		answeredQuestion = text;
		answerer.ask( text, { locale: config.locale } );
	}
}

/**
 * Apply what a sentence was read as (D199): its filters on, the words they came from out of
 * the query, and a line saying so, built from the filters themselves and never from model
 * prose. Undo puts back the search as it was.
 *
 * @param {string}   q   The query without the words the filters were read from.
 * @param {string[]} fqs The filters to apply.
 */
function applyReading( q, fqs ) {
	const request = search.getState().request || {};
	const fq = request.fq || blockScope();
	beforeReading = { q: request.q || lastQuery || '*', fq };
	state.understood = state.understoodText.replace(
		'%s',
		fqs.map( filterLabel ).join( ', ' )
	);
	state.query = q;
	lastQuery = q || '*';
	clearCorrection();
	send( { q: lastQuery, fq: [ ...fq, ...fqs ], page: 1 } );
	writeUrl( true );
}

// "size M", "tamanho 42", "tam. G": the word, then a short value.
const sizeWords = /\b(?:size|tamanho|tam\.?)\s+([\p{L}\d]{1,4})\b/iu;
// Every facet value the site has, asked for once per page (see readSize()).
let siteFacets = null;

/**
 * Every value of every facet this site's documents have, from one unfiltered search: what a
 * size read in code is checked against.
 *
 * @return {Promise<Object[]>} Turing's facets, with their items.
 */
function allFacets() {
	siteFacets ??= new Promise( ( resolve ) => {
		const probe = createSiteSearch();
		const unsubscribe = probe.subscribe( ( s ) => {
			if ( 'success' !== s.status && 'error' !== s.status ) {
				return;
			}
			unsubscribe?.();
			resolve( s.structured?.facets || [] );
		} );
		probe.searchRequest( {
			locale: config.locale,
			q: '*',
			fq: blockScope(),
			page: 1,
		} );
	} );
	return siteFacets;
}

/**
 * The size a sentence names, read in code (D199) and grounded: "size M" filters only when M
 * is a value of a size facet this site has, so nothing is invented and an unknown size sets
 * nothing. A size facet is one the mapping declares whose field or name says size.
 *
 * @param {string} text The visitor's sentence.
 * @return {Promise<{field: string, fq: string, words: string}|null>} The filter, its field,
 *                                                                     and the words it came from.
 */
async function readSize( text ) {
	const match = text.match( sizeWords );
	const fields = ( config.facets || [] )
		.filter(
			( facet ) =>
				! facet.range &&
				/size|tamanho/i.test( `${ facet.field } ${ facet.label }` )
		)
		.map( ( facet ) => facet.field );
	if ( ! match || ! fields.length ) {
		return null;
	}
	const wanted = match[ 1 ].toLowerCase();
	for ( const facet of await allFacets() ) {
		if ( ! fields.includes( facet.name ) ) {
			continue;
		}
		const item = ( facet.items || [] ).find(
			( i ) => String( i.label ).toLowerCase() === wanted
		);
		if ( item?.filterQuery ) {
			return {
				field: facet.name,
				fq: item.filterQuery,
				words: match[ 0 ],
			};
		}
	}
	return null;
}

// An amount: a currency sign or word, a number written either way ("1.200,50" or "1,200.50").
const amount =
	'(?:(R\\$|US\\$|\\$|€|£)\\s*)?(\\d{1,3}(?:[.,\\s]\\d{3})+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)(\\s*(?:reais|real|dólares|dolares|dollars?|euros?|bucks))?';
// How a sentence bounds a price, in the languages the plugin ships (en, pt_BR). Between comes
// first, since "from 100 to 300" would otherwise read as "from 100".
const priceBounds = [
	[
		'between',
		new RegExp(
			`\\b(?:between|entre|from|de)\\s+${ amount }\\s+(?:and|to|e|a|até)\\s+${ amount }`,
			'iu'
		),
	],
	[
		'max',
		new RegExp(
			`\\b(?:under|below|less than|up to|at most|cheaper than|até|abaixo de|menos de|no máximo|por até|por menos de)\\s+${ amount }`,
			'iu'
		),
	],
	[
		'min',
		new RegExp(
			`\\b(?:over|above|more than|at least|acima de|mais de|a partir de|pelo menos|no mínimo)\\s+${ amount }`,
			'iu'
		),
	],
];

/**
 * A number as the sentence wrote it: the last separator followed by one or two digits is the
 * decimal point, the others group thousands.
 *
 * @param {string} written The number, e.g. "1.200,50".
 * @return {number} Its value.
 */
function writtenNumber( written ) {
	const compact = written.replace( /\s/g, '' );
	const decimal = compact.match( /[.,](\d{1,2})$/ );
	const whole = (
		decimal ? compact.slice( 0, decimal.index ) : compact
	).replace( /[.,]/g, '' );
	return Number( decimal ? `${ whole }.${ decimal[ 1 ] }` : whole );
}

/**
 * The price a sentence names, read in code (D199), so it filters whether or not Turing has a
 * language model: "under R$400", "entre 100 e 300 reais", "over $50". Only on a site that
 * indexes the shop's price, and only an amount marked as money (a sign or a currency word), so
 * "under 2 kg" is not read as one.
 *
 * @param {string} text The visitor's sentence.
 * @return {{fq: string, words: string}|null} The filter, and the words it was read from.
 */
function readPrice( text ) {
	if ( ! state.priceField ) {
		return null;
	}
	for ( const [ kind, pattern ] of priceBounds ) {
		const match = text.match( pattern );
		if ( ! match ) {
			continue;
		}
		const money = match.slice( 1 );
		// Each amount is three groups: sign, number, currency word.
		const marked = [ 0, 3 ].some( ( i ) => money[ i ] || money[ i + 2 ] );
		if ( ! marked ) {
			continue;
		}
		const first = writtenNumber( money[ 1 ] );
		const second = 'between' === kind ? writtenNumber( money[ 4 ] ) : first;
		const ranges = {
			between: [ Math.min( first, second ), Math.max( first, second ) ],
			max: [ '*', first ],
			min: [ first, '*' ],
		};
		const range = ranges[ kind ];
		return {
			fq: `${ state.priceField }:[${ range[ 0 ] } TO ${ range[ 1 ] }]`,
			words: match[ 0 ],
		};
	}
	return null;
}

// The months, each language's names in calendar order (en, pt_BR).
const monthNames = [
	[ 'january', 'janeiro' ],
	[ 'february', 'fevereiro' ],
	[ 'march', 'março', 'marco' ],
	[ 'april', 'abril' ],
	[ 'may', 'maio' ],
	[ 'june', 'junho' ],
	[ 'july', 'julho' ],
	[ 'august', 'agosto' ],
	[ 'september', 'setembro' ],
	[ 'october', 'outubro' ],
	[ 'november', 'novembro' ],
	[ 'december', 'dezembro' ],
];
// A month's name alone is a period, except where the word is also a verb ("may I…", "march
// on"): those need "in", "em", "de", "during" before them or a year after.
const verbMonths = [ 'may', 'march', 'marco' ];
const monthPattern = new RegExp(
	`(?<![\\p{L}\\p{N}])(?:(in|em|de|during|durante|for|para)\\s+)?(${ monthNames
		.flat()
		.join( '|' ) })(?:\\s+(?:de\\s+|of\\s+)?(\\d{4}))?(?![\\p{L}\\p{N}])`,
	'iu'
);
// Relative periods, as [pattern, start offset, end offset, unit] from the start of today: a
// day unit counts days, a month unit counts calendar months from the first of this one.
const relativePeriods = [
	[ /\b(?:today|tonight|hoje)\b/iu, 0, 1, 'day' ],
	[ /(?<![\p{L}])(?:tomorrow|amanh[aã])(?![\p{L}])/iu, 1, 2, 'day' ],
	[
		/(?<![\p{L}])(?:next week|pr[oó]xima semana|semana que vem)(?![\p{L}])/iu,
		7,
		14,
		'day',
	],
	[
		/(?<![\p{L}])(?:this week|esta semana|essa semana|nesta semana|nessa semana)(?![\p{L}])/iu,
		0,
		7,
		'day',
	],
	[
		/(?<![\p{L}])(?:next month|pr[oó]ximo m[eê]s|m[eê]s que vem)(?![\p{L}])/iu,
		1,
		2,
		'month',
	],
	[
		/(?<![\p{L}])(?:this month|este m[eê]s|esse m[eê]s|neste m[eê]s|nesse m[eê]s)(?![\p{L}])/iu,
		0,
		1,
		'month',
	],
];

/**
 * The date filter on the site's dates for the days from `start` up to, not including, `end`:
 * day-only dates are indexed at midnight UTC, so the bounds are calendar days in UTC, the end
 * the last second of the period's last day.
 *
 * @param {string} field A DATE field.
 * @param {Date}   start The first day, local.
 * @param {Date}   end   The day after the last, local.
 * @return {string} The filter query.
 */
function dayRange( field, start, end ) {
	const day = ( d ) =>
		`${ d.getFullYear() }-${ String( d.getMonth() + 1 ).padStart(
			2,
			'0'
		) }-${ String( d.getDate() ).padStart( 2, '0' ) }`;
	const last = new Date( end );
	last.setDate( last.getDate() - 1 );
	return `${ field }:[${ day( start ) }T00:00:00Z TO ${ day(
		last
	) }T23:59:59Z]`;
}

/**
 * The period a sentence names, read in code (D324) so an agenda filters by when whether or not
 * Turing has a language model: "em novembro", "next week", "amanhã", "this month". It filters
 * the date the mapping gives a period facet, an agenda's first (D307); a month with no year is
 * the next one to come on an agenda and the last one gone on past dates.
 *
 * @param {string} text  The visitor's sentence.
 * @param {Date}   [now] Today, for tests.
 * @return {{field: string, fq: string, words: string}|null} The filter, its field, and the words it was read from.
 */
function readPeriod( text, now = new Date() ) {
	const dates = ( config.facets || [] ).filter(
		( facet ) => facet.range && 'DATE' === facet.type
	);
	const facet =
		dates.find( ( f ) => 'agenda' === f.periods ) || dates[ 0 ] || null;
	if ( ! facet ) {
		return null;
	}
	const field = facet.field.replace( /_range$/, '' );
	const today = new Date( now.getFullYear(), now.getMonth(), now.getDate() );
	for ( const [ pattern, from, to, unit ] of relativePeriods ) {
		const match = text.match( pattern );
		if ( ! match ) {
			continue;
		}
		const at = ( offset ) =>
			'day' === unit
				? new Date(
						today.getFullYear(),
						today.getMonth(),
						today.getDate() + offset
					)
				: new Date( today.getFullYear(), today.getMonth() + offset, 1 );
		return {
			field,
			fq: dayRange( field, at( from ), at( to ) ),
			words: match[ 0 ],
		};
	}
	const month = text.match( monthPattern );
	if ( ! month ) {
		return null;
	}
	const name = month[ 2 ].toLowerCase();
	if ( verbMonths.includes( name ) && ! month[ 1 ] && ! month[ 3 ] ) {
		return null;
	}
	const index = monthNames.findIndex( ( names ) => names.includes( name ) );
	let year = month[ 3 ] ? Number( month[ 3 ] ) : today.getFullYear();
	if ( ! month[ 3 ] ) {
		const agenda = 'agenda' === facet.periods;
		if ( agenda && index < today.getMonth() ) {
			year++;
		} else if ( ! agenda && index > today.getMonth() ) {
			year--;
		}
	}
	return {
		field,
		fq: dayRange(
			field,
			new Date( year, index, 1 ),
			new Date( year, index + 1, 1 )
		),
		words: month[ 0 ],
	};
}

/**
 * Whether the visitor can see a filter on this field: a facet the mapping declares, or one of
 * the core fields the block names (type, publication date).
 *
 * @param {string} field A Turing field.
 */
function filterable( field ) {
	return (
		( config.facets || [] ).some( ( f ) => f.field === field ) ||
		field in state.fieldLabels
	);
}

/**
 * A filter query as a chip reads it: "Seats: 40", "Type: Post", "Published: Jan 1, 2026 – Oct
 * 26, 2026".
 *
 * @param {string} fq A filter query, `field:value`.
 */
function filterLabel( fq ) {
	const [ field, ...rest ] = fq.split( ':' );
	const value = rest.join( ':' ).replace( /^"|"$/g, '' );
	return `${ facetLabel( field ) }: ${ readable( field, value ) }`;
}

/**
 * A filter's value in words: a post type by its name, a range by its bounds, a date by the
 * page's date format.
 *
 * @param {string} field A Turing field.
 * @param {string} value The value, as the filter query spells it.
 */
function readable( field, value ) {
	if ( 'type' === field ) {
		return state.typeLabels[ value ] || value;
	}
	if ( siteField === field ) {
		return siteLabel( value ) || value;
	}
	const range = value.match( /^[[{](\S+) TO (\S+)[\]}]$/ );
	if ( ! range ) {
		return value;
	}
	const bound = ( b ) => {
		const at = /^\d{4}-\d{2}-\d{2}/.test( b ) ? new Date( b ) : null;
		return at && ! isNaN( at ) ? boundFormat.format( at ) : b;
	};
	const [ , from, to ] = range;
	if ( '*' === from ) {
		return `≤ ${ bound( to ) }`;
	}
	if ( '*' === to ) {
		return `≥ ${ bound( from ) }`;
	}
	return `${ bound( from ) } – ${ bound( to ) }`;
}

/**
 * A block with no results of its own (D208) sends the query to the full search page, kept as
 * a recent search like any other.
 *
 * @param {string} query The query.
 * @return {boolean} Whether the page is leaving for the search page.
 */
function goElsewhere( query ) {
	// A block with results of its own carries no context at all.
	const elsewhere = getContext()?.elsewhere;
	if ( ! elsewhere?.url || ! query.trim() ) {
		return false;
	}
	saveRecent(
		[
			query.trim(),
			...loadRecent().filter( ( q ) => q !== query.trim() ),
		].slice( 0, recentMax )
	);
	const url = new URL( elsewhere.url, window.location.href );
	url.searchParams.set( elsewhere.param || 'q', query.trim() );
	// The block's scope goes along as the context of the search, never as a filter (D306).
	( state.fixedFilters || [] ).forEach( ( filter ) =>
		url.searchParams.append( 'scope[]', filter )
	);
	window.location.assign( url.href );
	return true;
}

/**
 * Search for what the visitor settled on (submitted, or picked from the list) and remember
 * it as a recent search.
 *
 * @param {string} query The query.
 */
function choose( query ) {
	ask( query );
	window.clearTimeout( instant );
	state.query = query;
	autocomplete.clear();
	close();
	if ( query.trim() && '*' !== query.trim() ) {
		state.recent = [
			query.trim(),
			...loadRecent().filter( ( q ) => q !== query.trim() ),
		].slice( 0, recentMax );
		saveRecent( state.recent );
	}
	run( query );
	// In AI mode a new search is a new conversation (T1375), with an address of its own, and
	// one on Turing's side too (T1471).
	if ( state.aiActive && query.trim() ) {
		aiRestart( { keepQuery: true, push: true } );
		aiAsk( query );
	}
}

/**
 * Drop one recent search.
 *
 * @param {string} query The search to forget.
 */
function forget( query ) {
	state.recent = loadRecent().filter( ( q ) => q !== query );
	saveRecent( state.recent );
	state.active = Math.min( state.active, state.recent.length - 1 );
}

/**
 * The recent searches this browser kept; none where storage is blocked.
 *
 * @return {string[]} Newest first.
 */
function loadRecent() {
	try {
		const kept = JSON.parse( window.localStorage.getItem( recentKey ) );
		return Array.isArray( kept ) ? kept.filter( Boolean ) : [];
	} catch {
		return [];
	}
}

/**
 * Keep the recent searches in this browser.
 *
 * @param {string[]} queries Newest first.
 */
function saveRecent( queries ) {
	try {
		window.localStorage.setItem( recentKey, JSON.stringify( queries ) );
	} catch {
		// Storage blocked: the list lasts as long as the page.
	}
}

/**
 * Put the focus back in the search box, without opening the list the focus would.
 */
function focusInput() {
	document.getElementById( state.inputId )?.focus();
	close();
}

/**
 * Forget a correction: the "Did you mean" offer, and the notice of a corrected search unless
 * this is that search itself. A new search is no longer close matches either (D258).
 */
function clearCorrection() {
	state.corrected = '';
	state.closeMatches = false;
	if ( ! correcting ) {
		state.showingFor = '';
		state.insteadOf = '';
	}
}

/**
 * Turing's correction of the last search (D259). A search that found nothing is searched again
 * as corrected, and says so, as a shop does: an empty page for a typo loses the shopper. One that
 * found something only offers it, as before; and one the visitor asked for as typed is left alone.
 *
 * @param {string} corrected The corrected query.
 */
function offerCorrection( corrected ) {
	// The corrected search re-reads the answer it replaces while it loads: that correction is
	// the one already being searched, not a new one.
	if (
		! corrected ||
		correcting ||
		corrected === lastQuery ||
		corrected === fruitless
	) {
		return;
	}
	// A search made while the visitor is still typing is no search they settled on: correcting
	// it would replace the words under their fingers. Only a settled one is corrected or offered.
	if ( 'instant' === search.getState().request?.mode ) {
		return;
	}
	const original = lastQuery;
	// A sentence is no typo: its words as typed finding nothing is expected, its filters are read
	// instead, and Turing's spelling of it ("corrected" R$ 2.200 to r$ 2.100, T1199) is not what
	// the shopper meant. It is never searched as corrected, and offered only when no filter was
	// read from it.
	if ( readsAsSentence( original ) ) {
		if ( ! state.readingSentence && '' === state.understood ) {
			state.corrected = corrected;
		}
		return;
	}
	if ( state.total > 0 || keepAsTyped === original ) {
		state.corrected = corrected;
		return;
	}
	correcting = true;
	state.showingFor = corrected;
	state.insteadOf = original;
	state.query = corrected;
	run( corrected );
	correcting = false;
}

/**
 * Search, and keep the query in the address bar so the page can be shared or reloaded.
 *
 * @param {string}  query  What to search for; empty searches everything.
 * @param {boolean} prefix Whether the last word is still being typed: sent as Turing's
 *                         instant mode (T1120), it matches as a prefix ("work" finds
 *                         "workshop") and stays out of the site's search log.
 */
function run( query, prefix = false ) {
	const typed = query.trim();
	lastQuery = typed || '*';
	clearCorrection();
	send( {
		q: lastQuery,
		mode: prefix ? 'instant' : 'standard',
		page: 1,
		...( prefix ? {} : provisional( lastQuery ) ),
	} );
	// A search the visitor settled on is a step Back returns to; typing is not.
	writeUrl( ! prefix );
}

/**
 * A sentence the block is about to read and refine (D199) is searched first uncounted (D267):
 * its words as typed usually find nothing, and counted they would list a failed search in the
 * shop's insights for a shopper the refined search answered. Turing keeps `populateMetrics:
 * false` off the request it echoes (T1200), so the refined search is counted. When nothing
 * is read, readFilters() sends the search as typed again, counted.
 *
 * @param {string} query What is about to be searched.
 * @return {Object} The request fields to add: none for a search that is counted.
 */
function provisional( query ) {
	if (
		! state.suggestEnabled ||
		! state.applyEnabled ||
		'*' === query ||
		! readsAsSentence( query )
	) {
		return {};
	}
	uncounted = query;
	return { populateMetrics: false };
}

/**
 * Search with these changes to the current request, keeping its filters, sort and page
 * size. Only run() searches as the visitor types: anything else is a standard search, so a
 * filter or a page after a pause in the typing is logged like any other.
 *
 * @param {Object} changes Fields of the structured request.
 */
function send( changes ) {
	// The controller keeps a provisional search's `populateMetrics: false` on its own copy of the
	// request (Turing never echoes it, T1200): a search built from that copy is counted unless it
	// asks not to be (D267). After a clear (Turing T1473) the next search starts from the
	// block's scope alone: no filter, page or sort the cleared one had.
	const { populateMetrics, origin, relaxNoResults, ...request } = cleared
		? { fq: [ ...blockScope() ] }
		: search.getState().request || {};
	cleared = false;
	const next = {
		locale: config.locale,
		...request,
		rows: state.perPage,
		sort: state.sort,
		mode: 'standard',
		...changes,
	};
	// The site's own search (T1388), a 404's say, says where it came from while its query is
	// still the one the site gave; once the visitor types, the search is theirs.
	if ( state.origin && next.q === state.initialQuery ) {
		next.origin = state.origin;
	}
	// A visitor sent here from a sibling site's search (`from`, Turing T1410) sees that site's
	// documents first among equals, on every page of the search; nothing is filtered out. The
	// address keeps `from`, so a reload or a shared link ranks the same.
	const prefer = preferenceFrom(
		new URL( window.location.href ).searchParams.get( fromParam )
	);
	if ( prefer.length ) {
		next.prefer = prefer;
	} else {
		delete next.prefer;
	}
	// A counted sentence asks Turing for its close matches itself (T1396): one request, logged
	// as typed with the count the visitor is shown, where the block's own retry, uncounted,
	// left the zero before it in the insights. A Turing without it answers as before, and the
	// block relaxes the sentence itself (relaxSentence).
	if (
		'standard' === next.mode &&
		false !== next.populateMetrics &&
		'*' !== next.q &&
		readsAsSentence( String( next.q || '' ) )
	) {
		next.relaxNoResults = true;
	}
	search.searchRequest( next );
}

/**
 * Put the whole search in the address bar, so it can be shared, reloaded and gone back to:
 * the query as typed, the filters (the site's own left out), the page and the sort. The page
 * is pg, since WordPress reads page as a page of the post the block sits in.
 *
 * @param {boolean} push A new history entry (a deliberate step) rather than a replacement.
 */
function writeUrl( push ) {
	const request = search.getState().request || {};
	const url = new URL( window.location.href );
	// The theme's query (T1368) stays out of an address bar that has none, so a 404 keeps its
	// address, until the visitor takes a step of their own.
	if (
		! push &&
		state.initialQuery &&
		state.query === state.initialQuery &&
		! url.searchParams.has( 'q' ) &&
		! url.searchParams.has( 's' )
	) {
		retitle();
		return;
	}
	[ 'q', 's', 'fq[]', 'pg', 'sort', 'asked' ].forEach( ( key ) =>
		url.searchParams.delete( key )
	);
	url.searchParams.set( 'q', state.query );
	const asked = visitorSentence();
	if ( asked.trim() && asked !== state.query ) {
		url.searchParams.set( 'asked', asked );
	}
	visitorFilters( request.fq ).forEach( ( fq ) =>
		url.searchParams.append( 'fq[]', fq )
	);
	if ( Number( request.page ) > 1 ) {
		url.searchParams.set( 'pg', String( request.page ) );
	}
	if ( 'relevance' !== state.sort ) {
		url.searchParams.set( 'sort', state.sort );
	}
	if ( url.href !== window.location.href ) {
		window.history[ push ? 'pushState' : 'replaceState' ]( null, '', url );
	}
	retitle();
}

/**
 * Search for what the address bar says: on load, and on Back and Forward.
 */
function readUrl() {
	const params = new URL( window.location.href ).searchParams;
	// With no query of its own, the address bar leaves the one the theme gave the server (a
	// 404's words, T1368), on load and on Back to the first entry, rather than searching `*`.
	state.query =
		params.get( 'q' ) ?? params.get( 's' ) ?? ( state.initialQuery || '' );
	addressAsked = params.get( 'asked' )
		? { asked: params.get( 'asked' ), q: state.query }
		: null;
	state.sort = params.get( 'sort' ) || 'relevance';
	lastQuery = state.query.trim() || '*';
	clearCorrection();
	send( {
		q: lastQuery,
		fq: [ ...blockScope( params.getAll( 'fq[]' ) ) ],
		page: Math.max( 1, Number( params.get( 'pg' ) ) || 1 ),
		...provisional( lastQuery ),
	} );
	retitle();
}

/**
 * The tab's title names the search: "workshop – Search – Site".
 */
function retitle() {
	const typed = state.query.trim();
	document.title = typed ? `${ typed } – ${ baseTitle }` : baseTitle;
}

/**
 * Turing's structured search leaves the spell-check out (T1114), so when a query finds
 * nothing the suggestion is asked for on its own.
 *
 * @param {string} query The query that found nothing.
 */
async function suggestCorrection( query ) {
	try {
		const spell = await fetchSpellCheck(
			client,
			config.site,
			config.locale,
			query
		);
		if ( query === lastQuery && spell?.correctedText ) {
			offerCorrection( spell.corrected?.text || '' );
		}
	} catch {
		// No suggestion is not an error the visitor needs to see.
	}
}

/**
 * The label the mapping gives a facet field, or the field name.
 *
 * @param {string} field A Turing field.
 */
function facetLabel( field ) {
	return (
		( config.facets || [] ).find( ( f ) => f.field === field )?.label ||
		// A date filtered by a period read from a sentence (D324) is named as its range facet.
		( config.facets || [] ).find( ( f ) => f.field === `${ field }_range` )
			?.label ||
		state.fieldLabels?.[ field ] ||
		field
	);
}

/**
 * Turing highlights the matched words with markup; the block shows plain text.
 *
 * @param {string} html A highlighted value.
 */
function plain( html ) {
	return (
		new window.DOMParser().parseFromString( html || '', 'text/html' ).body
			.textContent || ''
	);
}

/**
 * Split a highlighted value into runs of plain and matched text. Turing marks the matched
 * words with <mark>; every other tag is dropped and only its text kept.
 *
 * @param {string} html A highlighted value.
 * @return {Array<{text: string, mark: boolean}>} The runs, in order.
 */
function highlighted( html ) {
	const body = new window.DOMParser().parseFromString(
		html || '',
		'text/html'
	).body;
	return [ ...body.childNodes ]
		.map( ( node ) => ( {
			text: node.textContent || '',
			mark: 'MARK' === node.nodeName,
		} ) )
		.filter( ( part ) => part.text );
}

/**
 * Where a result lives, as a reader scans it: the host, then its ancestors' titles from the
 * document's `crumb` field (T1365), whose last value is the document's own title. A document
 * indexed before the field existed keeps the URL's path segments.
 *
 * @param {string}                    url   The result's URL.
 * @param {string|string[]|undefined} trail The document's `crumb` field.
 */
function crumb( url, trail ) {
	try {
		const { host, pathname } = new URL( url, window.location.href );
		const path =
			trail === undefined || trail === null
				? pathname.split( '/' ).filter( Boolean )
				: []
						.concat( trail )
						.slice( 0, -1 )
						.map( ( title ) => plain( String( title ) ) )
						.filter( Boolean );
		// A result on this very site needs no domain: the shopper is already here (D263).
		// One from another site sharing the SN site keeps it, so it says where it leads.
		return (
			host === window.location.host ? path : [ host, ...path ]
		).join( ' › ' );
	} catch {
		return url;
	}
}

// A filter's date bound is a calendar day at midnight UTC: read in the visitor's own zone, it
// would show the day before west of Greenwich.
const boundFormat = new Intl.DateTimeFormat(
	document.documentElement.lang || undefined,
	{ dateStyle: 'medium', timeZone: 'UTC' }
);

/**
 * A card's snippet (Turing T1484): the description where it holds the match, else the passage
 * of the field that does, its leading label set apart, cut to a window around the match.
 *
 * @param {string} description The result's description, as Turing highlighted it.
 * @param {Object} fields      The document's fields.
 * @return {{parts: Array<{text: string, mark: boolean}>, label: string}} The runs and label.
 */
function cardSnippet( description, fields ) {
	const source = snippetSource( description, fields, config.snippet );
	return source.passage
		? snippetParts( highlighted( source.html ), config.snippet )
		: { parts: highlighted( source.html ), label: '' };
}

/**
 * A snippet as one line of plain text, its label first: `p. 3 · …`.
 *
 * @param {{parts: Array<{text: string}>, label: string}} snippet The snippet.
 */
function snippetLine( snippet ) {
	const text = snippet.parts.map( ( part ) => part.text ).join( '' );
	return snippet.label ? `${ snippet.label } · ${ text }` : text;
}

/**
 * A result card from one of the SDK's resolved documents.
 *
 * @param {Object} d        A ResolvedDocument.
 * @param {number} position Its rank in the results, from 1 across pages.
 */
function card( d, position ) {
	const fields = d.raw?.fields || {};
	// A search filtered by type gets the type back highlighted, as `<mark>post</mark>`; a
	// catalog record's may be a list, read by its first value (D327).
	const type = documentType( fields );
	// The type's own card date and image, where Fields chose a mapped field (D305).
	const when = cardWhen( fields );
	const lines = cardLines( fields );
	const at = new Date( when ?? d.date );
	const valid = d.date || when ? ! isNaN( at ) : false;
	const title = plain( d.title ) || d.url;
	const url = siteUrl( d.url, fields.id );
	// The other copies of one work, where the SN site folds by key (Turing T1479).
	const copies = alsoIn( d.raw?.duplicateCluster, fields.id );
	const snippet = cardSnippet( d.description, fields );
	return {
		id: String( fields.id ?? '' ),
		position,
		url,
		title,
		type: state.typeLabels[ type ] || type,
		// The raw type the result element carries as data-type (T1367).
		typeKey: typeKey( fields ),
		date: valid ? formatCardDate( at ) : '',
		iso: valid ? at.toISOString() : '',
		crumb: crumb( url, fields.crumb ),
		image: siteImage(
			String(
				cardOverride( fields, config.cardTypes?.[ type ]?.image ) ??
					( d.image || '' )
			),
			d.url,
			fields.id
		),
		snippet: snippet.parts,
		// The page or section a passage from another field starts with (Turing T1484).
		snippetLabel: snippet.label,
		// What the server draws before the highlights go in (D209).
		snippetText: snippetLine( snippet ),
		fields: lines,
		hasFields: lines.length > 0,
		// The sibling site a result comes from (D303), shown as its origin badge.
		origin: originOf( fields.id ),
		alsoIn: copies,
		hasAlsoIn: copies.length > 0,
		...product( fields, title ),
	};
}

/**
 * A WooCommerce product's price and its "Add to cart" (D173), for a result whose document
 * carries a price on a site running WooCommerce; nothing for any other result.
 *
 * @param {Object} fields The document's fields.
 * @param {string} title  The result's title, which names the button for a screen reader.
 */
function product( fields, title ) {
	const price = Number( fields.price );
	if ( ! config.shop || '' === ( fields.price ?? '' ) || isNaN( price ) ) {
		return { price: '' };
	}
	const regular = Number( fields.regular_price );
	return {
		price: money.format( price ),
		regular: regular > price ? money.format( regular ) : '',
		productId: postIdOf( fields.id ),
		cartLabel: state.cartLabel.replace( '%s', title ),
		compareFor: state.compareFor.replace( '%s', title ),
	};
}

// The shop's currency, written as the page's language writes money.
const money = new Intl.NumberFormat(
	document.documentElement.lang || undefined,
	{ style: 'currency', currency: config.shop?.currency || 'USD' }
);

/**
 * The facets to show, in the order they were first answered. Once the search filters on a
 * facet Turing describes it by its applied values alone (T1115), so a filtered facet is
 * rebuilt from the last answer that described it unfiltered: its applied values checked (and
 * removable), the others still there to switch to, with the counts they had before the filter.
 *
 * @param {Object[]} everything The response's facets.
 * @param {string[]} applied    The request's filters, the site's own left out.
 */
function facets( everything, applied ) {
	// The site's own filter is not the visitor's: Turing describes it as a facet once it
	// answers filtered facets (T1115), and a one-value group checked by nobody would show.
	// With sibling sites it is the site facet (D303).
	const answered = everything
		.filter( ( facet ) => facet.name !== siteField || siblingSites.length )
		.map( ( facet ) =>
			facet.name === siteField ? siteFacet( facet ) : facet
		);
	const filtered = new Set( applied.map( ( fq ) => fq.split( ':' )[ 0 ] ) );
	for ( const facet of answered ) {
		if ( facet.items?.length && ! filtered.has( facet.name ) ) {
			facetMemory.set( facet.name, facet );
		}
	}
	// A page opened filtered (a shared link, a reload) never saw those facets unfiltered.
	if ( [ ...filtered ].some( ( name ) => ! facetMemory.has( name ) ) ) {
		learnFacets();
	}
	const byName = new Map(
		answered
			.filter( ( facet ) => facet.items?.length )
			.map( ( facet ) => [ facet.name, facet ] )
	);
	const names = [ ...new Set( [ ...facetMemory.keys(), ...byName.keys() ] ) ];
	const shown = names
		.map(
			( name ) =>
				( filtered.has( name ) && facetMemory.get( name ) ) ||
				byName.get( name ) ||
				null
		)
		.filter( Boolean )
		.map( ( facet ) => {
			// A range facet's order is its ranges' (Turing's); a value facet's ties go by label.
			const ranged = ( config.facets || [] ).some(
				( f ) => f.field === facet.name && f.range
			);
			// Turing T1443: a type value by its post type's name, as the chips name it.
			const labelled =
				'type' === facet.name
					? facet.items.map( ( i ) => ( {
							...i,
							label: state.typeLabels[ i.label ] || i.label,
						} ) )
					: facet.items;
			const ordered = ranged ? labelled : byLabelWithinCount( labelled );
			const all = ordered.map( ( i ) => {
				const selected =
					i.selected || applied.includes( i.filterQuery );
				return {
					label: i.label,
					count: i.count,
					selected,
					target: {
						action: selected ? 'REMOVE' : i.action,
						field: i.field,
						filterQuery: i.filterQuery,
					},
				};
			} );
			// A range facet answers every range, the empty ones too, and a click on one finds
			// nothing. A filtered group keeps its values: they are what the visitor switches to.
			const items = all.some( ( item ) => item.selected )
				? all
				: all.filter( ( item ) => item.count > 0 );
			return {
				name: facet.name,
				label: facetTitle( facet ),
				items: items.map( ( item, index ) => ( {
					...item,
					extra: index >= facetValuesShown && ! item.selected,
				} ) ),
				hasMore: items.length > facetValuesShown,
				// What is left behind "show more", never below zero (T1366).
				more: Math.max( 0, items.length - facetValuesShown ),
				selectedCount: items.filter( ( item ) => item.selected ).length,
			};
		} )
		.filter( ( facet ) => facet.items.length );
	// Turing T1443: the block's order, and no facet that cannot narrow when it asks.
	return arrangeFacets( shown, state.facetOrder, state.singleFacets );
}

/**
 * A facet's name as the chips say it (Turing T1443): the mapping's label, else the block's own
 * name for the field ("Type" in the site's language), else Turing's. An unlabelled mapped facet
 * is listed under its field name, which names nothing, so Turing's name wins over it.
 *
 * @param {Object} facet The facet as the SDK resolved it.
 * @return {string} The name.
 */
function facetTitle( facet ) {
	const mapped = ( config.facets || [] ).find(
		( f ) => f.field === facet.name
	)?.label;
	return (
		( mapped && mapped !== facet.name ? mapped : '' ) ||
		state.fieldLabels?.[ facet.name ] ||
		facet.label ||
		facet.name
	);
}

/**
 * Turing's `site_key` facet as the site facet (D303): each site by its label, a key out of
 * scope left out. Turing marks every value of a field the search filters on as selected, and
 * the scope filters on every site, so a site is selected only when the visitor picked it.
 *
 * @param {Object} facet The facet as the SDK resolved it.
 * @return {Object} The site facet.
 */
function siteFacet( facet ) {
	return {
		...facet,
		label: facetLabel( siteField ),
		items: ( facet.items || [] )
			.filter( ( i ) => scopeKeys.includes( String( i.label ) ) )
			.map( ( i ) => ( {
				...i,
				label: siteLabel( String( i.label ) ) || i.label,
				selected: false,
			} ) ),
	};
}

/**
 * Turing's order, with each run of values that share a count put in label order: Turing
 * leaves ties in no fixed order, so the same search would list them differently each time.
 *
 * @param {Object[]} items A facet's items, in Turing's order.
 */
function byLabelWithinCount( items ) {
	const runs = [];
	for ( const item of items ) {
		const last = runs[ runs.length - 1 ];
		if ( last && last[ 0 ].count === item.count ) {
			last.push( item );
		} else {
			runs.push( [ item ] );
		}
	}
	return runs.flatMap( ( tie ) =>
		tie.sort( ( a, b ) =>
			String( a.label ).localeCompare( String( b.label ) )
		)
	);
}

/**
 * Ask once, without the filters, for the facets a filtered page has not seen, and redraw
 * the block when they arrive. Only a page opened already filtered needs this: Turing
 * describes a facet it filters on by its applied values alone.
 */
function learnFacets() {
	const key = `${ lastQuery }|${ ( search.getState().request?.fq || [] ).join( '|' ) }`;
	if ( learning === key ) {
		return;
	}
	learning = key;
	const probe = createSiteSearch();
	const unsubscribe = probe.subscribe( ( s ) => {
		if ( 'success' !== s.status && 'error' !== s.status ) {
			return;
		}
		unsubscribe?.();
		for ( const facet of s.structured?.facets || [] ) {
			if ( facet.items?.length && ! facetMemory.has( facet.name ) ) {
				facetMemory.set( facet.name, facet );
			}
		}
		sync( search.getState() );
	} );
	probe.searchRequest( {
		locale: config.locale,
		q: lastQuery,
		fq: blockScope(),
		rows: 1,
		// The block's own bookkeeping, not a search the visitor made: counted, every filtered
		// search would read as two in the insights (D294).
		populateMetrics: false,
	} );
}

/**
 * Copy what the SDK's search controller holds into the block's state.
 *
 * @param {Object} s The SearchControllerState.
 */
function sync( s ) {
	// Turing T1473: a search still on its way when the box was cleared does not bring its
	// results back.
	if ( cleared ) {
		return;
	}
	// The page's first results came drawn by the server (D209): keep them, undimmed, until the
	// script's own answer replaces them, so nothing moves meanwhile.
	if ( prerendered ) {
		if ( 'loading' === s.status || 'idle' === s.status ) {
			return;
		}
		prerendered = false;
	}
	const response = s.structured;
	state.status = s.status;
	state.error = s.error || '';
	state.total = response?.queryContext?.count ?? 0;
	// Turing found close matches for the sentence itself (T1396): said as the block's own are.
	if ( response?.queryContext?.relaxed ) {
		state.closeMatches = true;
	}
	// A sentence still being typed finds nothing until it is whole: no empty state for it yet.
	state.typingSentence =
		'instant' === s.request?.mode && readsAsSentence( lastQuery );
	const offset =
		( Math.max( 1, Number( s.request?.page ) || 1 ) - 1 ) *
		( Number( s.request?.rows ) || state.perPage );
	state.results = s.documents.map( ( d, i ) => card( d, offset + i + 1 ) );
	// Promoted results (Search tuning, D172): set for the query in Turing, shown first, unless
	// the results already lead with them (T1455).
	state.spotlights = featuredSpotlights(
		response?.spotlights,
		s.documents.map( ( d ) => d.raw )
	)
		.filter( ( spot ) => spot.url )
		.map( ( spot ) => ( {
			url: siteUrl( spot.url, spot.referenceId ),
			title: plain( spot.title ) || spot.url,
			content: plain( spot.content ),
		} ) );
	state.facets = facets(
		response?.facets || [],
		visitorFilters( s.request?.fq )
	);
	// Turing's response stops describing a facet once it filters on it (T1115), so the
	// applied filters come from the request: every filter but the site's own.
	state.applied = visitorFilters( s.request?.fq ).map( ( fq ) => ( {
		label: filterLabel( fq ),
		target: {
			action: 'REMOVE',
			field: fq.split( ':' )[ 0 ],
			filterQuery: fq,
		},
	} ) );
	state.pages = ( response?.pagination || [] )
		.filter( ( p ) => 'PAGE' === p.type || 'CURRENT' === p.type )
		.map( ( p ) => ( {
			page: p.page,
			text: p.text,
			// The structured response marks the current page by its type.
			current: !! p.current || 'CURRENT' === p.type,
		} ) );
	// A correction that finds nothing either is no better than the search as typed (D286): the
	// page goes back to what the visitor typed, and that correction is never offered again.
	if (
		'success' === s.status &&
		0 === state.total &&
		'' !== state.showingFor &&
		state.showingFor === lastQuery
	) {
		const typed = state.insteadOf;
		fruitless = state.showingFor;
		keepAsTyped = typed;
		state.showingFor = '';
		state.insteadOf = '';
		state.query = typed;
		lastQuery = typed;
		writeUrl( false );
		return;
	}
	if (
		'success' === s.status &&
		0 === state.total &&
		dropEmptyReading( s.request )
	) {
		return;
	}
	// Read from a settled answer only: a search still loading holds the previous response, whose
	// correction is of another query, such as a whole sentence whose filters were just read (D270).
	const spell = 'success' === s.status ? response?.spellCheck : null;
	if ( spell?.correctedText && ! spell.usingCorrectedText ) {
		offerCorrection( spell.correctedTextValue || '' );
	} else if (
		'success' === s.status &&
		0 === state.total &&
		'*' !== lastQuery
	) {
		void suggestCorrection( lastQuery );
	}
	relaxSentence();
}

/**
 * Forget a reading left out for finding nothing (Turing T1439), and its notice.
 */
function forgetFallback() {
	fallback = null;
	state.withoutReading = '';
}

/**
 * Turing T1439: the filters read from a sentence must never empty the page when the sentence
 * alone finds something. When the search a reading applied finds nothing, it runs again with
 * the words and filters from before the reading, keeping the ranges it read (a period, a price),
 * as Turing's chat does (T1421), and says which filters were left out, with a way to apply them
 * anyway. Once per reading, uncounted: the sentence was already counted.
 *
 * @param {Object} request The search that found nothing.
 * @return {boolean} Whether it was searched again.
 */
function dropEmptyReading( request ) {
	if ( ! beforeReading || ! state.understood || fallback || ! request ) {
		return false;
	}
	const { values, ranges: kept } = readingFilters(
		request.fq,
		beforeReading.fq
	);
	if ( ! values.length ) {
		return false;
	}
	fallback = {
		q: request.q,
		fq: request.fq,
		understood: state.understood,
	};
	state.withoutReading = state.withoutText.replace(
		'%s',
		values.map( filterLabel ).join( ', ' )
	);
	state.understood = kept.length
		? state.understoodText.replace(
				'%s',
				kept.map( filterLabel ).join( ', ' )
			)
		: '';
	state.query = '*' === beforeReading.q ? '' : beforeReading.q;
	lastQuery = beforeReading.q;
	send( {
		q: beforeReading.q,
		fq: [ ...beforeReading.fq, ...kept ],
		page: 1,
		populateMetrics: false,
	} );
	return true;
}

/**
 * A sentence whose words, every one required, find nothing is searched again for any of them,
 * best match first, with the filters read from it kept (D258). "waterproof hiking boots for wet
 * hills" under $150 finds nothing as typed while the answer above it recommends the boot that
 * fits; an empty page beside that answer tells the shopper the product does not exist. Said
 * with a notice, never silently, and once per search: close matches that find nothing stay
 * empty. A query that is not a sentence goes to a correction instead (D259).
 */
function relaxSentence() {
	const request = search.getState().request || {};
	const anyOf = anyOfWords( request.q );
	if (
		state.closeMatches ||
		// The search's own answer (T1396), not the server-drawn first page's (D209): the page's
		// first search may still be on its way, asking Turing for close matches itself.
		'success' !== search.getState().status ||
		state.total > 0 ||
		// The filters read from the sentence search again first; an empty search before them
		// is not the one to relax.
		state.readingSentence ||
		'instant' === request.mode ||
		! anyOf ||
		! readsAsSentence( lastQuery )
	) {
		return;
	}
	state.closeMatches = true;
	// Uncounted (D267): the log would read "waterproof OR hiking OR boots", a query nobody typed.
	send( { q: anyOf, page: 1, populateMetrics: false } );
}

/**
 * A fresh AI mode token (T1375): names one conversation in the address bar and in this tab's
 * sessionStorage, so reload and Back find it again.
 *
 * @return {string} Eight random letters and digits.
 */
function newAiToken() {
	const bytes = new Uint8Array( 6 );
	window.crypto.getRandomValues( bytes );
	return Array.from( bytes, ( b ) => b.toString( 36 ).padStart( 2, '0' ) )
		.join( '' )
		.slice( 0, 8 );
}

/**
 * Start (or reopen) the AI mode conversation a token names (T1375): Turing's chat over this
 * site's documents, kept in this tab under the token. Turing keeps no anonymous visitor's
 * transcript, so a link opened in another tab starts again from its query.
 *
 * @param {string} token The conversation's token.
 */
function startAi( token ) {
	aiChat?.destroy();
	aiToken = token;
	aiChips = {};
	// The Site assistant's turns (T1375), when it handed this conversation over: they open
	// the thread, read once and forgotten.
	let initialMessages;
	try {
		const handoff = JSON.parse(
			window.sessionStorage.getItem( AI_HANDOFF ) || 'null'
		);
		if ( handoff?.token === token && Array.isArray( handoff.messages ) ) {
			initialMessages = handoff.messages;
			window.sessionStorage.removeItem( AI_HANDOFF );
		}
	} catch {}
	aiChat = createChatController(
		createClient( { getCsrfToken: () => null } ),
		{
			site: config.site,
			locale: config.locale,
			// This site's documents only (D287), inside the block's own scope (D306).
			filters: aiFilters(),
			persist: `aimode-${ token }`,
			initialMessages,
			// The filters Turing read from a list-style question (T1375, T1390), as chips.
			onFilters: aiReadFilters,
		}
	);
	// Turing T1472: a thread reopened from the history saves to its entry; one this tab
	// restored is saved already.
	try {
		aiHistoryId =
			window.sessionStorage.getItem( `${ AI_HISTORY_ID }-${ token }` ) ||
			token;
	} catch {
		aiHistoryId = token;
	}
	aiSavedCount = aiChat.getState().messages.length;
	aiChat.subscribe( aiSync );
	aiSync( aiChat.getState() );
}

/**
 * The history's key in localStorage (Turing T1472): one list per site.
 *
 * @return {string} The key.
 */
function aiHistoryKey() {
	return `${ AI_HISTORY }-${ config.site }`;
}

/**
 * The past conversations this browser keeps for this site (Turing T1472), newest first; none
 * while the block keeps no history.
 *
 * @return {Array} Each entry's id, title, date and messages.
 */
function loadAiHistory() {
	if ( ! state.aiHistoryOn ) {
		return [];
	}
	try {
		const list = JSON.parse(
			window.localStorage.getItem( aiHistoryKey() ) || '[]'
		);
		return Array.isArray( list )
			? list.filter( ( e ) => e?.id && Array.isArray( e.messages ) )
			: [];
	} catch {
		return [];
	}
}

/**
 * Keep the history (Turing T1472), capped at the block's maximum, and show it.
 *
 * @param {Array} list The entries, newest first.
 */
function writeAiHistory( list ) {
	const kept = list.slice( 0, Math.max( 1, state.aiHistoryMax || 30 ) );
	try {
		if ( kept.length ) {
			window.localStorage.setItem(
				aiHistoryKey(),
				JSON.stringify( kept )
			);
		} else {
			window.localStorage.removeItem( aiHistoryKey() );
		}
	} catch {}
	showAiHistory( kept );
}

/**
 * The history as the template lists it (Turing T1472): a title, a date in the page's language,
 * and what the delete button says.
 *
 * @param {Array} list The entries, newest first.
 */
function showAiHistory( list ) {
	const when = new Intl.DateTimeFormat(
		document.documentElement.lang || undefined,
		{ dateStyle: 'medium', timeStyle: 'short' }
	);
	state.aiHistory = list.map( ( e ) => ( {
		id: e.id,
		title: e.title,
		when: when.format( new Date( e.date ) ),
		deleteLabel: state.aiHistoryDeleteLabel.replace( '%s', e.title ),
	} ) );
}

/**
 * Save the conversation to the history once an answer has finished (Turing T1472), so closing
 * the tab loses nothing: one entry per conversation, moved to the top, titled by its first
 * question. Only what the thread shows is kept.
 *
 * @param {Object} s ChatControllerState.
 */
function saveAiHistory( s ) {
	const last = s.messages[ s.messages.length - 1 ];
	if (
		! state.aiHistoryOn ||
		s.isStreaming ||
		'error' === s.status ||
		'assistant' !== last?.role ||
		s.messages.length <= aiSavedCount
	) {
		return;
	}
	const first = s.messages.find( ( m ) => 'user' === m.role );
	if ( ! first ) {
		return;
	}
	aiSavedCount = s.messages.length;
	const entry = {
		id: aiHistoryId || aiToken,
		title: String( first.content || '' ).slice( 0, 120 ),
		date: Date.now(),
		messages: s.messages.map( ( m ) => ( {
			id: m.id,
			role: m.role,
			content: m.content,
			timestamp: m.timestamp,
			sources: m.sources,
			citations: m.citations,
		} ) ),
	};
	writeAiHistory( [
		entry,
		...loadAiHistory().filter( ( e ) => e.id !== entry.id ),
	] );
}

/**
 * Clear the search the box drives (Turing T1473): the query, the results and all that goes with
 * them back to the empty page, the search out of the address bar, and in AI mode a new
 * conversation, the tab staying on AI mode. Recent searches stay; they have their own control.
 */
function clearSearch() {
	window.clearTimeout( instant );
	cleared = true;
	prerendered = false;
	lastQuery = '';
	reading = '';
	keepAsTyped = '';
	addressAsked = null;
	state.query = '';
	state.sort = 'relevance';
	autocomplete?.clear();
	close();
	clearCorrection();
	Object.assign( state, {
		status: 'idle',
		error: '',
		total: 0,
		results: [],
		spotlights: [],
		facets: [],
		applied: [],
		pages: [],
		closeMatches: false,
		typingSentence: false,
		suggested: [],
		understood: '',
		withoutReading: '',
		drawerOpen: false,
	} );
	if ( answerer ) {
		answeredQuestion = '';
		answerer.reset();
	}
	const url = new URL( window.location.href );
	[ 'q', 's', 'fq[]', 'pg', 'sort', 'asked' ].forEach( ( key ) =>
		url.searchParams.delete( key )
	);
	if ( url.href !== window.location.href ) {
		window.history.replaceState( null, '', url );
	}
	retitle();
	if ( state.aiActive ) {
		aiRestart( { keepQuery: false } );
	}
	// Turing T1480: a browse start comes back to its list of the scope, not to an empty page,
	// and the address bar stays without a query.
	if ( state.browse ) {
		lastQuery = '*';
		send( { q: lastQuery, page: 1 } );
	}
	state.boxNote = state.clearedLabel;
}

/**
 * Tell the theme when AI mode opens or closes (Turing T1473): a `viglet-turing:mode` event on
 * `window`, as the plugin's other `viglet-turing:*` events, naming the mode and the block, so a
 * theme whose own box drives the block can make room for the conversation.
 */
function tellAiMode() {
	if ( toldAiMode === state.aiActive ) {
		return;
	}
	toldAiMode = state.aiActive;
	if ( state.aiActive ) {
		window.requestAnimationFrame( placeComposer );
	}
	window.dispatchEvent(
		new window.CustomEvent( 'viglet-turing:mode', {
			detail: {
				mode: state.aiActive ? 'ai' : 'all',
				block: state.inputId,
			},
		} )
	);
}

/**
 * Turing T1476: AI mode's composer sticks to the foot of the screen with `position: sticky`,
 * which a theme wrapper with `overflow: hidden` silently defeats. Under one, the composer is
 * pinned with `position: fixed` over the panel's column instead, and the panel keeps room for
 * it at its foot.
 */
function placeComposer() {
	const panel = document.getElementById( `${ state.inputId }-ai` );
	if ( ! panel || ! state.aiActive ) {
		return;
	}
	let clipped = false;
	for (
		let el = panel.parentElement;
		el && el !== document.body;
		el = el.parentElement
	) {
		const style = window.getComputedStyle( el );
		if ( 'hidden' === style.overflowY || 'hidden' === style.overflowX ) {
			clipped = true;
			break;
		}
	}
	panel.classList.toggle( 'is-composer-fixed', clipped );
	if ( ! clipped ) {
		return;
	}
	const box = panel.getBoundingClientRect();
	const composer = panel.querySelector(
		'.viglet-turing-search__ai-composer'
	);
	panel.style.setProperty(
		'--viglet-turing-ai-composer-left',
		`${ box.left }px`
	);
	panel.style.setProperty(
		'--viglet-turing-ai-composer-width',
		`${ box.width }px`
	);
	if ( composer ) {
		panel.style.setProperty(
			'--viglet-turing-ai-composer-height',
			`${ composer.offsetHeight }px`
		);
	}
	if ( ! placeComposer.listening ) {
		placeComposer.listening = true;
		window.addEventListener( 'resize', () =>
			window.requestAnimationFrame( placeComposer )
		);
	}
}

/**
 * Turing T1476: the newest turn, scrolled to the top of the view, so its answer streams in the
 * room above the composer. Smooth unless the visitor asked for reduced motion.
 */
function showNewestTurn() {
	window.requestAnimationFrame( () => {
		const panel = document.getElementById( `${ state.inputId }-ai` );
		const turns = panel?.querySelectorAll(
			'.viglet-turing-search__ai-turn'
		);
		const newest = turns?.[ turns.length - 1 ];
		if ( ! newest || 'function' !== typeof newest.scrollIntoView ) {
			return;
		}
		const reduced = window.matchMedia?.(
			'(prefers-reduced-motion: reduce)'
		)?.matches;
		newest.scrollIntoView( {
			behavior: reduced ? 'auto' : 'smooth',
			block: 'start',
		} );
	} );
}

/**
 * Start AI mode over (Turing T1471), the way the Site assistant's "New conversation" does: the
 * chat-flow state on Turing dropped, the stored thread emptied, the session cookie that names
 * the conversation on Turing's side forgotten (the panel shares it), and a new token in the
 * address bar, so a reload opens the empty thread.
 *
 * Turing T1472: with `messages`, the new conversation opens with a past one's turns, which go
 * on saving to that past conversation's history entry.
 *
 * @param {Object}  options           How the address bar changes, and what the thread opens with.
 * @param {boolean} options.keepQuery The search's `q` stays (a new search); else `q` and `from`
 *                                    leave, so a reload does not ask the old question again.
 * @param {boolean} options.push      A new history entry rather than a replacement.
 * @param {Array}   options.messages  The turns the new thread opens with; none by default.
 * @param {string}  options.historyId The history entry those turns came from.
 */
function aiRestart( {
	keepQuery = false,
	push = false,
	messages = null,
	historyId = '',
} = {} ) {
	if ( aiChat ) {
		// Before reset(), which forgets the messages but not the id resetFlow() names.
		void aiChat.resetFlow();
		aiChat.reset();
	}
	aiPending = '';
	clearTurSession();
	const token = newAiToken();
	try {
		if ( messages?.length ) {
			window.sessionStorage.setItem(
				AI_HANDOFF,
				JSON.stringify( { token, messages } )
			);
		}
		if ( historyId ) {
			window.sessionStorage.setItem(
				`${ AI_HISTORY_ID }-${ token }`,
				historyId
			);
		}
	} catch {}
	startAi( token );
	if ( ! keepQuery ) {
		state.aiQuestion = '';
		const url = new URL( window.location.href );
		url.searchParams.delete( 'q' );
		url.searchParams.delete( fromParam );
		window.history.replaceState( null, '', url );
	}
	writeAiUrl( push );
}

/**
 * The filters Turing read from the question being answered (T1375), kept by the question's
 * message id, so each turn shows its own chips and a link to those results.
 */
let aiChips = {};

/**
 * Keep the filters Turing read from the latest question (T1375), under its message id: the
 * event arrives ahead of the answer, after the question is in the conversation.
 *
 * @param {Object} nl The TurNLFilters the chat's filters event carried.
 */
function aiReadFilters( nl ) {
	const question = [ ...( aiChat?.getState().messages || [] ) ]
		.reverse()
		.find( ( message ) => 'user' === message.role );
	if ( ! question || ! nl?.available ) {
		return;
	}
	aiChips = { ...aiChips, [ question.id ]: aiChipsOf( nl ) };
	aiSync( aiChat.getState() );
}

/**
 * The chips of one question's filters and the address of those results (T1375): each value
 * filter reads as its values, a range as its bounds; the link searches what was left of the
 * question with every filter applied, on this page.
 *
 * @param {Object} nl The TurNLFilters.
 * @return {Object} The chips and the results' address; no chips when nothing was read.
 */
function aiChipsOf( nl ) {
	const chips = ( nl.filters || [] ).map( ( filter, i ) => ( {
		key: `${ filter.field }#${ i }`,
		index: i,
		label: filter.values?.length
			? filter.values.join( ' · ' )
			: [ filter.rangeStart, filter.rangeEnd ]
					.map( ( bound ) => bound ?? '' )
					.join( '–' ),
	} ) );
	const url = new URL( window.location.href );
	[ 'q', 's', 'fq[]', 'pg', 'sort', 'mode', 'c' ].forEach( ( key ) =>
		url.searchParams.delete( key )
	);
	url.searchParams.set( 'q', nl.q || nl.text || '' );
	( nl.fq || [] ).forEach( ( fq ) => url.searchParams.append( 'fq[]', fq ) );
	return { chips, href: url.href, nl };
}

/**
 * Ask a turn's question again without one of the filters read from it (T1375): the others are
 * sent as the turn's own filters, so they hold, and the words the removed one was read from
 * leave the question, so Turing does not read it again.
 *
 * @param {Object} turn  The turn whose chip was removed.
 * @param {number} index Which of its filters.
 */
function aiDropFilter( turn, index ) {
	const nl = aiChips[ turn.id ]?.nl;
	if ( ! nl || ! aiChat || state.aiStreaming ) {
		return;
	}
	const removed = nl.filters[ index ];
	const kept = nl.filters.filter( ( _, i ) => i !== index );
	const filters = aiFilters();
	kept.forEach( ( filter ) => {
		if ( filter.values?.length ) {
			( filters[ filter.field ] ||= [] ).push( ...filter.values );
		}
	} );
	let question = turn.question;
	( removed?.sourceWords || [] ).forEach( ( words ) => {
		question = question.replace(
			new RegExp( words.replace( /[.*+?^${}()|[\]\\]/g, '\\$&' ), 'i' ),
			' '
		);
	} );
	question = question.replace( /\s+/g, ' ' ).trim() || turn.question;
	void aiChat.send( question, { filters } );
	// The turn just added carries what it was asked with: no filters event comes for it.
	const asked = [ ...aiChat.getState().messages ]
		.reverse()
		.find( ( message ) => 'user' === message.role );
	if ( asked ) {
		const fields = new Set( kept.map( ( filter ) => filter.field ) );
		aiChips = {
			...aiChips,
			[ asked.id ]: aiChipsOf( {
				...nl,
				q: question,
				filters: kept,
				fq: ( nl.fq || [] ).filter( ( fq ) =>
					fields.has(
						String( fq ).slice( 0, String( fq ).indexOf( ':' ) )
					)
				),
			} ),
		};
	}
	aiSync( aiChat.getState() );
}

/**
 * What AI mode answers from (T1375): the site's documents (D287), and only those inside the
 * block's scope (D306), as the field-to-values map Turing's chat takes. A scoped box on the
 * events page converses about events.
 *
 * @return {Object} Field to values; values of one field are alternatives.
 */
function aiFilters() {
	const filters = {};
	Object.entries( siteFilters ).forEach( ( [ field, values ] ) => {
		filters[ field ] = [ ...values ];
	} );
	( state.fixedFilters || [] ).forEach( ( fq ) => {
		const at = String( fq ).indexOf( ':' );
		if ( at > 0 ) {
			const field = fq.slice( 0, at );
			( filters[ field ] ||= [] ).push( fq.slice( at + 1 ) );
		}
	} );
	return filters;
}

/**
 * Ask in AI mode (T1375); a question asked before Turing said whether chat is on waits for it.
 *
 * @param {string} question What the visitor asked.
 * @return {boolean} Whether it was taken.
 */
function aiAsk( question ) {
	const text = String( question || '' ).trim();
	if ( ! text || ! aiChat || state.aiStreaming ) {
		return false;
	}
	if ( true !== aiChat.getState().enabled ) {
		aiPending = text;
		return true;
	}
	void aiChat.send( text );
	return true;
}

/**
 * The chat's state, as AI mode's template reads it (T1375): one turn per question, with its
 * answer and the sources the answer cites, and the follow-ups Turing offers after the last.
 *
 * @param {Object} s ChatControllerState.
 */
function aiSync( s ) {
	state.aiAvailable = state.aiEnabled && true === s.enabled;
	// AI off: no tab, and an AI mode address falls back to the results.
	if ( false === s.enabled && state.aiActive ) {
		state.aiActive = false;
		writeAiUrl( false );
	}
	if ( true === s.enabled && aiPending && ! s.isStreaming ) {
		const question = aiPending;
		aiPending = '';
		void aiChat.send( question );
		return;
	}
	state.aiStreaming = s.isStreaming;
	state.aiStatus = s.isStreaming ? state.aiThinking : '';
	if ( 'error' === s.status ) {
		// A spent AI budget says so, with its reset, and tells the server (D336).
		const paused = isAiPaused( s.error, s.errorProblem );
		if ( paused ) {
			reportAiPaused();
		}
		// Turing T1424: asking too often says to wait.
		if ( paused ) {
			state.aiStatus = state.pausedLabel;
		} else {
			state.aiStatus = isRateLimited( s.error, s.errorProblem )
				? state.rateLimitedLabel
				: state.aiFailed;
		}
	}
	const turns = [];
	s.messages.forEach( ( message ) => {
		if ( 'user' === message.role ) {
			turns.push( {
				id: message.id,
				question: message.content,
				answer: '',
				sources: [],
				citable: [],
				chips: aiChips[ message.id ]?.chips || [],
				resultsHref: aiChips[ message.id ]?.href || '',
			} );
			return;
		}
		if ( ! turns.length ) {
			turns.push( {
				id: message.id,
				question: '',
				answer: '',
				sources: [],
				citable: [],
				chips: [],
				resultsHref: '',
			} );
		}
		const turn = turns[ turns.length - 1 ];
		turn.answer = message.content || '';
		turn.citable = aiCitable( message );
		turn.sources = aiSources( message, turn.citable );
	} );
	// Turing T1476: a new question brings its turn into view above the composer.
	const asked =
		turns.length > state.aiTurns.length && state.aiTurns.length > 0;
	state.aiTurns = turns;
	if ( asked ) {
		showNewestTurn();
	}
	const last = s.messages[ s.messages.length - 1 ];
	state.aiFollowups =
		last && 'assistant' === last.role && ! s.isStreaming
			? ( last.options || [] ).slice( 0, 4 )
			: [];
	saveAiHistory( s );
}

/**
 * The sources an AI mode answer's `[n]` markers can name (Turing T1440): none when the answer
 * carries the provider's own citations, which name no number.
 *
 * @param {Object} message A ChatMessage.
 * @return {Array} Each source with its rank and an address.
 */
function aiCitable( message ) {
	if ( ( message.citations || [] ).length ) {
		return [];
	}
	return ( message.sources || [] )
		.map( ( source, i ) => ( {
			...source,
			rank: Number( source.rank ?? i + 1 ),
		} ) )
		.filter( ( source ) => source.url );
}

/**
 * The sources an AI mode answer cites, each once (T1375): its citations, else the sources its
 * [n] footnotes name, numbered 1..n in the order the answer first cites them (Turing T1440).
 * An answer that cites nothing lists nothing (T1261).
 *
 * @param {Object} message A ChatMessage.
 * @param {Array}  citable The sources its footnotes can name, from aiCitable().
 * @return {Array} Each source's key, number, title, address and host.
 */
function aiSources( message, citable ) {
	const cited = ( message.citations || [] ).map( ( c ) => ( {
		url: c.url,
		title: c.documentTitle,
		sourceId: c.sourceId,
	} ) );
	const footnoted = citedSources( message.content, citable ).map(
		( { number, source } ) => ( { ...source, number } )
	);
	const seen = new Set();
	return ( cited.length ? cited : footnoted )
		.filter( ( s ) => s.url && ! seen.has( s.url ) && seen.add( s.url ) )
		.map( ( s, i ) => {
			const url = siteUrl( s.url, s.sourceId );
			return {
				key: `${ url }#${ i }`,
				number: s.number ?? i + 1,
				title: s.title || url,
				url,
				host: hostOf( url ),
			};
		} );
}

/**
 * Put AI mode in the address bar (T1375): `mode=ai` and the conversation's token while it
 * shows, neither while the results do. The query, filters and page stay as writeUrl() left them.
 *
 * @param {boolean} push A new history entry rather than a replacement.
 */
function writeAiUrl( push ) {
	const url = new URL( window.location.href );
	if ( state.aiActive ) {
		url.searchParams.set( 'mode', 'ai' );
		url.searchParams.set( 'c', aiToken );
	} else {
		url.searchParams.delete( 'mode' );
		url.searchParams.delete( 'c' );
	}
	if ( url.href !== window.location.href ) {
		window.history[ push ? 'pushState' : 'replaceState' ]( null, '', url );
	}
	tellAiMode();
}

/**
 * Show what the address bar says about AI mode (T1375), on load and on Back and Forward: its
 * conversation, from this tab's storage when it has it, else asked again from the query.
 */
function readAiUrl() {
	const params = new URL( window.location.href ).searchParams;
	const token = params.get( 'c' ) || '';
	if ( ! aiChat || ( token && token !== aiToken ) ) {
		startAi( token || newAiToken() );
	}
	state.aiActive =
		'ai' === params.get( 'mode' ) && false !== aiChat.getState().enabled;
	tellAiMode();
	if (
		state.aiActive &&
		! aiChat.getState().messages.length &&
		state.query.trim()
	) {
		aiAsk( visitorSentence() );
	}
}

/**
 * What AI mode asks (T1408): the visitor's own sentence. After the reading took the filter
 * words out of the query, that is the sentence before it, so the server reads the filters
 * again, a date range included, which a chat filter cannot carry. On a reload it is the
 * sentence the address bar kept, while the query is still the one it went with.
 *
 * @return {string} The question.
 */
function visitorSentence() {
	return askedSentence( beforeReading, addressAsked, state.query );
}

/**
 * Put the cursor in AI mode's follow-up box (T1375).
 */
function focusAiQuestion() {
	document.getElementById( `${ state.inputId }-ai-question` )?.focus();
}
