// Turing T1479: a result that stands for one work indexed by several sources lists the other
// copies under its card as "Also on <site>", each a link. Run with `npm run test:js`.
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
	href: 'https://projects.example.org/',
	origin: 'https://projects.example.org',
};
globalThis.vigletTuringConfig = {
	url: 'https://turing.example',
	site: 'edu',
	siteKey: 'projects',
	siteLabel: 'Projects',
	sites: [ { key: 'news', label: 'News', url: 'https://news.example.org/' } ],
};

const { alsoIn } = await import( '../../src/public/search.js' );

const handle = 'https://repo.example.org/handle/1/147';

test( 'the copies other than the result itself, named by their site', () => {
	const cluster = {
		canonicalId: 'item-147',
		size: 3,
		duplicate: true,
		members: [
			{ id: 'item-147', url: handle, source: 'Repository' },
			{
				id: 'projects:post:7',
				url: 'https://projects.example.org/report/',
				source: 'WordPress',
			},
			{
				id: 'news:post:9',
				url: 'https://news.example.org/report/',
				source: 'WordPress',
			},
		],
	};

	assert.deepEqual( alsoIn( cluster, 'item-147' ), [
		{
			key: 'projects:post:7',
			url: 'https://projects.example.org/report/',
			label: 'Projects',
		},
		{
			key: 'news:post:9',
			url: 'https://news.example.org/report/',
			label: 'News',
		},
	] );
} );

test( 'a copy from a source with no site key is named by its source, else its host', () => {
	const cluster = {
		duplicate: true,
		members: [
			{ id: 'projects:post:7', url: 'https://projects.example.org/report/' },
			{ id: 'item-147', url: handle, source: 'Repository' },
			{ id: 'item-148', url: 'https://repo.example.org/handle/1/148' },
		],
	};

	assert.deepEqual(
		alsoIn( cluster, 'projects:post:7' ).map( ( copy ) => copy.label ),
		[ 'Repository', 'repo.example.org' ]
	);
} );

test( 'a result with no duplicate, or a cluster of one, lists nothing', () => {
	assert.deepEqual( alsoIn( undefined, 'a' ), [] );
	assert.deepEqual(
		alsoIn( { duplicate: false, members: [ { id: 'a', url: 'u' } ] }, 'a' ),
		[]
	);
	assert.deepEqual(
		alsoIn( { duplicate: true, members: [ { id: 'b' } ] }, 'a' ),
		[]
	);
} );
