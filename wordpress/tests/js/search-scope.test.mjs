// The scope a search reads across sibling sites (D303): every body the search block posts
// keeps `fqItemOperator: OR` across the site keys, including a search with an origin
// (`…/search/query?origin=404`) and one that copies the request Turing echoed with
// `fqItemOperator: NONE` (T1402). Run with `npm run test:js`.
import assert from 'node:assert/strict';
import { register } from 'node:module';
// The plugin has no vitest: Node's own runner needs nothing installed.
// eslint-disable-next-line vitest/no-import-node-test
import { test } from 'node:test';

register( './stubs/loader.mjs', import.meta.url );

globalThis.document = {
	documentElement: { lang: 'en' },
	readyState: 'complete',
	querySelectorAll: () => [],
	addEventListener: () => {},
};
globalThis.window = globalThis;
globalThis.vigletTuringConfig = {
	url: 'https://turing.example',
	site: 'shared',
	siteKey: 'institucional',
	sites: [
		{ key: 'projetos', label: 'Projetos', url: 'https://projetos.example' },
		{ key: 'iwl', label: 'IWL', url: 'https://iwl.example' },
	],
};

const { acrossBody, across } = await import( '../../src/public/search.js' );

const keys = [ 'site_key:institucional', 'site_key:projetos', 'site_key:iwl' ];
const query = '/sn/shared/search/query';

test( 'a structured search across the site keys asks for OR', () => {
	const body = acrossBody( query, { q: 'x', fq: keys } );
	assert.equal( body.fqItemOperator, 'OR' );
	assert.deepEqual( body.fq, keys );
} );

test( 'a search with an origin in its path still asks for OR', () => {
	const body = acrossBody( `${ query }?origin=404`, { q: 'x', fq: keys } );
	assert.equal( body.fqItemOperator, 'OR' );
} );

test( 'a search that copies the echoed NONE asks for OR', () => {
	for ( const echoed of [ 'NONE', 'none', '' ] ) {
		const body = acrossBody( `${ query }?origin=404`, {
			q: 'x',
			fq: keys,
			fqItemOperator: echoed,
		} );
		assert.equal( body.fqItemOperator, 'OR', `echoed ${ echoed }` );
	}
} );

test( 'an operator the caller chose is kept', () => {
	const body = acrossBody( query, {
		q: 'x',
		fq: keys,
		fqItemOperator: 'AND',
	} );
	assert.equal( body.fqItemOperator, 'AND' );
} );

test( 'one site picked needs no operator', () => {
	const body = acrossBody( query, { q: 'x', fq: [ 'site_key:projetos' ] } );
	assert.deepEqual( body.fq, [ 'site_key:projetos' ] );
	assert.equal( body.fqItemOperator, undefined );
} );

test( 'a path that is not a search is left alone', () => {
	const body = { q: 'x', fq: keys };
	assert.equal( acrossBody( '/sn/shared/chat', body ), body );
} );

test( 'a GET search with fqi.op=NONE asks for OR', () => {
	const fq = keys
		.map( ( f ) => `fq[]=${ encodeURIComponent( f ) }` )
		.join( '&' );
	const path = across( `/sn/shared/search?q=x&${ fq }&fqi.op=NONE` );
	assert.equal(
		new URLSearchParams( path.split( '?' )[ 1 ] ).get( 'fqi.op' ),
		'OR'
	);
} );

// Turing T1410: a search sent from a sibling site says so (`from`), and the results page
// prefers that site's documents, never a key outside its scope nor its own.
test( 'a visitor from a sibling site prefers that site, and nothing else does', async () => {
	const { preferenceFrom } = await import( '../../src/public/search.js' );
	assert.deepEqual( preferenceFrom( 'projetos' ), [ 'site_key:projetos' ] );
	assert.deepEqual( preferenceFrom( 'institucional' ), [] );
	assert.deepEqual( preferenceFrom( 'elsewhere' ), [] );
	assert.deepEqual( preferenceFrom( null ), [] );
} );

test( 'a results page on another site is told where the search started', async () => {
	const { withOrigin } = await import( '../../src/public/search.js' );
	globalThis.location = { host: 'institucional.example' };
	const away = withOrigin( new URL( 'https://projetos.example/busca/?q=x' ) );
	assert.equal( away.searchParams.get( 'from' ), 'institucional' );
	const here = withOrigin(
		new URL( 'https://institucional.example/busca/?q=x' )
	);
	assert.equal( here.searchParams.has( 'from' ), false );
} );

