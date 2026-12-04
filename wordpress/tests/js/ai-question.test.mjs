// What the search block's AI mode asks (T1408): the visitor's own sentence, not the words
// left once the reading took its filters out, so Turing reads the filters (a date range
// included) again. Run with `npm run test:js`.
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
globalThis.vigletTuringConfig = { url: 'https://turing.example', site: 'site' };

const { askedSentence } = await import( '../../src/public/search.js' );

test( 'after a reading, AI mode asks the sentence before it', () => {
	assert.equal(
		askedSentence( { q: 'palestras em dezembro' }, null, 'palestras' ),
		'palestras em dezembro'
	);
} );

test( 'with no reading, AI mode asks what is in the box', () => {
	assert.equal(
		askedSentence( null, null, 'palestras em dezembro' ),
		'palestras em dezembro'
	);
} );

test( 'a reading of an empty search does not ask the wildcard', () => {
	assert.equal( askedSentence( { q: '*' }, null, 'cursos' ), 'cursos' );
} );

test( 'on a reload, AI mode asks the sentence the address kept', () => {
	const address = { asked: 'palestras em dezembro', q: 'palestras' };
	assert.equal(
		askedSentence( null, address, 'palestras' ),
		'palestras em dezembro'
	);
} );

test( 'a new search drops the sentence the address kept', () => {
	const address = { asked: 'palestras em dezembro', q: 'palestras' };
	assert.equal( askedSentence( null, address, 'cursos' ), 'cursos' );
} );
