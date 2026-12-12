// The search block's AI mode (Turing T1375) against a real LLM: the tab beside All turns the
// results page into a conversation over the same query, the answer cites the post that holds
// the fact, a follow-up keeps the thread, the address bar carries mode=ai and the
// conversation's token, a reload finds the thread in the tab's storage, and All goes back to
// the results. Skipped, with the reason, while chat cannot read the site's posts.
import { expect, test } from '../fixtures.mjs';
import { ai, feature, record } from './helpers.mjs';

const block = ( page ) => page.locator( '.viglet-turing-search' ).first();
const aiTab = ( page ) => block( page ).getByRole( 'tab', { name: 'AI mode' } );
const turns = ( page ) =>
	block( page ).locator( '.viglet-turing-search__ai-turn' );

test.describe.configure( { mode: 'serial' } );

// A test tagged @chat-off answers the chat probe itself, so it runs whatever the stack has.
test.beforeEach( ( { page }, testInfo ) => {
	if ( page && testInfo.tags.includes( '@chat-off' ) ) {
		return;
	}
	const chat = feature( 'chat' );
	test.skip( ! chat.on, `chat is off: ${ chat.reason }` );
	// AI mode reads the posts through the site's retrieval, which the answer row reports.
	const site = feature( 'answer' );
	test.skip(
		! site.on,
		`the site has no GenAI config, so chat cannot read its posts: ${ site.reason }`
	);
} );

test( 'the AI mode tab turns the results into a cited conversation that survives a reload', async ( {
	page,
	seed,
	look,
} ) => {
	const question = 'When do applications for the research grant close?';
	await page.goto(
		`/?page_id=${ seed.aiModePageId }&q=${ encodeURIComponent( question ) }`
	);

	// The tab shows once Turing says chat is on for the site.
	await expect( aiTab( page ) ).toBeVisible();
	const started = Date.now();
	await aiTab( page ).click();
	await expect( aiTab( page ) ).toHaveAttribute( 'aria-selected', 'true' );
	await expect( page ).toHaveURL( /[?&]mode=ai(&|$)/ );
	await expect( page ).toHaveURL( /[?&]c=[^&]+/ );
	const token = new URL( page.url() ).searchParams.get( 'c' );
	// T1474: one field for one task, so the block's own search box steps aside.
	const searchForm = block( page ).locator( '.viglet-turing-search__form' );
	await expect( searchForm ).toBeHidden();

	// The first turn: the question, the answer, and the post that holds the fact as its source.
	const first = turns( page ).first();
	await expect(
		first.locator( '.viglet-turing-search__ai-question' )
	).toHaveText( question );
	const answer = first.locator( '.viglet-turing-search__ai-answer' );
	await expect( answer ).toHaveText( /14(th)? March|March 14/i );
	await expect(
		block( page ).locator( '.viglet-turing-search__ai-thread' )
	).toHaveAttribute( 'aria-busy', 'false' );
	record(
		'AI mode: grant deadline',
		question,
		await answer.textContent(),
		Date.now() - started
	);
	await expect(
		first.locator(
			`.viglet-turing-search__ai-sources a[href$="?p=${ ai().posts.grant }"]`
		)
	).toBeVisible();
	await look( 'ai-mode-first-turn' );

	// A follow-up asked in the box keeps the thread: a second turn, answered in its context.
	const followUp = 'And where is the annual meeting held?';
	const box = block( page ).getByLabel( 'Ask a follow-up' );
	await box.fill( followUp );
	const asked = Date.now();
	await block( page ).getByRole( 'button', { name: 'Send' } ).click();
	await expect( turns( page ) ).toHaveCount( 2 );
	const second = turns( page ).nth( 1 );
	await expect(
		second.locator( '.viglet-turing-search__ai-question' )
	).toHaveText( followUp );
	const secondAnswer = second.locator( '.viglet-turing-search__ai-answer' );
	await expect( secondAnswer ).toHaveText( /Lisbon/i );
	await expect(
		block( page ).locator( '.viglet-turing-search__ai-thread' )
	).toHaveAttribute( 'aria-busy', 'false' );
	record(
		'AI mode: follow-up venue',
		followUp,
		await secondAnswer.textContent(),
		Date.now() - asked
	);
	// T1476: after two answers the composer is still on screen, on one row, without scrolling.
	await expect( box ).toBeInViewport();
	await expect( box ).toHaveAttribute( 'placeholder', 'Ask a follow-up' );
	await expect(
		block( page ).getByRole( 'button', { name: 'Send' } )
	).toBeInViewport();

	// A reload finds the same conversation in the tab's storage, under the same token.
	await page.reload();
	await expect( aiTab( page ) ).toHaveAttribute( 'aria-selected', 'true' );
	await expect( turns( page ) ).toHaveCount( 2 );
	await expect(
		turns( page ).nth( 1 ).locator( '.viglet-turing-search__ai-question' )
	).toHaveText( followUp );
	expect( new URL( page.url() ).searchParams.get( 'c' ) ).toBe( token );

	// Turing T1471: New conversation empties the thread, gives it a new token and a new session
	// on Turing's side, drops the question from the address, and a reload keeps it empty.
	const session = async () =>
		( await page.context().cookies() ).find(
			( c ) => 'TUR_SESSION' === c.name
		)?.value;
	const before = await session();
	await block( page )
		.getByRole( 'button', { name: 'New conversation' } )
		.click();
	await expect( turns( page ) ).toHaveCount( 0 );
	await expect(
		block( page ).locator( '.viglet-turing-search__ai-status' )
	).toHaveText( 'New conversation started.' );
	await expect( block( page ).getByLabel( 'Ask a question' ) ).toBeFocused();
	await expect( page ).toHaveURL( /[?&]mode=ai(&|$)/ );
	const restarted = new URL( page.url() ).searchParams;
	expect( restarted.get( 'c' ) ).not.toBe( token );
	expect( restarted.has( 'q' ) ).toBe( false );
	expect( await session() ).not.toBe( before );
	await expect(
		block( page ).getByRole( 'button', { name: 'New conversation' } )
	).toBeHidden();
	await page.reload();
	await expect( aiTab( page ) ).toHaveAttribute( 'aria-selected', 'true' );
	await expect( turns( page ) ).toHaveCount( 0 );

	// Turing T1472: the conversation was saved to this browser's history as it went; opening it
	// brings both turns back, to go on from; deleting it empties the history.
	const history = block( page ).getByRole( 'button', { name: 'History' } );
	await history.click();
	await expect( history ).toHaveAttribute( 'aria-expanded', 'true' );
	const entries = block( page ).locator(
		'.viglet-turing-search__ai-history-entry'
	);
	await expect( entries ).toHaveCount( 1 );
	await expect(
		entries.first().locator( '.viglet-turing-search__ai-history-title' )
	).toHaveText( question );
	await entries
		.first()
		.locator( '.viglet-turing-search__ai-history-open' )
		.click();
	await expect( turns( page ) ).toHaveCount( 2 );
	await expect( block( page ).getByLabel( 'Ask a follow-up' ) ).toBeFocused();
	await history.click();
	await entries
		.first()
		.getByRole( 'button', { name: /^Delete/ } )
		.click();
	await expect( history ).toBeHidden();
	expect(
		await page.evaluate( () =>
			Object.keys( window.localStorage ).filter( ( k ) =>
				k.startsWith( 'viglet-turing-ai-history-' )
			)
		)
	).toEqual( [] );

	// Turing T1473: a theme's own box clears the block from outside with `viglet-turing:reset`;
	// the thread empties and the tab stays on AI mode. The block says when AI mode closes.
	const modes = page.evaluate(
		() =>
			new Promise( ( resolve ) =>
				window.addEventListener(
					'viglet-turing:mode',
					( event ) => resolve( event.detail.mode ),
					{ once: true }
				)
			)
	);
	await page.evaluate( () =>
		window.dispatchEvent( new window.CustomEvent( 'viglet-turing:reset' ) )
	);
	await expect( turns( page ) ).toHaveCount( 0 );
	await expect( aiTab( page ) ).toHaveAttribute( 'aria-selected', 'true' );

	// All goes back to the results, and the address bar drops AI mode.
	await block( page ).getByRole( 'tab', { name: 'All' } ).click();
	await expect(
		block( page ).locator( '.viglet-turing-search__ai' )
	).toBeHidden();
	await expect(
		block( page ).locator( '.viglet-turing-search__form' )
	).toBeVisible();
	await expect( page ).not.toHaveURL( /[?&]mode=ai/ );
	await expect( page ).not.toHaveURL( /[?&]c=/ );
	expect( await modes ).toBe( 'all' );
} );

