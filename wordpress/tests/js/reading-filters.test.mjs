// Turing T1439: a sentence's reading that empties the page is searched again without its
// values, keeping its ranges (a period, a price). Run with `npm run test:js`.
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
	site: 'events',
};

const { readingFilters } = await import( '../../src/public/search.js' );

test( 'only the filters the reading added are its own', () => {
	assert.deepEqual(
		readingFilters(
			[ 'site_key:events', 'tipo_evento:Exposição' ],
			[ 'site_key:events' ]
		),
		{ values: [ 'tipo_evento:Exposição' ], ranges: [] }
	);
} );

test( 'a period and a price are ranges, kept apart from the values', () => {
	assert.deepEqual(
		readingFilters(
			[
				'tipo:Vaga',
				'data_inicio:[* TO 2026-11-29T23:59:59Z]',
				'price:{100 TO 400]',
			],
			[]
		),
		{
			values: [ 'tipo:Vaga' ],
			ranges: [
				'data_inicio:[* TO 2026-11-29T23:59:59Z]',
				'price:{100 TO 400]',
			],
		}
	);
} );

test( 'a search with no reading has no filters of its own', () => {
	assert.deepEqual(
		readingFilters( [ 'site_key:events' ], [ 'site_key:events' ] ),
		{
			values: [],
			ranges: [],
		}
	);
	assert.deepEqual( readingFilters( undefined, undefined ), {
		values: [],
		ranges: [],
	} );
} );
