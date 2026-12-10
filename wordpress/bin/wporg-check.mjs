// The WordPress.org review's findings held as a gate. The pre-review of 3 Nov 2026 flagged
// unescaped output, nonces, bundled translations and load_plugin_textdomain() in a package that
// PHPCS and Plugin Check had both passed: they honour `phpcs:ignore`, the reviewers' tools do not,
// and the zip uploaded was the GitHub one. So this checks what the review reads.
//
//   node bin/wporg-check.mjs                      the source rules
//   node bin/wporg-check.mjs --package <folder>   and the unzipped WordPress.org package
//                                                 (bin/build-zip.sh --wporg)
//
// Exits non-zero, naming each finding, on any of them.
import { existsSync, readdirSync, readFileSync, statSync } from 'node:fs';
import { join, relative } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join( fileURLToPath( import.meta.url ), '..', '..' );
const src = join( root, 'src' );
const findings = [];
const find = ( file, line, text ) =>
	findings.push(
		`${ relative( root, file ).replace( /\\/g, '/' ) }${
			line ? `:${ line }` : ''
		}: ${ text }`
	);

/**
 * Every PHP file under a folder, the admin build left out (generated).
 *
 * @param {string} dir The folder.
 * @return {string[]} The files.
 */
const phpFiles = ( dir ) =>
	readdirSync( dir ).flatMap( ( name ) => {
		const path = join( dir, name );
		if ( statSync( path ).isDirectory() ) {
			return 'build' === name ? [] : phpFiles( path );
		}
		return name.endsWith( '.php' ) ? [ path ] : [];
	} );

// Output printed unescaped on purpose. Empty since the review of 10 Nov 2026, which flagged
// both silencers this map once allowed (the search block's $content, the assistant's
// render_block()): a reason in a comment does not satisfy the reviewers, escaping late does.
// Block HTML goes through wp_kses( $html, Viglet_Turing_Kses::block_html() ).
const unescapedAllowed = {};
// An echo of a bare variable, or of a call that is not an escaper: what the reviewers'
// heuristic flags, silencer or not.
const escapers =
	/^(?:esc_[a-z_]+|wp_kses(?:_post|_data)?|absint|intval|wp_json_encode|wp_nonce_field|get_submit_button)$/;
// Request input read straight from a superglobal, per file: each is one the reviewers ask a
// nonce for. The ones below are public, read-only search parameters (q, s, sort, fq, pg,
// scope, the compare ids, the image id, and `from`, the post AI mode was opened from, whose
// first questions it offers: Turing T1460) that a nonce would break on shareable and cached
// URLs, and the reply to the review says so. A new read fails here until it is justified;
// $_POST and $_REQUEST are never read (writes go through REST routes or the Settings API).
const getReadsAllowed = {
	'src/blocks/compare/render.php': 1,
	'src/blocks/search/render.php': 1,
	'src/includes/class-viglet-turing-native-search.php': 5,
	'src/includes/class-viglet-turing-search-block.php': 4,
	'src/includes/class-viglet-turing-search.php': 3,
};
// REST routes open to anyone (`__return_true`), by file: each is a visitor's read, and the
// reply to the review names it. A new public route fails here until it is justified.
const publicRoutesAllowed = {
	// public-config (the search block's settings), compare/summary (published products
	// only, a password-protected one only once its password is entered: the review of 19 Nov
	// 2026; cached by Turing), ai-paused (a throttled probe of Turing's AI budget).
	'src/viglet-turing.php': 3,
};
// Where load_plugin_textdomain() may stand: the loader the WordPress.org package leaves out.
const textdomainAllowed = new Set( [
	'src/includes/bundled-translations.php',
] );
// Where an admin notice may be hooked (Guideline 11): the plugin's own screens only.
const noticesAllowed = new Set( [
	'src/includes/class-viglet-turing-admin.php',
] );

