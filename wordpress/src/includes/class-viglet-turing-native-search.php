<?php
/**
 * Viglet Turing Native Search
 *
 * Turing answers WordPress's own search query, so the theme's search template renders the
 * results: a block theme keeps its header, footer and styles, and a classic theme its
 * search.php. Nothing is printed by the plugin.
 *
 * @package Viglet_Turing
 */

if ( ! defined( 'ABSPATH' ) ) {
	exit;
}

/**
 * Replaces the main search query's database lookup with Turing's ranking, through
 * `posts_pre_query`, keeping WordPress's pagination and templates.
 */
class Viglet_Turing_Native_Search {

	/**
	 * The plugin settings this search runs with.
	 *
	 * @var array
	 */
	private array $settings;

	/**
	 * Build over the given settings, or over the stored ones.
	 *
	 * @param array|null $settings The plugin settings; null reads them from the options table.
	 */
	public function __construct( ?array $settings = null ) {
		$this->settings = $settings ?? viglet_turing_get_settings();
	}

	/**
	 * Hook the main query.
	 */
	public function register(): void {
		add_filter( 'posts_pre_query', array( $this, 'posts_pre_query' ), 10, 2 );
	}

	/**
	 * Register the script modules a theme imports to search from the browser:
	 * `@viglet/turing-sdk` (the SDK, as published) and `viglet-turing/search` (the SDK
	 * configured for this site). Nothing is loaded until a theme enqueues or imports them.
	 */
	public static function register_modules(): void {
		$asset = VIGLET_TURING_DIR . 'admin/build/turing-sdk.asset.php';
		if ( ! file_exists( $asset ) ) {
			return;
		}
		$sdk = include $asset;

		wp_register_script_module( '@viglet/turing-sdk', VIGLET_TURING_URL . 'admin/build/turing-sdk.js', array(), $sdk['version'] );
		wp_register_script_module(
			'viglet-turing/search',
			VIGLET_TURING_URL . 'public/search.js',
			array( '@viglet/turing-sdk', '@wordpress/interactivity' ),
			Viglet_Turing_Front_Modules::version( 'public/search.js' )
		);
	}

	/** The query argument that asks for a post's picture by id (image_url()). */
	public const IMAGE_ARG = 'viglet_turing_image';

	/**
	 * The picture a post's results show, by its id: the featured image the indexer sends as
	 * `image`, at the same size. A result indexed by another WordPress (the hosted index a
	 * WordPress Playground demo searches, D239) names that WordPress's upload, which this site
	 * does not serve; search.js asks for it here by id, as siteUrl() opens the post by id.
	 * Empty for a post that is not public.
	 *
	 * @param int $post_id The post.
	 */
	public static function image_url( int $post_id ): string {
		$post = $post_id > 0 ? get_post( $post_id ) : null;
		if ( ! $post || 'publish' !== $post->post_status || post_password_required( $post ) ) {
			return '';
		}

		return (string) get_the_post_thumbnail_url( $post, 'large' );
	}

	/**
	 * A result's link and picture on this site, as search.js's siteUrl() and siteImage() draw
	 * them for the first page the server renders (D239): one of this site's own posts indexed
	 * by another WordPress opens here by its id, and its picture, when that WordPress served
	 * it, comes from image_url() by the same id. Anything else is left as indexed.
	 *
	 * @param string $url      The URL Turing indexed.
	 * @param string $image    The image Turing indexed.
	 * @param string $doc_id   Turing's id of the document.
	 * @param string $site_key This site's key.
	 * @return array{0: string, 1: string} The link and the picture.
	 */
	public static function local_card( string $url, string $image, string $doc_id, string $site_key ): array {
		$prefix = $site_key . ':post:';
		$id     = substr( $doc_id, strlen( $prefix ) );
		if ( ! str_starts_with( $doc_id, $prefix ) || ! ctype_digit( $id ) ) {
			return array( $url, $image );
		}
		$origin  = static function ( string $address ): string {
			$parts = wp_parse_url( $address );
			return isset( $parts['host'] ) ? strtolower( ( $parts['scheme'] ?? '' ) . '://' . $parts['host'] . ( isset( $parts['port'] ) ? ':' . $parts['port'] : '' ) ) : '';
		};
		$home    = $origin( home_url( '/' ) );
		$foreign = $origin( $url );
		if ( '' === $foreign || $home === $foreign ) {
			return array( $url, $image );
		}

		return array(
			add_query_arg( array( 'p' => $id ), home_url( '/' ) ),
			'' !== $image && $foreign === $origin( $image ) ? add_query_arg( array( self::IMAGE_ARG => $id ), home_url( '/' ) ) : $image,
		);
	}

	/**
	 * Answer `?viglet_turing_image=<id>` (`template_redirect`) with a redirect to that post's
	 * picture, or a 404 when it has none.
	 */
	public static function redirect_image(): void {
		// phpcs:ignore WordPress.Security.NonceVerification.Recommended -- a public read, like ?p=.
		if ( ! isset( $_GET[ self::IMAGE_ARG ] ) ) {
			return;
		}
		// phpcs:ignore WordPress.Security.NonceVerification.Recommended -- a public read, like ?p=.
		$url = self::image_url( absint( wp_unslash( $_GET[ self::IMAGE_ARG ] ) ) );
		if ( '' === $url ) {
			status_header( 404 );
			nocache_headers();
			exit;
		}
		// phpcs:ignore WordPress.Security.SafeRedirect.wp_redirect_wp_redirect -- the upload's own address, which may be a CDN's host: not a visitor-supplied target.
		wp_redirect( $url, 302, 'Viglet Turing Search' );
		exit;
	}

	/**
	 * Keep a refined search out of search engines (`wp_robots`): a page holding the Turing
	 * search block, opened with filters, a results page or a sort in its URL (search-block.js
	 * writes `fq[]`, `pg` and `sort`), is one of endless variations of that page. The plain
	 * page stays indexable.
	 *
	 * @param array $robots The robots directives WordPress is about to print.
	 * @return array The directives, with noindex on a refined search.
	 */
	public static function robots( array $robots ): array {
		// phpcs:ignore WordPress.Security.NonceVerification.Recommended -- a read-only look at the URL.
		$refined = isset( $_GET['fq'] ) || isset( $_GET['pg'] ) || isset( $_GET['sort'] ) || isset( $_GET['research'] );
		if ( $refined && is_singular() && has_block( 'viglet-turing/search', get_queried_object() ) ) {
			$robots['noindex'] = true;
			$robots['follow']  = true;
		}

		return $robots;
	}

