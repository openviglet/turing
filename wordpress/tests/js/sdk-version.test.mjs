// Turing T1430 — the SDK module's version changes with the built file's bytes, not only when
// its package version is published. Run with `npm run test:js`.
import assert from 'node:assert/strict';
// The plugin has no vitest: Node's own runner needs nothing installed.
// eslint-disable-next-line vitest/no-import-node-test
import { test } from 'node:test';
import { sdkVersion } from '../../bin/sdk-version.mjs';

test( 'two builds under one package version get two versions', () => {
	const before = sdkVersion(
		'2026.3.18',
		Buffer.from( 'export { a as search };' )
	);
	const after = sdkVersion(
		'2026.3.18',
		Buffer.from( 'export { a as search, b as citationParts };' )
	);

	assert.match( before, /^2026\.3\.18\.[0-9a-f]{12}$/ );
	assert.notEqual( before, after );
} );

test( 'the same bytes give the same version', () => {
	const bytes = Buffer.from( 'export { a as search };' );

	assert.equal( sdkVersion( '1.0.0', bytes ), sdkVersion( '1.0.0', bytes ) );
} );
