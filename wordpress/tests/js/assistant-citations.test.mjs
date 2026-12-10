// Turing T1456: the assistant numbers an answer's [n] markers 1..n in the order it first
// cites them, as the search block does (T1440), and lists its sources under the same
// numbers. A marker naming no source stays text. Run with `npm run test:js`.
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
globalThis.location = new URL( 'https://example.org/' );
globalThis.addEventListener = () => {};
globalThis.vigletTuringConfig = {
	url: 'https://turing.example',
	site: 'edu',
	home: 'https://example.org/',
};

const { citableOf, sourcesOf } =
	await import( '../../src/public/assistant.js' );
const { citationParts } = await import( '../../src/public/search.js' );

const sources = Array.from( { length: 9 }, ( _, i ) => ( {
	rank: i + 1,
	title: `Page ${ i + 1 }`,
	url: `https://example.org/page-${ i + 1 }/`,
} ) );

test( 'an answer citing [7] shows [1] and lists that source as 1', () => {
	const message = {
		content: 'The library opens from 8am to 9.30pm [7].',
		sources,
	};
	const citable = citableOf( message );
	const parts = citationParts( message.content, citable );
	const cite = parts.find( ( part ) => 'citation' === part.type );
	assert.equal( cite.number, 1 );
	assert.equal( cite.rank, 7 );
	const listed = sourcesOf( message, citable );
	assert.deepEqual(
		listed.map( ( s ) => [ s.number, s.title ] ),
		[ [ 1, 'Page 7' ] ]
	);
} );

test( 'markers are numbered in the order the answer first cites them', () => {
	const message = { content: 'First [3], then [1], [3] again.', sources };
	const listed = sourcesOf( message, citableOf( message ) );
	assert.deepEqual(
		listed.map( ( s ) => [ s.number, s.title ] ),
		[
			[ 1, 'Page 3' ],
			[ 2, 'Page 1' ],
		]
	);
} );

test( 'a marker naming no source, or cut off mid-stream, stays text', () => {
	const message = { content: 'Unknown [42] and streaming [2', sources };
	const parts = citationParts( message.content, citableOf( message ) );
	assert.deepEqual( parts, [
		{ type: 'text', text: 'Unknown [42] and streaming [2' },
	] );
	assert.deepEqual( sourcesOf( message, citableOf( message ) ), [] );
} );

test( "an answer with the provider's own citations is unchanged", () => {
	const message = {
		content: 'Answer [1].',
		sources,
		citations: [
			{ url: 'https://example.org/page-5/', documentTitle: 'Five' },
		],
	};
	assert.deepEqual( citableOf( message ), [] );
	assert.deepEqual(
		sourcesOf( message, [] ).map( ( s ) => [ s.number, s.title ] ),
		[ [ 1, 'Five' ] ]
	);
} );