	/**
	 * Register the Turing search block (blocks/search): a search box with suggestions,
	 * did-you-mean, facets, results and pages, built on the modules above. A site with its
	 * own search blocks turns it off with the `viglet_turing_register_blocks` filter.
	 */
	public static function register_blocks(): void {
		/**
		 * Filters whether the plugin's own search block is registered.
		 *
		 * @param bool $register False to leave the search UI to the theme's blocks.
		 */
		if ( ! apply_filters( 'viglet_turing_register_blocks', true ) || ! file_exists( VIGLET_TURING_DIR . 'admin/build/turing-sdk.asset.php' ) ) {
			return;
		}

		wp_register_script_module(
			'viglet-turing/search-block',
			VIGLET_TURING_URL . 'public/search-block.js',
			array( '@wordpress/interactivity', 'viglet-turing/search' ),
			Viglet_Turing_Front_Modules::version( 'public/search-block.js' )
		);
		wp_register_script(
			'viglet-turing-search-block-editor',
			VIGLET_TURING_URL . 'admin/js/search-block-editor.js',
			array( 'wp-blocks', 'wp-element', 'wp-block-editor', 'wp-components', 'wp-data', 'wp-i18n', 'wp-server-side-render' ),
			VIGLET_TURING_VERSION,
			true
		);
		wp_set_script_translations( 'viglet-turing-search-block-editor', 'viglet-turing-search', VIGLET_TURING_DIR . 'languages' );
		wp_register_style( 'viglet-turing-search-block', VIGLET_TURING_URL . 'blocks/search/style.css', array(), VIGLET_TURING_VERSION );

		register_block_type( VIGLET_TURING_DIR . 'blocks/search' );
		// Its parts, as inner blocks a theme can reorder (D185).
		foreach ( array_keys( Viglet_Turing_Search_Block::PARTS ) as $part ) {
			register_block_type( VIGLET_TURING_DIR . 'blocks/search-parts/' . $part );
		}

		// Related content (D177): drawn on the server; its module only reports clicks.
		wp_register_script_module(
			'viglet-turing/related-block',
			VIGLET_TURING_URL . 'public/related.js',
			array( '@wordpress/interactivity', 'viglet-turing/search' ),
			Viglet_Turing_Front_Modules::version( 'public/related.js' )
		);
		wp_register_script(
			'viglet-turing-related-block-editor',
			VIGLET_TURING_URL . 'admin/js/related-block-editor.js',
			array( 'wp-blocks', 'wp-element', 'wp-block-editor', 'wp-components', 'wp-data', 'wp-i18n', 'wp-server-side-render' ),
			VIGLET_TURING_VERSION,
			true
		);
		wp_set_script_translations( 'viglet-turing-related-block-editor', 'viglet-turing-search', VIGLET_TURING_DIR . 'languages' );
		wp_register_style( 'viglet-turing-related-block', VIGLET_TURING_URL . 'blocks/related/style.css', array(), VIGLET_TURING_VERSION );

		register_block_type( VIGLET_TURING_DIR . 'blocks/related' );

		// Ask the catalog (D173): a conversation with Turing's catalog copilot.
		wp_register_script_module(
			'viglet-turing/copilot-block',
			VIGLET_TURING_URL . 'public/copilot.js',
			array( '@wordpress/interactivity', 'viglet-turing/search' ),
			Viglet_Turing_Front_Modules::version( 'public/copilot.js' )
		);
		wp_register_script(
			'viglet-turing-copilot-block-editor',
			VIGLET_TURING_URL . 'admin/js/copilot-block-editor.js',
			array( 'wp-blocks', 'wp-element', 'wp-block-editor', 'wp-components', 'wp-i18n' ),
			VIGLET_TURING_VERSION,
			true
		);
		wp_set_script_translations( 'viglet-turing-copilot-block-editor', 'viglet-turing-search', VIGLET_TURING_DIR . 'languages' );
		// The editor speaks as the site does (D323): a shop's catalog and kit, or this site and a plan.
		wp_add_inline_script(
			'viglet-turing-copilot-block-editor',
			'window.vigletTuringCopilot = ' . wp_json_encode( array( 'shop' => Viglet_Turing_WooCommerce::active() ) ) . ';',
			'before'
		);
		wp_register_style( 'viglet-turing-copilot-block', VIGLET_TURING_URL . 'blocks/copilot/style.css', array(), VIGLET_TURING_VERSION );

		register_block_type( VIGLET_TURING_DIR . 'blocks/copilot' );

		// Site assistant (D175): a chat with Turing over this site's posts.
		wp_register_script_module(
			'viglet-turing/assistant-block',
			VIGLET_TURING_URL . 'public/assistant.js',
			array( '@wordpress/interactivity', 'viglet-turing/search' ),
			Viglet_Turing_Front_Modules::version( 'public/assistant.js' )
		);
		// Its corner link to AI mode (Turing T1462): shown once Turing's chat says it is on.
		wp_register_script_module(
			'viglet-turing/assistant-link',
			VIGLET_TURING_URL . 'public/assistant-link.js',
			array( 'viglet-turing/search' ),
			Viglet_Turing_Front_Modules::version( 'public/assistant-link.js' )
		);
		wp_register_script(
			'viglet-turing-assistant-block-editor',
			VIGLET_TURING_URL . 'admin/js/assistant-block-editor.js',
			array( 'wp-blocks', 'wp-element', 'wp-block-editor', 'wp-components', 'wp-i18n' ),
			VIGLET_TURING_VERSION,
			true
		);
		wp_set_script_translations( 'viglet-turing-assistant-block-editor', 'viglet-turing-search', VIGLET_TURING_DIR . 'languages' );
		wp_register_style( 'viglet-turing-assistant-block', VIGLET_TURING_URL . 'blocks/assistant/style.css', array(), VIGLET_TURING_VERSION );

		register_block_type( VIGLET_TURING_DIR . 'blocks/assistant' );

		// Compare products (D200): a table drawn on the server; its module only asks for the summary.
		wp_register_script_module(
			'viglet-turing/compare-block',
			VIGLET_TURING_URL . 'public/compare.js',
			array(),
			Viglet_Turing_Front_Modules::version( 'public/compare.js' )
		);
		wp_register_script(
			'viglet-turing-compare-block-editor',
			VIGLET_TURING_URL . 'admin/js/compare-block-editor.js',
			array( 'wp-blocks', 'wp-element', 'wp-block-editor', 'wp-components', 'wp-i18n' ),
			VIGLET_TURING_VERSION,
			true
		);
		wp_set_script_translations( 'viglet-turing-compare-block-editor', 'viglet-turing-search', VIGLET_TURING_DIR . 'languages' );
		wp_register_style( 'viglet-turing-compare-block', VIGLET_TURING_URL . 'blocks/compare/style.css', array(), VIGLET_TURING_VERSION );

		register_block_type( VIGLET_TURING_DIR . 'blocks/compare' );
	}

	/**
	 * The instant-search overlay (public/overlay.js): Ctrl/⌘+K anywhere on the site, and the
	 * theme's own Search block, open a search that answers as the visitor types. Enter takes
	 * the query to the full search page.
	 */
	public function register_overlay(): void {
		if ( ! file_exists( VIGLET_TURING_DIR . 'admin/build/turing-sdk.asset.php' ) ) {
			return;
		}
		add_action( 'wp_enqueue_scripts', array( $this, 'enqueue_overlay' ) );
		add_filter( 'render_block_core/search', array( self::class, 'mark_search_form' ) );
	}

	/**
	 * Load the overlay on every front-end page, with its labels and where Enter goes.
	 */
	public function enqueue_overlay(): void {
		wp_register_script_module(
			'viglet-turing/overlay',
			VIGLET_TURING_URL . 'public/overlay.js',
			array( '@wordpress/interactivity', 'viglet-turing/search' ),
			Viglet_Turing_Front_Modules::version( 'public/overlay.js' )
		);
		wp_enqueue_script_module( 'viglet-turing/overlay' );
		wp_enqueue_style( 'viglet-turing-overlay', VIGLET_TURING_URL . 'public/overlay.css', array(), VIGLET_TURING_VERSION );
		// Each type's name, one and many, for an immersive overlay's groups (D311).
		$types = array();
		foreach ( viglet_turing_get_indexable_types() as $type ) {
			$object = get_post_type_object( $type );
			if ( $object ) {
				$types[ $type ] = (string) $object->labels->name;
			}
		}
		$types[ Viglet_Turing_Pdf::TYPE ] = __( 'PDF files', 'viglet-turing-search' );
		// A type another source sent (D327) groups under the label Fields gave it.
		$types    += ( new Viglet_Turing_Mapping( $this->settings ) )->foreign_labels();
		$immersive = 'immersive' === ( $this->settings['overlay_layout'] ?? '' );

		wp_interactivity_config(
			'viglet-turing/overlay',
			array_merge(
				$this->search_page(),
				array(
					'layout'     => $immersive ? 'immersive' : 'list',
					'typeLabels' => $types,
					// The immersive zero state's popular searches (D202), and whether a question
					// gets Turing's answer on top: opt-in, as each answer is an LLM call.
					'popular'    => $immersive ? ( new Viglet_Turing_Trending() )->chips() : array(),
					'answers'    => $immersive && ! empty( $this->settings['overlay_answers'] ),
					// The zero state's Explore row: links the site chose (D311).
					'explore'    => $this->overlay_explore(),
					'labels'     => array(
						'popular'     => __( 'Popular searches', 'viglet-turing-search' ),
						'explore'     => __( 'Explore', 'viglet-turing-search' ),
						'answer'      => __( 'Answer', 'viglet-turing-search' ),
						// Turing T1404b: the answer's question, researched on the search page.
						'deeper'      => __( 'Go deeper', 'viglet-turing-search' ),
						// A spent AI budget, with its reset when the site knows it (D336).
						'paused'      => Viglet_Turing_AI_Quota::visitor_line(),
						// Asking too often in a short time: try again shortly (Turing T1424).
						'rateLimited' => Viglet_Turing_AI_Quota::visitor_rate_limited(),
						'preview'     => __( 'Preview', 'viglet-turing-search' ),
						/* translators: %s: the sites the same work is also on, e.g. "Repository, News". */
						'alsoOn'      => __( 'Also on %s', 'viglet-turing-search' ),
						/* translators: %s: a type's name, e.g. "Events". */
						'seeAll'      => __( 'See all %s', 'viglet-turing-search' ),
						'recent'      => __( 'Recent searches', 'viglet-turing-search' ),
						'title'       => __( 'Search this site', 'viglet-turing-search' ),
						'search'      => __( 'Search', 'viglet-turing-search' ),
						'close'       => __( 'Close', 'viglet-turing-search' ),
						'results'     => __( 'Results', 'viglet-turing-search' ),
						'loading'     => __( 'Searching…', 'viglet-turing-search' ),
						// A count's forms for one and for more, which overlay.js picks between (D184).
						'found'       => array(
							/* translators: %d: how many results Turing found. */
							'one'   => _n( '%d result', '%d results', 1, 'viglet-turing-search' ),
							/* translators: %d: how many results Turing found. */
							'other' => _n( '%d result', '%d results', 2, 'viglet-turing-search' ),
						),
						'none'        => __( 'No results found. Try different keywords.', 'viglet-turing-search' ),
						'error'       => __( 'Search is unavailable right now.', 'viglet-turing-search' ),
						'all'         => __( 'See all results', 'viglet-turing-search' ),
						'hint'        => __( 'Enter: all results · Up and Down: choose one · Esc: close', 'viglet-turing-search' ),
						'shortcut'    => __( 'Search (Ctrl+K)', 'viglet-turing-search' ),
					),
				)
			)
		);
	}

	/**
	 * Where a query typed on this site goes: the results page on another site when one is set
	 * (D304), else the chosen page, else the first published page holding the Turing search
	 * block (it reads `q`), else the theme's search page (`s`). The overlay's Enter, the
	 * box-only search block and the theme's search forms all read it. `aiMode` says whether
	 * that page's search block has AI mode on (T1375), for the Site assistant to hand a
	 * conversation over to it; a page on another site is never assumed to. `research` says
	 * whether that block shows an answer, whose research view opens `?research=` there
	 * (Turing T1404b), so the overlay and the assistant can offer Go deeper.
	 *
	 * @return array{searchPage: string, queryParam: string, aiMode: bool, research: bool}
	 */
	public function search_page(): array {
		$remote = $this->remote_search_url();
		if ( '' !== $remote ) {
			parse_str( (string) ( wp_parse_url( $remote )['query'] ?? '' ), $query );

			return array(
				'searchPage' => $remote,
				// A theme's own search page (`?s=`) keeps its parameter; anything else is the block's.
				'queryParam' => array_key_exists( 's', $query ) ? 's' : 'q',
				'aiMode'     => false,
				'research'   => false,
			);
		}

		$page_id = (int) ( $this->settings['search_page'] ?? 0 );
		if ( $page_id <= 0 || 'publish' !== get_post_status( $page_id ) ) {
			$found   = get_posts(
				array(
					'post_type'   => 'page',
					'post_status' => 'publish',
					'numberposts' => 1,
					'fields'      => 'ids',
					// The first page made for it, not whichever was edited last.
					'orderby'     => 'ID',
					'order'       => 'ASC',
					// The block's comment delimiter, as one term (a search splits on spaces).
					's'           => 'wp:viglet-turing/search',
				)
			);
			$page_id = $found ? (int) $found[0] : 0;
		}

		$blocks = $page_id > 0 ? parse_blocks( (string) get_post_field( 'post_content', $page_id ) ) : array();

		return $page_id > 0
			? array(
				'searchPage' => (string) get_permalink( $page_id ),
				'queryParam' => 'q',
				'aiMode'     => self::holds_ai_mode( $blocks ),
				'research'   => self::holds_ai_mode( $blocks, 'showAnswer' ),
			)
			: array(
				'searchPage' => home_url( '/' ),
				'queryParam' => 's',
				'aiMode'     => false,
				'research'   => false,
			);
	}

