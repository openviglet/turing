<?php
/**
 * The front-end script modules against the SDK they were built beside (Turing T1430).
 *
 * In a release zip the SDK in admin/build/ and the modules in public/ come from one commit.
 * A plugin run from a checkout can disagree with itself: a pull brings new public/*.js, while
 * the gitignored admin/build/turing-sdk.js stays what the last `npm run build` copied. A
 * module that imports a name the SDK does not export then fails to load in the browser, and
 * every module importing it with it, with nothing on the server to say so.
 *
 * @package Viglet_Turing
 */

/**
 * Reads the modules' named imports and the SDK's exports from the files the plugin serves,
 * so the check needs neither Node nor the SDK's sources (a container mounts only the plugin).
 */
class Viglet_Turing_Front_Modules {

	/** The built SDK, as copy-sdk.mjs writes it. */
	public const SDK = 'admin/build/turing-sdk.js';

	/** The module that configures the SDK for this site and re-exports it. */
	public const SEARCH = 'public/search.js';

	/**
	 * What each front-end module imports that is not there to import: per module (relative
	 * to the plugin folder), the names neither the built SDK nor search.js export. Empty when
	 * everything links, and when the SDK is not built at all, which the admin pages already
	 * report.
	 *
	 * @param string $dir The plugin folder, ending in a slash.
	 * @return array<int, array{module: string, names: string[]}>
	 */
	public static function missing( string $dir = VIGLET_TURING_DIR ): array {
		$sdk_source = self::read( $dir . self::SDK );
		if ( null === $sdk_source ) {
			return array();
		}
		$sdk    = self::exports( $sdk_source );
		$search = self::read( $dir . self::SEARCH ) ?? '';
		// search.js re-exports the SDK whole, beside what it defines itself.
		$provided = array(
			'@viglet/turing-sdk'   => $sdk,
			'viglet-turing/search' => array_merge(
				self::exports( $search ),
				preg_match( "#export\s*\*\s*from\s*['\"]@viglet/turing-sdk['\"]#", $search ) ? $sdk : array()
			),
		);

		$missing = array();
		$modules = glob( $dir . 'public/*.js' );
		foreach ( false === $modules ? array() : $modules as $file ) {
			$names = array();
			foreach ( self::imports( (string) self::read( $file ) ) as $specifier => $imported ) {
				$names = array_merge( $names, array_diff( $imported, $provided[ $specifier ] ) );
			}
			if ( $names ) {
				$missing[] = array(
					'module' => 'public/' . basename( $file ),
					'names'  => array_values( array_unique( $names ) ),
				);
			}
		}
		return $missing;
	}

	/**
	 * The version a front-end file is registered with: its modification time, so a rebuild
	 * or a pull reaches a browser that cached the old file under the same plugin version.
	 *
	 * @param string $relative The file, relative to the plugin folder.
	 */
	public static function version( string $relative ): string {
		$file = VIGLET_TURING_DIR . $relative;
		$time = file_exists( $file ) ? filemtime( $file ) : false;
		return false === $time ? VIGLET_TURING_VERSION : VIGLET_TURING_VERSION . '.' . $time;
	}

	/**
	 * The names a module imports from the SDK or from search.js, per specifier.
	 *
	 * @param string $source A module's text.
	 * @return array<string, string[]>
	 */
	public static function imports( string $source ): array {
		$imports = array();
		preg_match_all( "#import\s*\{([^}]*)\}\s*from\s*['\"](@viglet/turing-sdk|viglet-turing/search)['\"]#", $source, $matches, PREG_SET_ORDER );
		foreach ( $matches as $match ) {
			$names                = array_map(
				static fn ( string $item ): string => preg_split( '/\s+as\s+/', $item )[0],
				self::items( $match[1] )
			);
			$imports[ $match[2] ] = array_merge( $imports[ $match[2] ] ?? array(), $names );
		}
		return $imports;
	}

	/**
	 * The names a module exports: `export { a as b }` clauses (the SDK build ends in one) and
	 * declarations (`export function x`, `export const y`).
	 *
	 * @param string $source A module's text.
	 * @return string[]
	 */
	public static function exports( string $source ): array {
		$names = array();
		preg_match_all( '#export\s*\{([^}]*)\}#', $source, $clauses );
		foreach ( $clauses[1] as $clause ) {
			foreach ( self::items( $clause ) as $item ) {
				$parts   = preg_split( '/\s+as\s+/', $item );
				$names[] = end( $parts );
			}
		}
		preg_match_all( '#export\s+(?:async\s+)?(?:function\*?|const|let|var|class)\s+([A-Za-z_$][\w$]*)#', $source, $declared );
		return array_values( array_unique( array_merge( $names, $declared[1] ) ) );
	}

	/**
	 * The comma-separated items of an import or export clause, comments and blanks dropped.
	 *
	 * @param string $clause What the braces hold.
	 * @return string[]
	 */
	private static function items( string $clause ): array {
		$clause = (string) preg_replace( '#/\*.*?\*/|//[^\n]*#s', '', $clause );
		return array_values(
			array_filter(
				array_map( 'trim', explode( ',', $clause ) ),
				static fn ( string $item ): bool => '' !== $item
			)
		);
	}

	/**
	 * A file's text, or null when it cannot be read.
	 *
	 * @param string $file The path.
	 */
	private static function read( string $file ): ?string {
		if ( ! is_readable( $file ) ) {
			return null;
		}
		$text = file_get_contents( $file ); // phpcs:ignore WordPress.WP.AlternativeFunctions.file_get_contents_file_get_contents -- a local plugin file.
		return false === $text ? null : $text;
	}
}
