<?php
/**
 * Viglet Turing Settings
 *
 * The plugin's settings: the stored option under the defaults, with the connection values a
 * deploy can set from outside WordPress laid over them.
 *
 * @package Viglet_Turing
 */

if ( ! defined( 'ABSPATH' ) ) {
	exit;
}

/**
 * Reads and writes the settings, and says where each connection value came from.
 *
 * A value set by a constant (in wp-config.php) or an environment variable of the same name
 * wins over the option, is read-only in the admin, and is never written to the database:
 * a container configured from its environment needs no wp-admin step, and the API key
 * stays out of every database backup.
 */
class Viglet_Turing_Settings {

	/** Each overridable setting and the constant or environment variable that sets it. */
	public const OVERRIDES = array(
		'server_url'       => 'VIGLET_TURING_TURING_URL',
		'site_name'        => 'VIGLET_TURING_TURING_SITE',
		'api_key'          => 'VIGLET_TURING_TURING_API_KEY',
		'locale'           => 'VIGLET_TURING_TURING_LOCALE',
		'site_key'         => 'VIGLET_TURING_SITE_KEY',
		'public_url'       => 'VIGLET_TURING_PUBLIC_URL',
		'search_url'       => 'VIGLET_TURING_SEARCH_URL',
		// The sibling sites this one also searches (D303), as search_sites() reads them.
		'search_site_keys' => 'VIGLET_TURING_SEARCH_SITE_KEYS',
	);

	/** The settings a fresh install starts from. */
	public const DEFAULTS = array(
		'server_url'          => 'http://localhost:2700',
		'site_name'           => 'default',
		'site_key'            => '',
		// Other sites' keys on the same SN site that this one also searches (D303): {key, label, url}.
		'search_site_keys'    => array(),
		'api_key'             => '',
		'locale'              => 'en_US',
		// The URL the browser reaches Turing at, when it differs from server_url (the search blocks).
		'public_url'          => '',
		'source_app'          => 'wordpress',
		'index_posts'         => 1,
		'index_pages'         => 1,
		'index_custom_types'  => array(),
		'index_comments'      => 0,
		// Opt-in (D309): PDF attachments of the posts in search, as documents of their own.
		'index_pdfs'          => 0,
		'index_custom_fields' => '',
		'index_categories'    => 1,
		'index_tags'          => 1,
		'exclude_ids'         => '',
		'auto_index'          => 1,
		'auto_deindex'        => 1,
		'batch_size'          => 50,
		// Opt-in: a fresh install leaves WordPress search alone until Turing is set up.
		'search_enabled'      => 0,
		// theme: Turing answers the query and the theme's search template renders it.
		// template: the plugin's own results page (classic themes, with facets).
		'search_mode'         => 'theme',
		'results_per_page'    => 10,
		// With Turing search on: Ctrl/⌘+K and the theme's search box open an instant search.
		'instant_overlay'     => 1,
		// `list` (six titles) or `immersive` (D311): grouped by type, with images, full screen on a phone.
		'overlay_layout'      => 'list',
		// Opt-in (D311): an immersive instant search answers questions on top; each is an LLM call.
		'overlay_answers'     => 0,
		// The immersive zero state's Explore row (D311): up to 8 links, each `label` and `url`.
		'overlay_explore'     => array(),
		// The full search page the overlay sends Enter to; 0 finds the page holding the block.
		'search_page'         => 0,
		// A results page on another site every search here goes to (D304); empty keeps them here.
		'search_url'          => '',
		// Opt-in: which result a visitor opened, reported to Turing's click-through rates.
		'track_clicks'        => 0,
		// Opt-in: the search events, sent to the site's own Google Analytics (gtag or GTM).
		'analytics_ga'        => 0,
		// Stamped on each event as send_to; empty sends to whatever the tag is set up for.
		'ga_measurement_id'   => '',
		// The post types that get the Related content block after their content (D177).
		'related_after'       => array(),
		// Popular-search chips (D202): words never shown, and chips for a site with no history.
		'trending_block'      => array(),
		'trending_fallback'   => array(),
		// Opt-in: the manifest turns the site's generative AI on, which spends the owner's LLM budget.
		'generative_ai'       => 0,
		// Opt-in (D310): Turing's LLM finds the people, organisations and places a post names.
		// Needs generative_ai, since the names are found by the site's GenAI agent.
		'entity_extraction'   => 0,
		// Names written several ways, each `{name, variants}`, kept in Turing's Thesaurus (D310).
		'name_variants'       => array(),
		// The Site assistant's launcher on every page (D175); the block works without it.
		'assistant_launcher'  => 0,
		// What the launcher opens (Turing T1460): `panel`, the chat in a corner, or `ai_mode`, a
		// link to the search page's AI mode, which keeps one conversation surface on the site.
		'launcher_opens'      => 'panel',
	);

	/**
	 * The settings in effect: defaults, then the stored option, then the overrides.
	 */
	public static function get(): array {
		$settings = wp_parse_args( self::stored(), self::DEFAULTS );
		foreach ( self::OVERRIDES as $key => $name ) {
			$value = self::external( $name );
			if ( null !== $value ) {
				$settings[ $key ] = $value;
			}
		}
		// A constant spells the sibling sites as text; the option holds them as a list.
		$settings['search_site_keys'] = self::search_sites( $settings['search_site_keys'] );

		return $settings;
	}