	/**
	 * Whether these parsed blocks hold a Turing search block with AI mode on (T1375), or with
	 * another of its switches on (`showAnswer`, Turing T1404b).
	 *
	 * @param array  $blocks    Parsed blocks.
	 * @param string $attribute The block attribute that must be on.
	 */
	private static function holds_ai_mode( array $blocks, string $attribute = 'aiMode' ): bool {
		foreach ( $blocks as $block ) {
			if ( 'viglet-turing/search' === ( $block['blockName'] ?? '' ) && ! empty( $block['attrs'][ $attribute ] ) ) {
				return true;
			}
			if ( self::holds_ai_mode( (array) ( $block['innerBlocks'] ?? array() ), $attribute ) ) {
				return true;
			}
		}

		return false;
	}

	/**
	 * The mapped fields marked "Show on result cards" in Fields (D305), in mapping order and
	 * once each, labelled as their facet label or else their name. The browser gets the same
	 * list as `cards` in the public config, so first paint and hydration draw the same lines.
	 *
	 * @return array<int, array{field: string, label: string, type: string}>
	 */
	public function card_fields(): array {
		$cards = array();
		foreach ( ( new Viglet_Turing_Mapping( $this->settings ) )->all() as $type_mapping ) {
			if ( $type_mapping['exclude'] ) {
				continue;
			}
			foreach ( $type_mapping['fields'] as $field ) {
				if ( ! empty( $field['card'] ) && ! isset( $cards[ $field['field'] ] ) ) {
					$cards[ $field['field'] ] = array(
						'field' => $field['field'],
						'label' => '' !== $field['facet_label'] ? $field['facet_label'] : $field['field'],
						'type'  => $field['type'],
					);
				}
			}
		}

		return array_values( $cards );
	}

	/**
	 * Per post type, the mapped fields its result cards show as the date and the image in
	 * place of the publication date and the featured image (D305); a type that keeps both
	 * defaults is left out. A type another source sent under this site key (D327) has its own
	 * in Fields as well. The browser gets the same map as `cardTypes`.
	 *
	 * @return array<string, array{date: string, image: string}>
	 */
	public function card_types(): array {
		$types   = array();
		$mapping = new Viglet_Turing_Mapping( $this->settings );
		foreach ( $mapping->foreign() as $type => $looks ) {
			if ( '' !== $looks['card_date'] || '' !== $looks['card_image'] ) {
				$types[ (string) $type ] = array(
					'date'  => $looks['card_date'],
					'image' => $looks['card_image'],
				);
			}
		}
		foreach ( $mapping->all() as $post_type => $type_mapping ) {
			if ( ! $type_mapping['exclude'] && ( '' !== $type_mapping['card_date'] || '' !== $type_mapping['card_image'] ) ) {
				$types[ $post_type ] = array(
					'date'  => $type_mapping['card_date'],
					'image' => $type_mapping['card_image'],
				);
			}
		}

		return $types;
	}

	/**
	 * A document's value for a card's date or image field, its first when a list; null when
	 * the type keeps the default or the document carries nothing there.
	 *
	 * @param array  $fields The document's fields.
	 * @param string $field  The mapped field, or '' for the default.
	 * @return mixed
	 */
	private static function card_override( array $fields, string $field ) {
		$value = '' !== $field ? ( $fields[ $field ] ?? null ) : null;
		$value = is_array( $value ) ? reset( $value ) : $value;

		return null === $value || false === $value || '' === $value ? null : $value;
	}

	/**
	 * A card's date in the site's date format (D305). A date with no time of day (a day-only
	 * meta, indexed as midnight UTC) is that day everywhere: read in the site's own zone it
	 * would show the day before west of Greenwich, as search.js's formatCardDate() knows.
	 *
	 * @param int $timestamp The date.
	 */
	public static function card_day( int $timestamp ): string {
		$zone = 0 === $timestamp % 86400 ? new DateTimeZone( 'UTC' ) : null;

		return (string) wp_date( get_option( 'date_format' ), $timestamp, $zone );
	}

	/**
	 * A server-drawn result card through `viglet_turing_result_card` (D305).
	 *
	 * @param array $card   The card, in the keys search-block.js's card() gives the store.
	 * @param array $fields The document's fields.
	 */
	private static function filter_card( array $card, array $fields ): array {
		/**
		 * Filters a result card the search block draws on the server, before its script runs.
		 *
		 * The keys are the store's (title, url, type, date, iso, image, snippetText, fields,
		 * ...). The script redraws a card it searched itself from the mapping, not through
		 * this filter, so change only what Fields cannot say, or the card changes on hydration.
		 *
		 * @param array $card     The card.
		 * @param array $document The document's fields, as Turing answered them.
		 */
		return apply_filters( 'viglet_turing_result_card', $card, $fields );
	}

	/**
	 * A result's card lines (D305): each card field the document carries, as search-block.js's
	 * cardValues() writes it. A date in the site's date format, a list joined, and a URL never
	 * shown raw; a field with nothing left to show is no line.
	 *
	 * @param array<int, array{field: string, label: string, type: string}> $cards  card_fields().
	 * @param array                                                         $fields The document's fields.
	 * @return array<int, array{field: string, label: string, value: string}>
	 */
	public static function card_values( array $cards, array $fields ): array {
		$lines = array();
		foreach ( $cards as $card ) {
			$raw    = $fields[ $card['field'] ] ?? array();
			$values = array();
			foreach ( is_array( $raw ) ? $raw : array( $raw ) as $value ) {
				$value = trim( html_entity_decode( wp_strip_all_tags( (string) $value ) ) );
				if ( '' === $value || preg_match( '#^https?://#i', $value ) ) {
					continue;
				}
				if ( 'DATE' === $card['type'] ) {
					$timestamp = is_numeric( $value ) ? (int) ( $value / 1000 ) : strtotime( $value );
					if ( false === $timestamp ) {
						continue;
					}
					$value = self::card_day( $timestamp );
				}
				$values[] = $value;
			}
			if ( array() !== $values ) {
				$lines[] = array(
					'field' => $card['field'],
					'label' => $card['label'],
					'value' => implode( ', ', $values ),
				);
			}
		}//end foreach

		return $lines;
	}

	/**
	 * The results page on another site this site sends its searches to (D304), or '' when
	 * they stay here: an index-only site's box lands on the shared search it indexes into.
	 */
	public function remote_search_url(): string {
		return self::sanitize_search_url( (string) ( $this->settings['search_url'] ?? '' ) );
	}

	/**
	 * A results page on another site, as the setting keeps it: an absolute https URL (http
	 * only while this site itself is served over http, a local stack), and never this site's
	 * own home, whose search the other settings already reach. Anything else is ''.
	 *
	 * @param string $url The URL as typed, or as a constant set it.
	 */
	public static function sanitize_search_url( string $url ): string {
		$url = trim( $url );
		if ( '' === $url ) {
			return '';
		}

		$parts   = wp_parse_url( $url );
		$scheme  = strtolower( (string) ( $parts['scheme'] ?? '' ) );
		$local   = strtolower( (string) ( wp_parse_url( home_url( '/' ) )['scheme'] ?? '' ) );
		$allowed = 'http' === $local ? array( 'https', 'http' ) : array( 'https' );
		if ( empty( $parts['host'] ) || ! in_array( $scheme, $allowed, true ) ) {
			return '';
		}
		$base = untrailingslashit( (string) strtok( $url, '?#' ) );
		if ( untrailingslashit( home_url( '/' ) ) === $base ) {
			return '';
		}

		return esc_url_raw( $url, $allowed );
	}

	/**
	 * Point a theme's search form at the results page on another site (D304): its action
	 * becomes that page and its field the parameter the page reads, so Enter lands there with
	 * or without the overlay. Read by `render_block_core/search` and `get_search_form`.
	 *
	 * @param string $html The form's markup.
	 * @return string The markup, sent to the other site when one is set.
	 */
	public function point_search_form( string $html ): string {
		if ( '' === $this->remote_search_url() ) {
			return $html;
		}
		$target = $this->search_page();
		$tags   = new WP_HTML_Tag_Processor( $html );
		if ( ! $tags->next_tag( array( 'tag_name' => 'form' ) ) ) {
			return $html;
		}
		$tags->set_attribute( 'action', $target['searchPage'] );
		$tags->set_attribute( 'method', 'get' );
		while ( $tags->next_tag( array( 'tag_name' => 'input' ) ) ) {
			if ( 's' === $tags->get_attribute( 'name' ) ) {
				$tags->set_attribute( 'name', $target['queryParam'] );
			}
		}

		return $this->with_origin( $tags->get_updated_html() );
	}

	/**
	 * Mark a form sent to the results page on another site with this site's key, as a hidden
	 * `from` field (Turing T1410): that page ranks this site's documents first among equals,
	 * without filtering any out. A form that stays on this site is returned as it is.
	 *
	 * @param string $html Markup holding the form.
	 * @return string The markup, with the field after the first form tag.
	 */
	public function with_origin( string $html ): string {
		if ( '' === $this->remote_search_url() ) {
			return $html;
		}
		$field = sprintf(
			'<input type="hidden" name="from" value="%s" />',
			esc_attr( ( new Viglet_Turing_Indexer( $this->settings ) )->site_key() )
		);

		return (string) preg_replace( '/<form\b[^>]*>/i', '$0' . str_replace( array( '\\', '$' ), array( '\\\\', '\\$' ), $field ), $html, 1 );
	}