// Turing T1404: the research view draws the controller's state as cards and lists.
test( 'a research becomes steps, sections, a timeline and its sources once each', async () => {
	const { researchView } = await import( '../../src/public/search.js' );
	const view = researchView( {
		summary: 'Public health work',
		steps: [
			{ index: 0, question: 'Courses?', hits: 3 },
			{ index: 1, question: 'Projects?', hits: 0 },
			{ index: 2, question: 'Events?' },
		],
		sections: [
			{ title: 'Courses', text: 'Two courses [1].', citations: [ 1 ] },
		],
		uncovered: [ 'Budget' ],
		timeline: [
			{
				date: '2024-01-02',
				title: 'A',
				url: 'https://a.example',
				source: 2,
			},
		],
		sourceGroups: {
			page: [
				{ rank: 2, id: 'x', title: 'B', url: 'https://b.example' },
			],
			post: [
				{ rank: 1, id: 'y', title: null, url: 'https://c.example' },
				{ rank: 3, id: 'z', title: 'No link', url: null },
			],
		},
	} );
	assert.deepEqual(
		view.steps.map( ( s ) => [ s.done, s.empty ] ),
		[
			[ true, false ],
			[ true, true ],
			[ false, false ],
		]
	);
	assert.deepEqual(
		view.sources.map( ( s ) => [ s.rank, s.title ] ),
		[
			[ 1, 'https://c.example' ],
			[ 2, 'B' ],
		]
	);
	assert.equal( view.sections[ 0 ].text, 'Two courses [1].' );
	assert.deepEqual( view.uncovered, [ 'Budget' ] );
	assert.equal( view.timeline[ 0 ].date, '2024-01-02' );
	// Turing T1441: the date the timeline shows is the page language's, not the ISO.
	assert.equal(
		view.timeline[ 0 ].label,
		new Intl.DateTimeFormat( document.documentElement.lang || undefined, {
			dateStyle: 'medium',
			timeZone: 'UTC',
		} ).format( new Date( '2024-01-02' ) )
	);
	assert.notEqual( view.timeline[ 0 ].label, '2024-01-02' );
	assert.deepEqual(
		view.sources.map( ( s ) => s.host ),
		[ 'c.example', 'b.example' ]
	);
} );

// Turing T1404b: the overlay and the assistant open a research on the search page.
test( 'a research address searches the question and opens its research', async () => {
	const { researchUrl } = await import( '../../src/public/search.js' );
	globalThis.location = {
		host: 'institucional.example',
		href: 'https://institucional.example/',
	};
	const url = new URL(
		researchUrl(
			'https://institucional.example/busca/',
			'q',
			' saúde pública? '
		)
	);
	assert.equal( url.searchParams.get( 'q' ), 'saúde pública?' );
	assert.equal( url.searchParams.get( 'research' ), 'saúde pública?' );
	assert.equal( url.searchParams.has( 'from' ), false );
	assert.equal( researchUrl( '', 'q', 'x' ), '' );
	assert.equal(
		researchUrl( 'https://institucional.example/', 'q', ' ' ),
		''
	);
} );

// Turing T1440: a research's sources are numbered by first citation, the uncited after.
test( 'a research numbers its sources in the order its sections first cite them', async () => {
	const { researchView, citationParts, citationNumbers } =
		await import( '../../src/public/search.js' );
	const research = {
		sections: [
			{ title: 'A', text: 'Only the third [3].' },
			{
				title: 'B',
				text: 'Then the first [1], and the third again [3].',
			},
		],
		sourceGroups: {
			page: [
				{ rank: 1, id: 'a', title: 'One', url: 'https://one.example' },
				{ rank: 2, id: 'b', title: 'Two', url: 'https://two.example' },
				{
					rank: 3,
					id: 'c',
					title: 'Three',
					url: 'https://three.example',
				},
			],
		},
	};
	const view = researchView( research );
	assert.deepEqual(
		view.sources.map( ( s ) => [ s.number, s.rank, s.title ] ),
		[
			[ 1, 3, 'Three' ],
			[ 2, 1, 'One' ],
			[ 3, 2, 'Two' ],
		]
	);
	const numbers = citationNumbers(
		view.sections.map( ( s ) => s.text ),
		view.sources
	);
	const shown = citationParts(
		view.sections[ 1 ].text,
		view.sources,
		numbers
	)
		.filter( ( part ) => 'citation' === part.type )
		.map( ( part ) => [ part.number, part.rank ] );
	assert.deepEqual( shown, [
		[ 2, 1 ],
		[ 1, 3 ],
	] );
} );

// Turing T1443: the block's facet order first, the rest in Turing's, and no facet that
// cannot narrow when the block asks.
test( 'facets follow the block order and a single value facet hides until chosen', async () => {
	const { arrangeFacets } = await import( '../../src/public/search.js' );
	const facet = ( name, values, selectedCount = 0 ) => ( {
		name,
		items: Array.from( { length: values }, () => ( {} ) ),
		selectedCount,
	} );
	const facets = [
		facet( 'author', 3 ),
		facet( 'site_key', 1 ),
		facet( 'event_type', 4 ),
		facet( 'when', 1, 1 ),
	];
	assert.deepEqual(
		arrangeFacets( facets, [ 'event_type', 'when' ], true ).map(
			( f ) => f.name
		),
		[ 'event_type', 'when', 'author', 'site_key' ]
	);
	assert.deepEqual(
		arrangeFacets( facets, [], false ).map( ( f ) => f.name ),
		[ 'author', 'event_type', 'when' ]
	);
} );
