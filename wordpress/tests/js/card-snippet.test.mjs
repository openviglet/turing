// Turing T1484: a result whose description holds no match shows the passage of the field that
// does, its page label set apart and cut around the match. Run with `npm run test:js`.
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
globalThis.location = {
	href: 'https://school.example.org/',
	origin: 'https://school.example.org',
};
globalThis.vigletTuringConfig = { url: 'https://turing.example', site: 'edu' };

const { snippetParts, snippetSource } =
	await import( '../../src/public/search.js' );

const skip = [ 'id', 'title', 'url', 'type', 'description', 'abstract' ];

test( 'the description wins when it holds the match', () => {
	assert.deepEqual(
		snippetSource(
			'A <mark>report</mark>',
			{ text: 'the <mark>report</mark>' },
			{ skip }
		),
		{ html: 'A <mark>report</mark>', passage: false }
	);
} );

test( 'a filter-named field comes first, then text, then others by name', () => {
	const fields = {
		zeta: 'z <mark>x</mark>',
		alpha: 'a <mark>x</mark>',
		text: 't <mark>x</mark>',
		text_pages: [ 'p. 1: none', 'p. 3: the <mark>x</mark>' ],
		title: 'The <mark>x</mark>',
	};
	assert.equal(
		snippetSource( 'Abstract', fields, { fields: [ 'text_pages' ], skip } )
			.html,
		'p. 3: the <mark>x</mark>'
	);
	assert.equal(
		snippetSource( 'Abstract', fields, { skip } ).html,
		't <mark>x</mark>'
	);
	delete fields.text;
	assert.equal(
		snippetSource( 'Abstract', fields, { skip } ).html,
		'a <mark>x</mark>'
	);
} );

test( 'no marked field keeps the description, and the title never stands in', () => {
	assert.deepEqual(
		snippetSource( 'Abstract', { title: 'The <mark>x</mark>' }, { skip } ),
		{ html: 'Abstract', passage: false }
	);
} );

test( 'a label the pattern matches is set apart', () => {
	const parts = [
		{ text: 'p. 3: os ', mark: false },
		{ text: 'notificantes', mark: true },
	];
	assert.deepEqual( snippetParts( parts, { label: '^p\\. \\d+: ' } ), {
		label: 'p. 3',
		parts: [
			{ text: 'os ', mark: false },
			{ text: 'notificantes', mark: true },
		],
	} );
	assert.equal( snippetParts( parts, {} ).label, '' );
	assert.equal( snippetParts( parts, { label: '(' } ).label, '' );
} );

test( 'a long passage is cut around its first match, an ellipsis where cut', () => {
	const before = 'palavra '.repeat( 80 );
	const after = ' fim'.repeat( 80 );
	const { parts } = snippetParts(
		[
			{ text: before, mark: false },
			{ text: 'achado', mark: true },
			{ text: after, mark: false },
		],
		{}
	);
	const text = parts.map( ( part ) => part.text ).join( '' );
	assert.ok( text.startsWith( '…' ) && text.endsWith( '…' ), text );
	assert.ok( parts.some( ( part ) => part.mark && 'achado' === part.text ) );
	assert.ok( text.length <= 282, String( text.length ) );
} );