	/**
	 * Whether the search block is being drawn for the block editor's preview (ServerSideRender
	 * asks the block renderer endpoint with `context=edit`), where its script does not run.
	 */
	public static function is_editor_preview(): bool {
		return self::$rest_context_edit;
	}

	/**
	 * Whether the REST request being served asked for `context=edit` (note_rest_context()).
	 *
	 * @var bool
	 */
	private static bool $rest_context_edit = false;

	/**
	 * Note the context of the REST request about to run its callback
	 * (`rest_request_before_callbacks`), so is_editor_preview() reads it from the
	 * WP_REST_Request WordPress validated rather than from the query string.
	 *
	 * @param mixed           $response The response so far, passed through unchanged.
	 * @param array           $handler  The route's handler.
	 * @param WP_REST_Request $request  The request.
	 * @return mixed
	 */
	public static function note_rest_context( $response, $handler, $request ) {
		unset( $handler );
		self::$rest_context_edit = 'edit' === $request->get_param( 'context' );

		return $response;
	}

	/** How many values a facet shows before "Show more", as search-block.js's facetValuesShown. */
	public const FACET_VALUES_SHOWN = 5;

	/** The most characters a passage from another field shows on a card, as search.js's (Turing T1484). */
	private const SNIPPET_LENGTH = 280;

	/**
	 * The fields a card shows elsewhere, never a snippet's passage (Turing T1484): its title,
	 * link, type, date, image, crumb and taxonomy lines, and the description itself.
	 */
	private const SNIPPET_SKIP = array( 'id', 'title', 'url', 'type', 'site', 'site_key', 'source_apps', 'score', 'publication_date', 'modification_date', 'image', 'author', 'categories', 'section', 'tags', 'crumb', 'description', 'abstract' );

	/**
	 * The first page of a search page opened with a query (D209): the same search the block's
	 * script will make, drawn on the server in the shape search-block.js's sync() and card()
	 * give it, so the results are on the first paint and the script's own answer moves
	 * nothing. Kept out of Turing's metrics, where the script's search is the one counted.
	 * Facets are left to the script: they sit beside the results, not above them.
	 *
	 * @param array $state The block's state: query, sort, perPage and the labels.
	 * @return array State to merge over it; none when Turing did not answer.
	 */
	public function first_page( array $state ): array {
		// phpcs:disable WordPress.Security.NonceVerification.Recommended -- a read-only page, as query().
		$filters = array_map( 'sanitize_text_field', (array) wp_unslash( $_GET['fq'] ?? array() ) );
		$page    = max( 1, absint( wp_unslash( $_GET['pg'] ?? 1 ) ) );
		// phpcs:enable WordPress.Security.NonceVerification.Recommended
		$query = '' !== trim( $state['query'] ) ? trim( $state['query'] ) : '*';
		$rows  = (int) $state['perPage'];

		$indexer  = new Viglet_Turing_Indexer( $this->settings );
		$response = ( new Viglet_Turing_API_Client( $this->settings ) )->for_render()->for_scope( $indexer )->search_unrecorded(
			array_merge(
				array(
					'q'    => $query,
					'p'    => $page,
					'rows' => $rows,
					'sort' => $state['sort'],
				),
				// The site's scope (D303), the block's own (D306), then what the visitor picked.
				$indexer->scope_query( array_merge( $state['fixedFilters'] ?? array(), $filters ) )
			)
		);
		// Unanswered here, the script asks as it always did.
		if ( ! is_array( $response ) || ! isset( $response['queryContext'] ) ) {
			return array();
		}

		$names   = (array) ( $response['queryContext']['defaultFields'] ?? array() );
		$field   = static fn ( array $fields, string $key, string $fallback ) => $fields[ $names[ $key ] ?? $fallback ] ?? '';
		$shop    = Viglet_Turing_WooCommerce::active();
		$offset  = ( $page - 1 ) * $rows;
		$cards   = $this->card_fields();
		$types   = $this->card_types();
		$rule    = self::snippet_rule();
		$results = array();
		foreach ( array_values( (array) ( $response['results']['document'] ?? array() ) ) as $i => $document ) {
			$fields = (array) ( $document['fields'] ?? array() );
			$url    = (string) $field( $fields, 'url', 'url' );
			$title  = html_entity_decode( wp_strip_all_tags( (string) $field( $fields, 'title', 'title' ) ) );
			$title  = '' !== $title ? $title : $url;
			$type   = Viglet_Turing_Mapping::document_type( $fields['type'] ?? '' );
			$looks  = $types[ $type ] ?? array(
				'date'  => '',
				'image' => '',
			);

			// An index built by another WordPress (D239): its links and uploads, read here by id.
			list( $url, $image ) = self::local_card(
				$url,
				(string) ( self::card_override( $fields, $looks['image'] ) ?? $field( $fields, 'image', 'image' ) ),
				(string) ( $fields['id'] ?? '' ),
				$indexer->site_key()
			);

			$snippet             = self::card_snippet( (string) $field( $fields, 'description', 'abstract' ), $fields, $rule );
			$date                = self::card_override( $fields, $looks['date'] ) ?? $fields['publication_date'] ?? $field( $fields, 'date', 'publication_date' );
			$timestamp           = is_numeric( $date ) ? (int) ( $date / 1000 ) : ( $date ? strtotime( (string) $date ) : false );
			$parts               = wp_parse_url( $url );
			$result              = array(
				'id'           => (string) ( $fields['id'] ?? '' ),
				'position'     => $offset + $i + 1,
				'url'          => $url,
				'title'        => $title,
				'type'         => $state['typeLabels'][ $type ] ?? $type,
				// The raw type the result element carries as data-type (T1367).
				'typeKey'      => Viglet_Turing_Mapping::type_key( $fields['type'] ?? '' ),
				'date'         => $timestamp ? self::card_day( $timestamp ) : '',
				'iso'          => $timestamp ? gmdate( 'c', $timestamp ) : '',
				'crumb'        => self::crumb( $url, $fields['crumb'] ?? null ),
				'image'        => $image,
				'snippet'      => $snippet['parts'],
				// The page or section a passage from another field starts with (Turing T1484).
				'snippetLabel' => $snippet['label'],
				// The snippet as plain text, so the server draws it at its height; the script then
				// puts the highlights in.
				'snippetText'  => '',
				'fields'       => self::card_values( $cards, $fields ),
				'hasFields'    => false,
				'price'        => '',
				// The site a sibling's result comes from (D303), as search-block.js's card() names it.
				'origin'       => (string) ( $indexer->sibling_of( (string) ( $fields['id'] ?? '' ) )['label'] ?? '' ),
				// The other copies of one work (Turing T1479), as search.js's alsoIn() lists them.
				'alsoIn'       => self::also_in( (array) ( $document['duplicateCluster'] ?? array() ), (string) ( $fields['id'] ?? '' ), $indexer ),
			);
			$result['hasAlsoIn'] = array() !== $result['alsoIn'];
			// A product's price row, as search-block.js's product() draws it (D173).
			if ( $shop && is_numeric( $fields['price'] ?? null ) ) {
				$price   = (float) $fields['price'];
				$regular = (float) ( $fields['regular_price'] ?? 0 );
				preg_match( '/:post:(\d+)$/', (string) ( $fields['id'] ?? '' ), $post );
				$result = array_merge(
					$result,
					array(
						'price'      => html_entity_decode( wp_strip_all_tags( wc_price( $price ) ) ),
						'regular'    => $regular > $price ? html_entity_decode( wp_strip_all_tags( wc_price( $regular ) ) ) : '',
						'productId'  => (int) ( $post[1] ?? 0 ),
						'cartLabel'  => str_replace( '%s', $title, $state['cartLabel'] ),
						'compareFor' => str_replace( '%s', $title, $state['compareFor'] ?? '%s' ),
					)
				);
			}
			$result['snippetText'] = self::snippet_line( $result['snippet'], $result['snippetLabel'] );
			$result['hasFields']   = array() !== $result['fields'];
			$results[]             = self::filter_card( $result, $fields );
		}//end foreach

		$total  = (int) ( $response['queryContext']['count'] ?? 0 );
		$config = $this->public_config();
		$pages  = array_values(
			array_map(
				static fn ( array $p ) => array(
					'page'    => $p['page'] ?? 0,
					'text'    => (string) ( $p['text'] ?? '' ),
					'current' => ! empty( $p['current'] ) || 'CURRENT' === ( $p['type'] ?? '' ),
				),
				array_filter( (array) ( $response['pagination'] ?? array() ), static fn ( $p ) => in_array( $p['type'] ?? '', array( 'PAGE', 'CURRENT' ), true ) )
			)
		);
		// A filtered page's facets are rebuilt by the script from an unfiltered answer, and its
		// applied filters are labelled from them: both are left to it there.
		$facets = $filters ? array() : self::facets( (array) ( $response['widget']['facet'] ?? array() ), $config, $indexer, $state );

		return array(
			'status'        => 'success',
			'total'         => $total,
			'results'       => $results,
			'facets'        => $facets,
			'pages'         => $pages,
			// What search-block.js's getters derive, which the server cannot run.
			/* translators: %d: how many results Turing found. */
			'summary'       => $total > 0 ? sprintf( _n( '%d result', '%d results', $total, 'viglet-turing-search' ), number_format_i18n( $total ) ) : $state['noneLabel'],
			'hasResults'    => $total > 0,
			'isEmpty'       => 0 === $total,
			'isLoading'     => false,
			'showSkeleton'  => false,
			'hasQuery'      => '' !== $state['query'],
			'hasFacets'     => ! empty( $facets ),
			'hasPages'      => count( $pages ) > 1,
			'hasSpotlights' => false,
			'canCompare'    => Viglet_Turing_WooCommerce::active() && '' !== (string) Viglet_Turing_Compare::page_url(),
			'spotlights'    => array_values(
				array_map(
					static fn ( array $spot ) => array(
						'url'     => (string) $spot['url'],
						'title'   => '' !== wp_strip_all_tags( (string) ( $spot['title'] ?? '' ) ) ? wp_strip_all_tags( (string) $spot['title'] ) : (string) $spot['url'],
						'content' => wp_strip_all_tags( (string) ( $spot['content'] ?? '' ) ),
					),
					array_filter(
						self::featured_spotlights( (array) ( $response['spotlights'] ?? array() ), (array) ( $response['results']['document'] ?? array() ) ),
						static fn ( $spot ) => ! empty( $spot['url'] )
					)
				)
			),
		);
	}