const unescaped = {};
const getReads = {};
const publicRoutes = {};
for ( const file of phpFiles( src ) ) {
	const name = relative( root, file ).replace( /\\/g, '/' );
	// The review of 26 Nov 2026: a spotlight sends each post's title and excerpt to public
	// search results, so the code that builds one must keep out what a visitor cannot open.
	const whole = readFileSync( file, 'utf8' );
	if (
		whole.includes( 'turSNSiteSpotlightDocuments' ) &&
		! (
			whole.includes( 'is_post_publicly_viewable(' ) &&
			/post_password/.test( whole )
		)
	) {
		find(
			file,
			0,
			'a spotlight promotes posts without checking them: keep only is_post_publicly_viewable() posts with no password'
		);
	}
	readFileSync( file, 'utf8' )
		.split( '\n' )
		.forEach( ( text, n ) => {
			const line = n + 1;
			const code = text.replace( /\/\/.*$/, '' );
			const echoed = code.match(
				/\becho\s+(\$[\w[\]'"-]+\s*;|([a-z_]\w*)\s*\()/i
			);
			if (
				echoed &&
				( ! echoed[ 2 ] || ! escapers.test( echoed[ 2 ] ) )
			) {
				find(
					file,
					line,
					'echo of an unescaped value: escape it as it is printed (esc_html, esc_attr, esc_url, wp_kses)'
				);
			}
			// The review of 19 Nov 2026: a filter callback returned render_block() joined to
			// the content, unescaped. Hold the block in a variable and return it through wp_kses().
			if ( /(?:\.|\breturn)\s*render_block\s*\(/.test( code ) ) {
				find(
					file,
					line,
					'render_block() returned or joined unescaped: pass it through wp_kses( $html, Viglet_Turing_Kses::block_html() )'
				);
			}
			// The same review (Guidelines 7 and 9): tracking must be off until the visitor opts in.
			if (
				/apply_filters\(\s*'viglet_turing_tracking_consent'\s*,\s*true\b/.test(
					code
				)
			) {
				find(
					file,
					line,
					'visitors counted as consenting by default: the tracking-consent filter must default to false'
				);
			}
			if ( /\$_(?:POST|REQUEST)\b/.test( code ) ) {
				find(
					file,
					line,
					'$_POST/$_REQUEST read: take the input through a REST route with a permission_callback, or the Settings API'
				);
			}
			const reads = code.match( /\$_GET\b/g )?.length ?? 0;
			if ( reads ) {
				getReads[ name ] = ( getReads[ name ] ?? 0 ) + 1;
			}
			if ( /'permission_callback'\s*=>\s*'__return_true'/.test( code ) ) {
				publicRoutes[ name ] = ( publicRoutes[ name ] ?? 0 ) + 1;
			}
			const silencer = text.match(
				/phpcs:(?:ignore|disable)\b[^\n]*WordPress\.Security\.[\w.]+/
			);
			if ( silencer && ! /\s--\s*\S/.test( text ) ) {
				find(
					file,
					line,
					'a WordPress.Security silencer with no reason: add " -- why" on the same line'
				);
			}
			if (
				/phpcs:(?:ignore|disable)\b[^\n]*WordPress\.Security\.EscapeOutput/.test(
					text
				)
			) {
				unescaped[ name ] = ( unescaped[ name ] ?? 0 ) + 1;
			}
			if (
				/\bload_plugin_textdomain\s*\(/.test( text ) &&
				! textdomainAllowed.has( name )
			) {
				find(
					file,
					line,
					'load_plugin_textdomain() outside bundled-translations.php: WordPress.org loads the translations itself'
				);
			}
			if (
				/['"](?:network_)?admin_notices['"]/.test( text ) &&
				! noticesAllowed.has( name )
			) {
				find(
					file,
					line,
					"an admin notice outside the admin class (Guideline 11): keep notices to the plugin's own screens"
				);
			}
		} );
}
for ( const [ name, count ] of Object.entries( unescaped ) ) {
	if ( count > ( unescapedAllowed[ name ] ?? 0 ) ) {
		find(
			join( root, name ),
			0,
			`${ count } unescaped output silencer(s), ${
				unescapedAllowed[ name ] ?? 0
			} allowed: escape the output (esc_html, esc_attr, esc_url, wp_kses_post)`
		);
	}
}
for ( const [ name, count ] of Object.entries( getReads ) ) {
	if ( count > ( getReadsAllowed[ name ] ?? 0 ) ) {
		find(
			join( root, name ),
			0,
			`${ count } line(s) reading $_GET, ${
				getReadsAllowed[ name ] ?? 0
			} allowed: a state change needs a nonce and a capability check; a public read goes in getReadsAllowed with its reason, and in the reply to the review`
		);
	}
}
for ( const [ name, count ] of Object.entries( publicRoutes ) ) {
	if ( count > ( publicRoutesAllowed[ name ] ?? 0 ) ) {
		find(
			join( root, name ),
			0,
			`${ count } public REST route(s), ${
				publicRoutesAllowed[ name ] ?? 0
			} allowed: give it a permission_callback with current_user_can(), or justify it in publicRoutesAllowed`
		);
	}
}

// The package as uploaded: unzipped bin/build-zip.sh --wporg output.
const packageAt = process.argv.includes( '--package' )
	? process.argv[ process.argv.indexOf( '--package' ) + 1 ]
	: null;
if ( packageAt ) {
	if ( ! existsSync( join( packageAt, 'viglet-turing.php' ) ) ) {
		find(
			packageAt,
			0,
			'not the plugin folder: pass the viglet-turing-search/ folder inside the zip'
		);
	} else {
		const files = ( dir ) =>
			readdirSync( dir ).flatMap( ( name ) => {
				const path = join( dir, name );
				return statSync( path ).isDirectory()
					? files( path )
					: [ path ];
			} );
		for ( const file of files( packageAt ) ) {
			const name = relative( packageAt, file ).replace( /\\/g, '/' );
			if ( /\.(po|mo|l10n\.php)$|^languages\/.+\.json$/.test( name ) ) {
				find(
					file,
					0,
					'a translation file in the package: translate.wordpress.org serves them (build with --wporg)'
				);
			}
			if ( 'includes/bundled-translations.php' === name ) {
				find(
					file,
					0,
					'the bundled-translations loader is in the package: build it with bin/build-zip.sh --wporg'
				);
			}
			if (
				name.endsWith( '.php' ) &&
				/\bload_plugin_textdomain\s*\(/.test(
					readFileSync( file, 'utf8' )
				)
			) {
				find(
					file,
					0,
					'load_plugin_textdomain() in the package: not needed on WordPress.org'
				);
			}
		}
		const readme = join( packageAt, 'readme.txt' );
		const version = readFileSync(
			join( packageAt, 'viglet-turing.php' ),
			'utf8'
		).match( /^\s*\*\s*Version:\s*(\S+)/m )?.[ 1 ];
		const stable = existsSync( readme )
			? readFileSync( readme, 'utf8' ).match(
					/^Stable tag:\s*(\S+)/m
				)?.[ 1 ]
			: null;
		if ( ! stable ) {
			find( readme, 0, 'no readme.txt with a Stable tag in the package' );
		} else if ( stable !== version ) {
			find(
				readme,
				0,
				`Stable tag ${ stable } is not the plugin's Version ${ version }`
			);
		}
	}
}

if ( findings.length ) {
	process.stderr.write(
		`wporg-check: ${ findings.length } finding(s)\n${ findings
			.map( ( f ) => `  ${ f }` )
			.join( '\n' ) }\n`
	);
	process.exit( 1 );
}
process.stdout.write(
	`wporg-check: no finding in the source${
		packageAt ? ' or the package' : ''
	}\n`
);
