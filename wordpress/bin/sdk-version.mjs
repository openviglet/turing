// The version the plugin registers the `@viglet/turing-sdk` script module with (Turing T1430).
// The SDK's package version moves only when it is published to npm, so two builds of different
// commits can share it; a hash of the built file's bytes makes every rebuild a new URL, and a
// browser that cached the old file fetches the new one.
import { createHash } from 'node:crypto';

/**
 * The SDK's package version, then the first 12 hex digits of the built file's SHA-256.
 *
 * @param {string}            version The SDK's package.json version.
 * @param {Buffer|Uint8Array} bytes   The built file.
 * @return {string} For example `2026.3.18.3f9a0c1d2e4b`.
 */
export function sdkVersion( version, bytes ) {
	const hash = createHash( 'sha256' ).update( bytes ).digest( 'hex' );
	return `${ version }.${ hash.slice( 0, 12 ) }`;
}