	/**
	 * The other copies of one work a result stands for (Turing T1479), as search.js's alsoIn()
	 * lists them: the members of its `duplicateCluster` other than itself, each with its link
	 * and the site it is on (the site its id names, else its `source`, else its host).
	 *
	 * @param array                 $cluster The result's `duplicateCluster`.
	 * @param string                $own_id  The result's own document id.
	 * @param Viglet_Turing_Indexer $indexer The site's indexer, which names the sites.
	 * @return array<int, array{key: string, url: string, label: string}>
	 */
	public static function also_in( array $cluster, string $own_id, Viglet_Turing_Indexer $indexer ): array {
		if ( empty( $cluster['duplicate'] ) || ! is_array( $cluster['members'] ?? null ) ) {
			return array();
		}
		$copies = array();
		foreach ( $cluster['members'] as $member ) {
			$member = (array) $member;
			$id     = (string) ( $member['id'] ?? '' );
			$url    = (string) ( $member['url'] ?? '' );
			if ( '' === $url || $id === $own_id ) {
				continue;
			}
			$key      = str_contains( $id, ':' ) ? strstr( $id, ':', true ) : '';
			$label    = '' !== $key ? $indexer->site_label( $key ) : '';
			$label    = '' !== $label ? $label : (string) ( $member['source'] ?? '' );
			$label    = '' !== $label ? $label : (string) wp_parse_url( $url, PHP_URL_HOST );
			$copies[] = array(
				'key'   => '' !== $id ? $id : $url,
				'url'   => self::local_card( $url, '', $id, $indexer->site_key() )[0],
				'label' => '' !== $label ? $label : $url,
			);
		}

		return $copies;
	}

	/**
	 * The spotlights to draw as featured cards (Turing T1455): not the ones the results already
	 * lead with. With "spotlight with results" on, Turing puts a pinned document in the results,
	 * marked `elevate`, and lists it in `spotlights` too. A spotlight is that document when its
	 * `referenceId` is an elevated result's id, or else its URL is that result's. As
	 * search.js's featuredSpotlights() does for the pages the script draws.
	 *
	 * @param array $spotlights The response's `spotlights`.
	 * @param array $documents  The response's `results.document`.
	 */
	public static function featured_spotlights( array $spotlights, array $documents ): array {
		$ids  = array();
		$urls = array();
		foreach ( $documents as $document ) {
			if ( empty( $document['elevate'] ) ) {
				continue;
			}
			$fields = (array) ( $document['fields'] ?? array() );
			if ( '' !== (string) ( $fields['id'] ?? '' ) ) {
				$ids[ (string) $fields['id'] ] = true;
			}
			if ( '' !== (string) ( $fields['url'] ?? '' ) ) {
				$urls[ (string) $fields['url'] ] = true;
			}
		}
		return array_values(
			array_filter(
				$spotlights,
				static fn ( $spot ) => ! ( isset( $ids[ (string) ( $spot['referenceId'] ?? '' ) ] ) || isset( $urls[ (string) ( $spot['url'] ?? '' ) ] ) )
			)
		);
	}

	/**
	 * Turing's facets as search-block.js's facets() gives them for an unfiltered answer: the
	 * site's own left out, values with no results dropped, a value facet's ties by label, and
	 * only the first values the block shows (the script adds the rest, hidden).
	 *
	 * The site's own scope is left out too, unless it lists sibling sites (D303): then it is the
	 * site facet, each value by its site's label.
	 *
	 * Turing T1443: a facet is named as the chips name it (the mapping's label, else the block's
	 * own field names, "Type" in the site's language) and a type value by its post type's name;
	 * the block's order and its single-value rule apply as search-block.js applies them.
	 *
	 * @param array                 $answered The response's `widget.facet`.
	 * @param array                 $config   The script's config, for which facets are ranges.
	 * @param Viglet_Turing_Indexer $indexer  The indexer that names the scope.
	 * @param array                 $state    The block's state: its labels, facet order and single-value rule.
	 */
	private static function facets( array $answered, array $config, Viglet_Turing_Indexer $indexer, array $state = array() ): array {
		$labels = array_column( (array) ( $config['facets'] ?? array() ), 'label', 'field' );
		$types  = (array) ( $state['typeLabels'] ?? array() );
		$ranges = array_column( array_filter( (array) ( $config['facets'] ?? array() ), static fn ( $f ) => ! empty( $f['range'] ) ), 'field' );
		$sites  = array() !== $indexer->sibling_sites();
		$facets = array();
		foreach ( $answered as $facet ) {
			$name = (string) ( $facet['name'] ?? '' );
			if ( ( 'site_key' === $name && ! $sites ) || empty( $facet['facets'] ) ) {
				continue;
			}
			if ( 'site_key' === $name ) {
				$facet = self::site_facet( $facet, $indexer );
			}
			$items = array_values( array_filter( (array) $facet['facets'], static fn ( $i ) => (int) ( $i['count'] ?? 0 ) > 0 ) );
			if ( 'type' === $name ) {
				$items = array_map( static fn ( array $i ) => array_merge( $i, array( 'label' => (string) ( $types[ (string) ( $i['label'] ?? '' ) ] ?? $i['label'] ?? '' ) ) ), $items );
			}
			if ( ! in_array( $name, $ranges, true ) ) {
				// Turing's order is by count; within a count, by label.
				usort(
					$items,
					static function ( $a, $b ) {
						$by_count = (int) $b['count'] <=> (int) $a['count'];
						return 0 !== $by_count ? $by_count : strcasecmp( (string) $a['label'], (string) $b['label'] );
					}
				);
			}
			if ( ! $items ) {
				continue;
			}
			$facets[] = array(
				'name'          => $name,
				'label'         => (string) ( self::named( $labels, $name ) ?? $state['fieldLabels'][ $name ] ?? $facet['label']['text'] ?? $name ),
				'items'         => array_map(
					static fn ( array $i ) => array(
						'label'    => (string) ( $i['label'] ?? '' ),
						'count'    => (int) $i['count'],
						'selected' => false,
						'target'   => array(
							'action'      => 'ADD',
							'field'       => $name,
							'filterQuery' => (string) ( $i['filterQuery'] ?? '' ),
						),
						'extra'    => false,
					),
					array_slice( $items, 0, self::FACET_VALUES_SHOWN )
				),
				'hasMore'       => count( $items ) > self::FACET_VALUES_SHOWN,
				// What is left behind "show more", never below zero (T1366).
				'more'          => max( 0, count( $items ) - self::FACET_VALUES_SHOWN ),
				'selectedCount' => 0,
			);
		}//end foreach

		return Viglet_Turing_Search_Block::arrange_facets( $facets, (array) ( $state['facetOrder'] ?? array() ), (bool) ( $state['singleFacets'] ?? true ) );
	}

	/**
	 * The label the mapping gives a facet (Turing T1443), or null when it gives none: an
	 * unlabelled mapped facet is listed under its field name, which names nothing.
	 *
	 * @param array<string, string> $labels The mapping's facet labels, by field.
	 * @param string                $name   The facet's field.
	 */
	private static function named( array $labels, string $name ): ?string {
		$label = (string) ( $labels[ $name ] ?? '' );

		return '' !== $label && $label !== $name ? $label : null;
	}

	/**
	 * Turing's `site_key` facet as the site facet (D303): named "Site", each value by its
	 * site's label, a key out of scope left out.
	 *
	 * @param array                 $facet   The facet as Turing answered it.
	 * @param Viglet_Turing_Indexer $indexer The indexer that names the scope.
	 */
	public static function site_facet( array $facet, Viglet_Turing_Indexer $indexer ): array {
		$keys            = $indexer->scope_keys();
		$facet['label']  = array( 'text' => __( 'Site', 'viglet-turing-search' ) );
		$facet['facets'] = array_values(
			array_map(
				static fn ( array $item ) => array_merge( $item, array( 'label' => $indexer->site_label( (string) $item['label'] ) ) ),
				array_filter( (array) ( $facet['facets'] ?? array() ), static fn ( $item ) => in_array( (string) ( $item['label'] ?? '' ), $keys, true ) )
			)
		);

		return $facet;
	}

	/**
	 * Where a result lives, as a reader scans it: its ancestors' titles from the document's
	 * `crumb` field (T1365), after the host only when the result is on another site (D263). A
	 * shopper on this site needs no domain, and a demo's localhost would read as one. A document
	 * indexed before the field existed keeps the URL's path segments.
	 *
	 * @param string $url   The result's URL.
	 * @param mixed  $trail The document's `crumb` field, its own title last; null when absent.
	 */
	public static function crumb( string $url, $trail = null ): string {
		$parts = wp_parse_url( $url );
		$home  = wp_parse_url( home_url( '/' ) );
		$here  = is_array( $home ) ? (string) ( $home['host'] ?? '' ) : '';
		$host  = (string) ( $parts['host'] ?? '' );
		if ( '' !== $host && isset( $parts['port'] ) ) {
			$host .= ':' . $parts['port'];
		}
		$own   = '' === $host || strtolower( (string) ( $parts['host'] ?? '' ) ) === strtolower( $here );
		$path  = null === $trail
			? explode( '/', (string) ( $parts['path'] ?? '' ) )
			: array_map(
				static fn ( $title ): string => html_entity_decode( wp_strip_all_tags( (string) $title ) ),
				array_slice( array_values( (array) $trail ), 0, -1 )
			);
		$crumb = array_merge( $own ? array() : array( $host ), $path );

		return implode( ' › ', array_filter( $crumb, static fn ( string $part ): bool => '' !== $part ) );
	}

