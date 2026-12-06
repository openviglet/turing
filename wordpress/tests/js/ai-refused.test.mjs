// Which 429 a visitor met (Turing T1424): a spent AI budget is a 429 typed `quota-exhausted`;
// asking too often is a 429 typed `rate-limited`, or a proxy's with no problem at all, and
// says to wait instead. Run with `npm run test:js`.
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

const { isAiPaused, isRateLimited } =
	await import( '../../src/public/search.js' );

const quota = { type: 'tag:viglet.com,2026:errors/quota-exhausted' };
const rate = {
	type: 'tag:viglet.com,2026:errors/rate-limited',
	retryAfter: 30,
};

test( 'a thrown 429 reads the problem it carries', () => {
	assert.equal( isAiPaused( { status: 429, problem: quota } ), true );
	assert.equal( isRateLimited( { status: 429, problem: quota } ), false );
	assert.equal( isAiPaused( { status: 429, problem: rate } ), false );
	assert.equal( isRateLimited( { status: 429, problem: rate } ), true );
} );

test( "a controller's text reads the problem passed beside it", () => {
	assert.equal( isAiPaused( 'HTTP 429', quota ), true );
	assert.equal( isAiPaused( 'HTTP 429: Too Many Requests', rate ), false );
	assert.equal( isRateLimited( 'HTTP 429: Too Many Requests', rate ), true );
} );

test( "a proxy's 429 with no problem is not a spent budget", () => {
	assert.equal( isAiPaused( 'HTTP 429' ), false );
	assert.equal( isRateLimited( 'HTTP 429' ), true );
	assert.equal( isAiPaused( { status: 429 } ), false );
} );

test( 'anything but a 429 is neither', () => {
	assert.equal( isAiPaused( 'HTTP 500', quota ), false );
	assert.equal( isRateLimited( 'HTTP 500' ), false );
	assert.equal( isRateLimited( { status: 503, problem: rate } ), false );
	assert.equal( isRateLimited( null ), false );
} );