	/**
	 * The sibling sites a search here also reads (D303), however they were written: the list
	 * the option holds, or text from the Settings form or VIGLET_TURING_SEARCH_SITE_KEYS. Text
	 * is a JSON list of {key, label, url}, or one site per line (or per comma), each written
	 * `key | label | url` with the label and the URL optional.
	 *
	 * Each key is sanitized as a site key is; an empty one, or one already listed, is dropped.
	 * The label defaults to the key. The URL, http or https only, says where that site lives:
	 * the assistant may open a page there, and nothing else reads it.
	 *
	 * @param mixed $value The list, or its text.
	 * @return array<int, array{key: string, label: string, url: string}>
	 */
	public static function search_sites( $value ): array {
		if ( is_string( $value ) ) {
			$text  = trim( $value );
			$json  = str_starts_with( $text, '[' ) ? json_decode( $text, true ) : null;
			$value = is_array( $json ) ? $json : preg_split( '/[\r\n,]+/', $text );
		}

		$sites = array();
		foreach ( is_array( $value ) ? $value : array() as $entry ) {
			if ( is_string( $entry ) ) {
				$parts = array_map( 'trim', explode( '|', $entry ) );
				$entry = array(
					'key'   => $parts[0],
					'label' => $parts[1] ?? '',
					'url'   => $parts[2] ?? '',
				);
			}
			if ( ! is_array( $entry ) ) {
				continue;
			}
			$key = Viglet_Turing_Indexer::sanitize_site_key( (string) ( $entry['key'] ?? '' ) );
			if ( '' === $key || isset( $sites[ $key ] ) ) {
				continue;
			}
			$label         = sanitize_text_field( (string) ( $entry['label'] ?? '' ) );
			$sites[ $key ] = array(
				'key'   => $key,
				'label' => '' !== $label ? $label : $key,
				'url'   => self::site_url( (string) ( $entry['url'] ?? '' ) ),
			);
		}//end foreach

		return array_values( $sites );
	}

	/**
	 * The sibling sites as the Settings form writes them: one `key | label | url` per line.
	 *
	 * @param mixed $sites The list, as search_sites() returns it.
	 */
	public static function search_sites_text( $sites ): string {
		$lines = array();
		foreach ( self::search_sites( $sites ) as $site ) {
			$lines[] = rtrim( implode( ' | ', array( $site['key'], $site['label'], $site['url'] ) ), ' |' );
		}

		return implode( "\n", $lines );
	}

	/**
	 * A sibling site's address, http or https only; empty for anything else.
	 *
	 * @param string $url The address as written.
	 */
	private static function site_url( string $url ): string {
		$url    = trim( $url );
		$parts  = wp_parse_url( $url );
		$scheme = is_array( $parts ) ? strtolower( (string) ( $parts['scheme'] ?? '' ) ) : '';
		if ( ! in_array( $scheme, array( 'http', 'https' ), true ) || false === filter_var( $url, FILTER_VALIDATE_URL ) ) {
			return '';
		}

		return $url;
	}

	/**
	 * Store settings. A value an override sets is not stored: the option keeps what it had.
	 *
	 * @param array $settings The settings to store.
	 */
	public static function update( array $settings ): bool {
		return update_option( VIGLET_TURING_OPTION, self::without_overridden( $settings ) );
	}

	/**
	 * The settings with every overridden value put back to what the option holds, for the
	 * settings form's sanitizer and for update().
	 *
	 * @param array $settings The settings about to be stored.
	 */
	public static function without_overridden( array $settings ): array {
		$stored = self::stored();
		foreach ( self::OVERRIDES as $key => $name ) {
			if ( null === self::external( $name ) ) {
				continue;
			}
			if ( array_key_exists( $key, $stored ) ) {
				$settings[ $key ] = $stored[ $key ];
			} else {
				unset( $settings[ $key ] );
			}
		}

		return $settings;
	}

	/**
	 * Where each overridable value comes from: `constant`, `env` or `option`.
	 *
	 * @return array<string, array{source: string, name: string}>
	 */
	public static function sources(): array {
		$sources = array();
		foreach ( self::OVERRIDES as $key => $name ) {
			if ( defined( $name ) && '' !== (string) constant( $name ) ) {
				$source = 'constant';
			} elseif ( '' !== (string) getenv( $name ) ) {
				$source = 'env';
			} else {
				$source = 'option';
			}
			$sources[ $key ] = array(
				'source' => $source,
				'name'   => $name,
			);
		}

		return $sources;
	}

	/**
	 * The constant, or environment variable, that turns demo mode on (D238).
	 */
	public const DEMO = 'VIGLET_TURING_DEMO';

	/**
	 * Demo mode (D238): a site whose wp-admin belongs to whoever opens it, such as a WordPress
	 * Playground demo, so it holds no Turing key and never writes to Turing. It searches a
	 * PUBLIC SN site built elsewhere; indexing, provisioning, tuning and insights are off.
	 * Set from outside WordPress only, like the connection, so a visitor cannot turn it off.
	 */
	public static function demo(): bool {
		$value = self::external( self::DEMO );

		return null !== $value && ! in_array( strtolower( $value ), array( '0', 'false', 'no', 'off' ), true );
	}

	/**
	 * Whether a setting is set from outside WordPress, so the admin shows it read-only.
	 *
	 * @param string $key The setting.
	 */
	public static function is_overridden( string $key ): bool {
		return isset( self::OVERRIDES[ $key ] ) && null !== self::external( self::OVERRIDES[ $key ] );
	}

	/**
	 * A value from a constant, else an environment variable; null when neither is set.
	 *
	 * @param string $name The constant's and the variable's name.
	 */
	private static function external( string $name ): ?string {
		if ( defined( $name ) && '' !== (string) constant( $name ) ) {
			return (string) constant( $name );
		}
		$env = getenv( $name );

		return false !== $env && '' !== $env ? $env : null;
	}

	/**
	 * The option as stored.
	 */
	private static function stored(): array {
		$stored = get_option( VIGLET_TURING_OPTION, array() );

		return is_array( $stored ) ? $stored : array();
	}
}