test( 'an AI mode address opened with no stored thread asks its query again', async ( {
	page,
	seed,
} ) => {
	const question = 'When do applications for the research grant close?';
	// A link opened in a new tab: the token is unknown to this tab's storage.
	await page.goto(
		`/?page_id=${ seed.aiModePageId }&q=${ encodeURIComponent(
			question
		) }&mode=ai&c=shared-link`
	);
	await expect( aiTab( page ) ).toHaveAttribute( 'aria-selected', 'true' );
	await expect(
		turns( page ).first().locator( '.viglet-turing-search__ai-question' )
	).toHaveText( question );
	await expect(
		turns( page ).first().locator( '.viglet-turing-search__ai-answer' )
	).toHaveText( /14(th)? March|March 14/i );
} );

test(
	'with chat off there is no AI mode tab, and an AI mode address shows the results',
	{ tag: '@chat-off' },
	async ( { page, seed } ) => {
		// Turing answers the block's chat probe with chat off for the site.
		await page.route( '**/chat/enabled**', ( route ) =>
			route.fulfill( {
				json: { enabled: false, reason: 'GENAI_DISABLED' },
			} )
		);
		await page.goto(
			`/?page_id=${ seed.aiModePageId }&q=grant&mode=ai&c=shared-link`
		);
		await expect(
			block( page ).locator( '.viglet-turing-search__results li' ).first()
		).toBeVisible();
		await expect( aiTab( page ) ).toBeHidden();
		await expect(
			block( page ).locator( '.viglet-turing-search__ai' )
		).toBeHidden();
	}
);