	/**
	 * Where a card's snippet comes from when the description holds no match (Turing T1484):
	 * the fields a theme prefers, the pattern of the label a passage starts with, and the fields
	 * a card shows elsewhere, which never stand in for it. search.js's snippetSource() reads it.
	 *
	 * @return array{fields: array<int, string>, label: string, skip: array<int, string>}
	 */
	public static function snippet_rule(): array {
		/**
		 * Filters the fields a result card's snippet is taken from, in order, when the
		 * description holds no match: a document matched inside its pages shows that passage.
		 * `text`, then any other highlighted field, follow them.
		 *
		 * @param string[] $fields Field names; none by default.
		 */
		$fields = array_values( array_filter( array_map( 'strval', (array) apply_filters( 'viglet_turing_search_snippet_field', array() ) ) ) );
		/**
		 * Filters the pattern of the label a snippet passage starts with, such as a page:
		 * `^p\. \d+: ` shows `p. 3: …` as "p. 3 · …". A JavaScript regular expression, no
		 * delimiters; empty sets no label apart.
		 *
		 * @param string $pattern The pattern; empty by default.
		 */
		$label = (string) apply_filters( 'viglet_turing_search_snippet_label', '' );

		return array(
			'fields' => $fields,
			'label'  => $label,
			'skip'   => self::SNIPPET_SKIP,
		);
	}

	/**
	 * A card's snippet, as search-block.js's cardSnippet() makes it (Turing T1484): the
	 * description's parts when it holds the match, else the passage of the first field that
	 * does, its label set apart and cut to a window around the match.
	 *
	 * @param string $description The description, as Turing highlighted it.
	 * @param array  $fields      The document's fields.
	 * @param array  $rule        snippet_rule().
	 * @return array{parts: array<int, array{text: string, mark: bool}>, label: string}
	 */
	public static function card_snippet( string $description, array $fields, array $rule ): array {
		if ( str_contains( $description, '<mark>' ) ) {
			return array(
				'parts' => self::snippet( $description ),
				'label' => '',
			);
		}
		$named  = array_map( 'strval', (array) ( $rule['fields'] ?? array() ) );
		$skip   = array_merge( (array) ( $rule['skip'] ?? array() ), $named, array( 'text' ) );
		$others = array_values( array_diff( array_map( 'strval', array_keys( $fields ) ), $skip ) );
		sort( $others, SORT_STRING );
		foreach ( array_merge( $named, array( 'text' ), $others ) as $name ) {
			foreach ( (array) ( $fields[ $name ] ?? array() ) as $value ) {
				if ( is_scalar( $value ) && str_contains( (string) $value, '<mark>' ) ) {
					return self::snippet_passage( self::snippet( (string) $value ), (string) ( $rule['label'] ?? '' ) );
				}
			}
		}

		return array(
			'parts' => self::snippet( $description ),
			'label' => '',
		);
	}

	/**
	 * A passage's label set apart and the passage cut around its first match, as search.js's
	 * snippetParts() does.
	 *
	 * @param array<int, array{text: string, mark: bool}> $parts   The passage's parts.
	 * @param string                                      $pattern A JavaScript-style pattern, or empty.
	 * @return array{parts: array<int, array{text: string, mark: bool}>, label: string}
	 */
	private static function snippet_passage( array $parts, string $pattern ): array {
		$label = '';
		$text  = implode( '', array_column( $parts, 'text' ) );
		if ( '' !== $pattern ) {
			$found = @preg_match( '~' . str_replace( '~', '\~', $pattern ) . '~u', $text, $match, PREG_OFFSET_CAPTURE ); // phpcs:ignore WordPress.PHP.NoSilencedErrors.Discouraged -- a theme's invalid pattern sets no label apart.
			if ( 1 === $found && 0 === $match[0][1] && '' !== $match[0][0] ) {
				$label = trim( (string) preg_replace( '/[\s:·–—-]+$/u', '', $match[0][0] ) );
				$parts = self::slice_parts( $parts, mb_strlen( $match[0][0] ), mb_strlen( $text ) );
			}
		}

		return array(
			'parts' => self::around( $parts ),
			'label' => $label,
		);
	}

	/**
	 * The parts cut to SNIPPET_LENGTH characters around the first match, on word boundaries,
	 * an ellipsis on each side that was cut.
	 *
	 * @param array<int, array{text: string, mark: bool}> $parts The parts.
	 * @return array<int, array{text: string, mark: bool}>
	 */
	private static function around( array $parts ): array {
		$text   = implode( '', array_column( $parts, 'text' ) );
		$length = mb_strlen( $text );
		if ( $length <= self::SNIPPET_LENGTH ) {
			return $parts;
		}
		$first = 0;
		foreach ( $parts as $part ) {
			if ( $part['mark'] ) {
				break;
			}
			$first += mb_strlen( $part['text'] );
		}
		$start = max( 0, $first - intdiv( self::SNIPPET_LENGTH, 3 ) );
		if ( $start > 0 ) {
			$space = mb_strpos( $text, ' ', $start );
			$start = false !== $space && $space < $first ? $space + 1 : $start;
		}
		$end = min( $length, $start + self::SNIPPET_LENGTH );
		if ( $end < $length ) {
			$space = mb_strrpos( mb_substr( $text, 0, $end ), ' ' );
			$end   = false !== $space && $space > $first ? $space : $end;
		}
		$ellipsis = array(
			'text' => '…',
			'mark' => false,
		);

		return array_merge(
			$start > 0 ? array( $ellipsis ) : array(),
			self::slice_parts( $parts, $start, $end ),
			$end < $length ? array( $ellipsis ) : array()
		);
	}

	/**
	 * The parts between two character offsets of their joined text.
	 *
	 * @param array<int, array{text: string, mark: bool}> $parts The parts.
	 * @param int                                         $start Where to start.
	 * @param int                                         $end   Where to stop.
	 * @return array<int, array{text: string, mark: bool}>
	 */
	private static function slice_parts( array $parts, int $start, int $end ): array {
		$out = array();
		$at  = 0;
		foreach ( $parts as $part ) {
			$size = mb_strlen( $part['text'] );
			$from = max( $start, $at );
			$to   = min( $end, $at + $size );
			if ( $to > $from ) {
				$out[] = array(
					'text' => mb_substr( $part['text'], $from - $at, $to - $from ),
					'mark' => $part['mark'],
				);
			}
			$at += $size;
		}

		return $out;
	}

	/**
	 * A snippet as one line of plain text, its label first: `p. 3 · …`.
	 *
	 * @param array<int, array{text: string, mark: bool}> $parts The parts.
	 * @param string                                      $label The label, or empty.
	 */
	private static function snippet_line( array $parts, string $label ): string {
		$text = implode( '', array_column( $parts, 'text' ) );

		return '' !== $label ? $label . ' · ' . $text : $text;
	}

	/**
	 * A description with Turing's highlights as the parts search-block.js's highlighted() makes:
	 * each a run of text, marked or not.
	 *
	 * @param string $html Turing's description, `<mark>` around the matched words.
	 * @return array<int, array{text: string, mark: bool}>
	 */
	private static function snippet( string $html ): array {
		$parts = array();
		foreach ( (array) preg_split( '#(<mark>.*?</mark>)#s', $html, -1, PREG_SPLIT_DELIM_CAPTURE | PREG_SPLIT_NO_EMPTY ) as $part ) {
			$mark = str_starts_with( (string) $part, '<mark>' );
			$text = html_entity_decode( strip_tags( (string) $part ) ); // phpcs:ignore WordPress.WP.AlternativeFunctions.strip_tags_strip_tags -- the spaces between highlights are part of the text.
			if ( '' !== $text ) {
				$parts[] = array(
					'text' => $text,
					'mark' => $mark,
				);
			}
		}

		return $parts;
	}

