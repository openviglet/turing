// Copies the Turing JS SDK's ES module into src/admin/build/, where the plugin registers it
// as the `@viglet/turing-sdk` script module. The SDK is one zero-dependency file, so it is
// shipped as built rather than rebundled. Run by `npm run build`.
//
// The SDK is read from this repository's workspace (frontend/packages/sdk), not from npm,
// so the plugin ships the SDK of its own commit. A checkout with no SDK build, or with one
// older than the SDK's sources, gets a fresh one here (T1392): a stale build would ship the
// SDK of an older commit, whatever this one changed.
import { execSync } from 'node:child_process';
import {
	copyFileSync,
	existsSync,
	mkdirSync,
	readdirSync,
	readFileSync,
	statSync,
	writeFileSync,
} from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { sdkVersion } from './sdk-version.mjs';

const root = join( dirname( fileURLToPath( import.meta.url ) ), '..' );
const frontend = join( root, '..', 'frontend' );
const sdkDir = join( frontend, 'packages', 'sdk' );
const sdkFile = join( sdkDir, 'dist', 'turing-sdk.js' );

/**
 * The newest modification time under a path, in milliseconds; 0 when it is missing.
 *
 * @param {string} path A file or a folder.
 * @return {number} The newest mtime found.
 */
function newest( path ) {
	if ( ! existsSync( path ) ) {
		return 0;
	}
	const stat = statSync( path );
	if ( ! stat.isDirectory() ) {
		return stat.mtimeMs;
	}
	return readdirSync( path ).reduce(
		( latest, name ) => Math.max( latest, newest( join( path, name ) ) ),
		0
	);
}

const sources = Math.max(
	newest( join( sdkDir, 'src' ) ),
	newest( join( sdkDir, 'package.json' ) ),
	newest( join( sdkDir, 'vite.config.ts' ) )
);
const stale = existsSync( sdkFile ) && statSync( sdkFile ).mtimeMs < sources;
if ( ! existsSync( sdkFile ) || stale ) {
	process.stdout.write(
		stale
			? 'The SDK build is older than its sources: rebuilding @viglet/turing-sdk in frontend/\n'
			: 'No SDK build yet: building @viglet/turing-sdk in frontend/\n'
	);
	try {
		execSync( 'pnpm --filter @viglet/turing-sdk build', {
			cwd: frontend,
			stdio: 'inherit',
		} );
	} catch {
		process.stderr.write(
			'Could not build the SDK: run `pnpm install` and `pnpm --filter @viglet/turing-sdk build` in frontend/.\n'
		);
		process.exit( 1 );
	}
}
const { version } = JSON.parse(
	readFileSync( join( sdkDir, 'package.json' ), 'utf8' )
);

const out = join( root, 'src', 'admin', 'build' );
mkdirSync( out, { recursive: true } );
copyFileSync( sdkFile, join( out, 'turing-sdk.js' ) );
// The version the PHP side registers the module with: the package version alone is the same
// across commits, so the file's hash makes each rebuild reach a browser that cached the last.
writeFileSync(
	join( out, 'turing-sdk.asset.php' ),
	`<?php return array( 'version' => '${ sdkVersion(
		version,
		readFileSync( sdkFile )
	) }' );\n`
);
process.stdout.write(
	`@viglet/turing-sdk ${ version } -> src/admin/build/turing-sdk.js\n`
);
