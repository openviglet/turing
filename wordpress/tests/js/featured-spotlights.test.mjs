// Turing T1455: the search block draws a pinned document once. A spotlight the results
// already lead with (`elevate`) gets no featured card; one the page does not carry keeps it.
// Run with `npm run test:js`.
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
globalThis.vigletTuringConfig = { url: 'https://turing.example', site: 'edu' };

const { featuredSpotlights } = await import( '../../src/public/search.js' );

const pinned = {
	referenceId: 'wp:post:7',
	url: 'https://example.org/cultural-space/',
};
const byUrl = { url: 'https://example.org/library/' };
const elsewhere = {
	referenceId: 'wp:post:11',
	url: 'https://example.org/museum/',
};

test( 'a spotlight the results lead with is not featured again', () => {
	const documents = [
		{ elevate: true, fields: { id: 'wp:post:7', url: pinned.url } },
		{ elevate: true, fields: { id: 'x', url: byUrl.url } },
		{ elevate: false, fields: { id: 'wp:post:11', url: elsewhere.url } },
	];
	assert.deepEqual(
		featuredSpotlights( [ pinned, byUrl, elsewhere ], documents ),
		[ elsewhere ]
	);
} );

test( 'a page without the pinned document keeps its featured card', () => {
	const pageTwo = [ { elevate: false, fields: { id: 'wp:post:7' } } ];
	assert.deepEqual( featuredSpotlights( [ pinned ], pageTwo ), [ pinned ] );
	assert.deepEqual( featuredSpotlights( [ pinned ], [] ), [ pinned ] );
	assert.deepEqual( featuredSpotlights( undefined, undefined ), [] );
} );