	/**
	 * The search block's state for the editor's preview: Turing's answer to `*` for this site,
	 * in the shape search-block.js keeps, with the values its getters would derive. The
	 * server-side directive processing then draws it with the block's own markup.
	 *
	 * @param int   $rows   How many results to show.
	 * @param array $labels The block's labels: noneLabel, errorLabel, typeLabels.
	 * @return array State to merge over the block's own.
	 */
	public function preview_state( int $rows, array $labels ): array {
		$indexer  = new Viglet_Turing_Indexer( $this->settings );
		$response = ( new Viglet_Turing_API_Client( $this->settings ) )->for_render()->for_scope( $indexer )->search(
			'*',
			1,
			$rows,
			$indexer->scope_query( $labels['fixedFilters'] ?? array() )
		);
		if ( ! is_array( $response ) ) {
			return array(
				'status'  => 'error',
				'summary' => $labels['errorLabel'],
				'isError' => true,
			);
		}

		$cards   = $this->card_fields();
		$types   = $this->card_types();
		$results = array();
		foreach ( (array) ( $response['results']['document'] ?? array() ) as $document ) {
			$fields    = (array) ( $document['fields'] ?? array() );
			$url       = (string) ( $fields['url'] ?? '' );
			$type      = Viglet_Turing_Mapping::document_type( $fields['type'] ?? '' );
			$looks     = $types[ $type ] ?? array(
				'date'  => '',
				'image' => '',
			);
			$date      = self::card_override( $fields, $looks['date'] ) ?? $fields['publication_date'] ?? null;
			$timestamp = is_numeric( $date ) ? (int) ( $date / 1000 ) : ( $date ? strtotime( (string) $date ) : false );
			$parts     = wp_parse_url( $url );
			$values    = self::card_values( $cards, $fields );
			$card      = array(
				'url'       => $url,
				'title'     => wp_strip_all_tags( (string) ( $fields['title'] ?? $url ) ),
				'type'      => $labels['typeLabels'][ $type ] ?? $type,
				'typeKey'   => Viglet_Turing_Mapping::type_key( $fields['type'] ?? '' ),
				'date'      => $timestamp ? self::card_day( $timestamp ) : '',
				'iso'       => $timestamp ? gmdate( 'c', $timestamp ) : '',
				'crumb'     => self::crumb( $url, $fields['crumb'] ?? null ),
				'image'     => (string) ( self::card_override( $fields, $looks['image'] ) ?? $fields['image'] ?? '' ),
				'fields'    => $values,
				'hasFields' => array() !== $values,
				'origin'    => (string) ( $indexer->sibling_of( (string) ( $fields['id'] ?? '' ) )['label'] ?? '' ),
			);
			$results[] = self::filter_card( $card, $fields );
		}//end foreach

		$facets = array();
		foreach ( (array) ( $response['widget']['facet'] ?? array() ) as $facet ) {
			$site = 'site_key' === ( $facet['name'] ?? '' );
			if ( ( $site && array() === $indexer->sibling_sites() ) || empty( $facet['facets'] ) ) {
				continue;
			}
			if ( $site ) {
				$facet = self::site_facet( $facet, $indexer );
			}
			$facets[] = array(
				'name'  => (string) $facet['name'],
				'label' => (string) ( $facet['label']['text'] ?? $facet['name'] ),
				'items' => array_map(
					static fn ( $value ) => array(
						'label'    => (string) ( $value['label'] ?? '' ),
						'count'    => (int) ( $value['count'] ?? 0 ),
						'selected' => false,
						'extra'    => false,
					),
					array_slice( (array) $facet['facets'], 0, 5 )
				),
			);
		}//end foreach

		$total = (int) ( $response['queryContext']['count'] ?? count( $results ) );

		return array(
			'status'     => 'success',
			'query'      => '',
			'results'    => $results,
			'facets'     => $facets,
			'total'      => $total,
			/* translators: %d: how many results Turing found. */
			'summary'    => $total > 0 ? sprintf( _n( '%d result', '%d results', $total, 'viglet-turing-search' ), $total ) : $labels['noneLabel'],
			'hasFacets'  => ! empty( $facets ),
			'hasResults' => $total > 0,
			'isEmpty'    => 0 === $total,
		);
	}

	/**
	 * Mark the theme's Search block form so the overlay opens from it (`render_block_core/search`).
	 *
	 * @param string $html The block's markup.
	 * @return string The markup, its form carrying `data-viglet-turing-overlay`.
	 */
	public static function mark_search_form( string $html ): string {
		$tags = new WP_HTML_Tag_Processor( $html );
		if ( $tags->next_tag( array( 'tag_name' => 'form' ) ) ) {
			$tags->set_attribute( 'data-viglet-turing-overlay', '' );
		}

		return $tags->get_updated_html();
	}

	/**
	 * Hand the public config to the modules (read there with getConfig( 'viglet-turing' )).
	 * It is printed only on a page that loads the Interactivity API.
	 */
	public static function provide_config(): void {
		wp_interactivity_config( 'viglet-turing', viglet_turing_public_config() );
	}

	/**
	 * Answer the front end's main search query from Turing. Any other query, or Turing not
	 * answering, returns null and WordPress searches its database as it always did.
	 *
	 * @param array|null $posts Posts another filter already supplied, or null.
	 * @param WP_Query   $query The query.
	 * @return array|null
	 */
	public function posts_pre_query( $posts, WP_Query $query ) {
		if ( null !== $posts || is_admin() || ! $query->is_main_query() || ! $query->is_search() ) {
			return $posts;
		}

		$per_page = (int) $query->get( 'posts_per_page' );
		$per_page = $per_page > 0 ? $per_page : (int) get_option( 'posts_per_page', 10 );
		$page     = max( 1, (int) $query->get( 'paged' ) );

		$found = $this->search( (string) $query->get( 's' ), $page, $per_page );
		if ( null === $found ) {
			return null;
		}

		$query->found_posts   = $found['total'];
		$query->max_num_pages = (int) ceil( $found['total'] / $per_page );

		if ( 'ids' === $query->get( 'fields' ) ) {
			return $found['ids'];
		}

		$own = empty( $found['ids'] ) ? array() : get_posts(
			array(
				'post__in'       => $found['ids'],
				'orderby'        => 'post__in',
				'post_type'      => 'any',
				'posts_per_page' => count( $found['ids'] ),
			)
		);
		if ( array() === $found['remote'] ) {
			return $own;
		}

		// A sibling's results among this site's posts, in Turing's order (D303).
		$by_id = array();
		foreach ( $own as $post ) {
			$by_id[ $post->ID ] = $post;
		}
		$posts = array();
		foreach ( $found['order'] as $hit ) {
			if ( is_int( $hit ) ) {
				if ( isset( $by_id[ $hit ] ) ) {
					$posts[] = $by_id[ $hit ];
				}
				continue;
			}
			$posts[] = self::remote_post( $found['remote'][ $hit ], count( $posts ) );
		}

		return $posts;
	}

	/**
	 * The first id a sibling's result takes as a post (D303), far above any a database hands
	 * out, so it never names a real post. WordPress refuses an id of zero or below.
	 */
	private const REMOTE_POST_ID = PHP_INT_MAX - 1000;

	/**
	 * The addresses of the sibling results this request drew as posts, by their post id.
	 *
	 * @var array<int, string>
	 */
	private static array $remote_urls = array();

	/**
	 * A sibling's result as a post the theme's search template draws like any other (D303):
	 * its title, an excerpt, its date and a link to its own site. It is kept in the object
	 * cache for this request only, so a block theme's post blocks, which read a post by its
	 * id, find it; it is never written to the database.
	 *
	 * @param array $hit      The document's url, title, description and date, and its site.
	 * @param int   $position Its place among this page's results.
	 */
	public static function remote_post( array $hit, int $position ): WP_Post {
		$id    = self::REMOTE_POST_ID + $position;
		$title = html_entity_decode( wp_strip_all_tags( (string) $hit['title'] ) );
		$text  = html_entity_decode( wp_strip_all_tags( (string) $hit['description'] ) );
		$at    = is_numeric( $hit['date'] ) ? (int) ( $hit['date'] / 1000 ) : (int) strtotime( (string) $hit['date'] );
		$date  = $at > 0 ? $at : time();
		$post  = new WP_Post(
			(object) array(
				'ID'                => $id,
				'post_author'       => 0,
				'post_date'         => gmdate( 'Y-m-d H:i:s', $date ),
				'post_date_gmt'     => gmdate( 'Y-m-d H:i:s', $date ),
				'post_modified'     => gmdate( 'Y-m-d H:i:s', $date ),
				'post_modified_gmt' => gmdate( 'Y-m-d H:i:s', $date ),
				'post_title'        => '' !== $title ? $title : (string) $hit['url'],
				'post_excerpt'      => $text,
				'post_content'      => $text,
				'post_status'       => 'publish',
				'post_name'         => sanitize_title( $title ),
				'post_type'         => 'post',
				'comment_status'    => 'closed',
				'ping_status'       => 'closed',
				'guid'              => (string) $hit['url'],
				'filter'            => 'raw',
			)
		);
		wp_cache_set( $id, $post, 'posts', MINUTE_IN_SECONDS );
		if ( array() === self::$remote_urls ) {
			add_filter( 'post_link', array( self::class, 'remote_link' ), 99, 2 );
		}
		self::$remote_urls[ $id ] = (string) $hit['url'];

		return $post;
	}

	/**
	 * A sibling's result links to its own site, never to a post of this one (`post_link`).
	 *
	 * @param string  $link The permalink WordPress built.
	 * @param WP_Post $post The post.
	 */
	public static function remote_link( $link, $post ) {
		return self::$remote_urls[ $post->ID ] ?? $link;
	}

	/**
	 * One page of Turing's answer for the documents this site searches, with the total; null
	 * when Turing could not answer.
	 *
	 * A shared SN site holds other sites' documents too, so the search is scoped to this site
	 * key and the sibling keys it also searches (D303). This site's posts come back as post
	 * ids (`ids`); a sibling's documents as what a post is drawn from (`remote`); `order`
	 * lists both in Turing's order, a post by its id and a sibling's result by its index in
	 * `remote`. Any other id (one of this site's terms, say) is skipped.
	 *
	 * @param string $query    What the visitor typed.
	 * @param int    $page     The page, from 1.
	 * @param int    $per_page Results per page.
	 * @return array{ids: int[], remote: array<string, array{url: string, title: string, description: string, date: mixed, site: string}>, order: array<int, int|string>, total: int}|null
	 */
	public function search( string $query, int $page, int $per_page ): ?array {
		$indexer = new Viglet_Turing_Indexer( $this->settings );
		// A page read (D328): while Turing is down WordPress searches its own database at once.
		$client   = ( new Viglet_Turing_API_Client( $this->settings ) )->for_render()->for_scope( $indexer );
		$response = $client->search( '' !== trim( $query ) ? $query : '*', $page, $per_page, $indexer->scope_query() );
		if ( is_wp_error( $response ) ) {
			return null;
		}

		$prefix = $indexer->site_key() . ':post:';
		$ids    = array();
		$remote = array();
		$order  = array();
		foreach ( (array) ( $response['results']['document'] ?? array() ) as $document ) {
			$fields = (array) ( $document['fields'] ?? array() );
			$doc_id = (string) ( $fields['id'] ?? '' );
			if ( str_starts_with( $doc_id, $prefix ) && ctype_digit( substr( $doc_id, strlen( $prefix ) ) ) ) {
				$ids[]   = (int) substr( $doc_id, strlen( $prefix ) );
				$order[] = (int) substr( $doc_id, strlen( $prefix ) );
				continue;
			}
			$sibling = $indexer->sibling_of( $doc_id );
			if ( null !== $sibling && '' !== (string) ( $fields['url'] ?? '' ) ) {
				$key            = 'r' . count( $remote );
				$order[]        = $key;
				$remote[ $key ] = array(
					'url'         => (string) $fields['url'],
					'title'       => (string) ( $fields['title'] ?? '' ),
					'description' => (string) ( $fields['abstract'] ?? $fields['description'] ?? '' ),
					'date'        => $fields['publication_date'] ?? '',
					'site'        => $sibling['label'],
				);
			}
		}//end foreach

		return array(
			'ids'    => $ids,
			'remote' => $remote,
			'order'  => $order,
			'total'  => (int) ( $response['queryContext']['count'] ?? count( $ids ) ),
		);
	}

	/**
	 * What a browser needs to search this site through Turing itself: never the API key.
	 * Facets are the mapped fields marked as facets, with their labels and types.
	 *
	 * `analytics` is there only when the site reports something: whether clicks go to Turing,
	 * whether events go to Google Analytics (and which measurement), and whether the visitor's
	 * statistics consent is needed first (see analytics()).
	 *
	 * @return array{url: string, site: string, locale: string, siteKey: string, facets: array<int, array{field: string, label: string, type: string, multi: bool}>, analytics?: array{clicks: bool, ga: bool, measurementId: string, requireConsent: bool}}
	 */
	public function public_config(): array {
		$facets = array();
		foreach ( ( new Viglet_Turing_Mapping( $this->settings ) )->all() as $type_mapping ) {
			foreach ( $type_mapping['fields'] as $field ) {
				$label = '' !== $field['facet_label'] ? $field['facet_label'] : $field['field'];
				if ( $field['facet'] && ! isset( $facets[ $field['field'] ] ) ) {
					$facets[ $field['field'] ] = array(
						'field' => $field['field'],
						'label' => $label,
						'type'  => $field['type'],
						'multi' => $field['multi'],
					);
				}
				// A range facet filters as `<field>_range:<range label>`, so the chip names it too.
				$range = Viglet_Turing_Mapping::range_facet_name( $field['field'] );
				if ( $field['range'] && ! isset( $facets[ $range ] ) ) {
					$facets[ $range ] = array(
						'field' => $range,
						'label' => $label,
						'type'  => $field['type'],
						'multi' => false,
						'range' => true,
					);
					// Which way a date's periods run (D307), so a period read from a sentence
					// (D324) lands on the agenda's dates to come, or a past date's.
					if ( 'DATE' === $field['type'] ) {
						$facets[ $range ]['periods'] = (string) ( $field['periods'] ?? 'past' );
					}
				}
			}//end foreach
		}//end foreach
		// The people, organisations and places Turing finds in the text (D310), as Fields names them.
		$facets += ( new Viglet_Turing_Entities( $this->settings ) )->public_facets();

		$config = array(
			'url'      => untrailingslashit( '' !== (string) $this->settings['public_url'] ? $this->settings['public_url'] : $this->settings['server_url'] ),
			'site'     => (string) $this->settings['site_name'],
			'locale'   => (string) $this->settings['locale'],
			'siteKey'  => ( new Viglet_Turing_Indexer( $this->settings ) )->site_key(),
			// Where a post of this site opens when its indexed URL is another WordPress's (D239).
			'home'     => home_url( '/' ),
			// Where a browser reports that Turing refused an AI call with 429 (D332).
			'aiPaused' => rest_url( 'viglet-turing/v1/ai-paused' ),
			'facets'   => array_values( $facets ),
			// The mapped fields a result card shows as labelled lines (D305).
			'cards'    => $this->card_fields(),
			// Where a card's snippet comes from when the description holds no match (Turing T1484).
			'snippet'  => self::snippet_rule(),
		);
		// The sites a search here also reads (D303): their keys for the scope, their labels for
		// the site facet and a card's origin, their addresses for the assistant's navigate.
		$indexer  = new Viglet_Turing_Indexer( $this->settings );
		$siblings = $indexer->sibling_sites();
		if ( array() !== $siblings ) {
			$config['sites']     = $siblings;
			$config['siteLabel'] = $indexer->site_label( $indexer->site_key() );
		}
		// Each type's card date and image fields, where a type changed them (D305).
		$card_types = $this->card_types();
		if ( array() !== $card_types ) {
			$config['cardTypes'] = $card_types;
		}
		// The results page on another site (D304), so a theme's own field sends its query there.
		$remote = $this->remote_search_url();
		if ( '' !== $remote ) {
			$config['searchUrl'] = $remote;
		}
		$analytics = $this->analytics();
		if ( null !== $analytics ) {
			$config['analytics'] = $analytics;
		}
		// A product result's price and "Add to cart" (D173).
		$shop = Viglet_Turing_WooCommerce::shop_config();
		if ( null !== $shop ) {
			$config['shop'] = $shop;
		}

		return $config;
	}

	/**
	 * What the browser reports about searches, or null when the site reports nothing.
	 *
	 * Events carry the query, a document id and a rank: nothing about the visitor, and no
	 * cookie of the plugin's is set. Even so, nothing is sent before the visitor allows statistics. A consent
	 * plugin speaking the WP Consent API answers that in the browser. Without one nothing is
	 * sent, unless the site states through the `viglet_turing_tracking_consent` filter that it
	 * gathers that consent some other way.
	 *
	 * @return array{clicks: bool, ga: bool, measurementId: string, requireConsent: bool}|null
	 */
	public function analytics(): ?array {
		$clicks = ! empty( $this->settings['track_clicks'] );
		$ga     = ! empty( $this->settings['analytics_ga'] );
		if ( ! $clicks && ! $ga ) {
			return null;
		}

		/**
		 * Filters whether visitors count as consenting to statistics when no consent plugin
		 * speaks the WP Consent API. Ignored when one does: the visitor's choice decides.
		 * Off by default: nothing is sent until a consent plugin is installed, or the site
		 * returns true here because it obtains the visitor's consent by other means.
		 *
		 * @param bool $consent True only when the site already has the visitor's consent.
		 */
		$consent = (bool) apply_filters( 'viglet_turing_tracking_consent', false );

		return array(
			'clicks'         => $clicks,
			'ga'             => $ga,
			'measurementId'  => $ga ? (string) $this->settings['ga_measurement_id'] : '',
			'requireConsent' => function_exists( 'wp_has_consent' ) || ! $consent,
		);
	}

	/** How many links the immersive overlay's Explore row holds (D311). */
	public const EXPLORE_MAX = 8;

	/**
	 * The immersive overlay's Explore row (D311), as the setting keeps it: one `Label | URL` per
	 * line, each URL absolute http(s) or relative to this site's root (`/events/`). A line with no
	 * label, or with any other URL (`javascript:`, `//host`, a bare word), is dropped; the first
	 * EXPLORE_MAX are kept. Also takes the stored list back, so saving it again changes nothing.
	 *
	 * @param string|array $input The lines as typed, or the stored list.
	 * @return array<int, array{label: string, url: string}>
	 */
	public static function sanitize_explore( $input ): array {
		$lines = is_array( $input )
			? array_map(
				static fn ( $link ): string => is_array( $link ) ? (string) ( $link['label'] ?? '' ) . ' | ' . (string) ( $link['url'] ?? '' ) : '',
				$input
			)
			: preg_split( '/\R/', (string) $input );
		$links = array();
		foreach ( (array) $lines as $line ) {
			$at = strrpos( (string) $line, '|' );
			if ( false === $at ) {
				continue;
			}
			$label = sanitize_text_field( substr( (string) $line, 0, $at ) );
			$url   = self::explore_url( trim( substr( (string) $line, $at + 1 ) ) );
			if ( '' === $label || '' === $url ) {
				continue;
			}
			$links[] = array(
				'label' => $label,
				'url'   => $url,
			);
			if ( count( $links ) >= self::EXPLORE_MAX ) {
				break;
			}
		}

		return $links;
	}

	/**
	 * An Explore link's URL: absolute http(s) with a host, or a path from this site's root.
	 * Anything else is ''.
	 *
	 * @param string $url The URL as typed.
	 */
	private static function explore_url( string $url ): string {
		if ( 1 === preg_match( '#^/(?![/\\\\])#', $url ) ) {
			return esc_url_raw( $url, array( 'http', 'https' ) );
		}
		$parts  = wp_parse_url( $url );
		$scheme = strtolower( (string) ( is_array( $parts ) ? ( $parts['scheme'] ?? '' ) : '' ) );
		if ( ! in_array( $scheme, array( 'http', 'https' ), true ) || empty( $parts['host'] ) ) {
			return '';
		}

		return esc_url_raw( $url, array( 'http', 'https' ) );
	}

	/**
	 * The Explore row the immersive overlay's zero state shows (D311); none in the list layout.
	 *
	 * @return array<int, array{label: string, url: string}>
	 */
	public function overlay_explore(): array {
		if ( 'immersive' !== ( $this->settings['overlay_layout'] ?? '' ) ) {
			return array();
		}

		return self::sanitize_explore( (array) ( $this->settings['overlay_explore'] ?? array() ) );
	}

	/**
	 * A GA4 measurement id (`G-` and letters or digits), upper-cased; anything else is empty.
	 *
	 * @param string $id What was typed.
	 */
	public static function sanitize_measurement_id( string $id ): string {
		$id = strtoupper( trim( $id ) );

		return 1 === preg_match( '/^G-[A-Z0-9]{4,20}$/', $id ) ? $id : '';
	}
}
