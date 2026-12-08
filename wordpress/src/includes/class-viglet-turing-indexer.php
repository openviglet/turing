<?php
/**
 * Viglet Turing Indexer
 *
 * Handles indexing WordPress content into Turing using the TurSNJobItems format.
 *
 * @package Viglet_Turing
 */

if ( ! defined( 'ABSPATH' ) ) {
	exit;
}

/**
 * Turns posts into Turing job items and sends them.
 */
class Viglet_Turing_Indexer {

	/**
	 * The client the job items go through.
	 *
	 * @var Viglet_Turing_API_Client
	 */
	private Viglet_Turing_API_Client $client;

	/**
	 * The plugin settings this indexer was built with.
	 *
	 * @var array
	 */
	private array $settings;

	/**
	 * The per-post-type field mapping.
	 *
	 * @var Viglet_Turing_Mapping
	 */
	private Viglet_Turing_Mapping $mapping;

	/**
	 * Build an indexer over the given settings, or over the stored ones.
	 *
	 * @param array|null $settings The plugin settings; null reads them from the options table.
	 */
	public function __construct( ?array $settings = null ) {
		$this->settings = $settings ?? viglet_turing_get_settings();
		$this->client   = new Viglet_Turing_API_Client( $this->settings );
		$this->mapping  = new Viglet_Turing_Mapping( $this->settings );
	}

	/**
	 * Send the mapped fields' manifest to Turing when it changed since the last one.
	 *
	 * @param bool $force Send even when the same manifest went through.
	 * @return array{sent: bool, success: bool, message: string}
	 */
	public function provision( bool $force = false ): array {
		return $this->mapping->provision( $this->client, $force );
	}

	/**
	 * The indexed post this page is about (D242): the singular post shown, when it is one the
	 * site indexes, so a question asked on it can name its document to Turing. Otherwise null.
	 */
	public function subject(): ?WP_Post {
		$post = is_singular() ? get_post() : null;
		return $post instanceof WP_Post && $this->should_index( $post ) ? $post : null;
	}

	/**
	 * Check if a post should be indexed based on settings.
	 *
	 * @param WP_Post $post The candidate post.
	 */
	public function should_index( WP_Post $post ): bool {
		/**
		 * Filters whether a post is in search, for the rules a mapped field cannot express.
		 *
		 * @param bool    $index Whether the plugin would index it.
		 * @param WP_Post $post  The post.
		 */
		return (bool) apply_filters( 'viglet_turing_should_index', $this->indexable( $post ), $post );
	}

	/**
	 * Whether a post may be promoted or linked to every visitor (T1372): one the plugin indexes,
	 * and not behind a password. Not `is_post_publicly_viewable()`: a non-public type (a
	 * shortcut to a page elsewhere) is in search, so it may be pinned or listed as related too.
	 * Turing T1438: a PDF in search is an attachment, never a published post, and qualifies
	 * when the PDF indexing takes it.
	 *
	 * @param WP_Post $post The candidate post.
	 */
	public function promotable( WP_Post $post ): bool {
		if ( '' !== $post->post_password ) {
			return false;
		}

		return Viglet_Turing_Pdf::is_pdf( $post )
			? ( new Viglet_Turing_Pdf( $this->settings ) )->indexable( $post )
			: $this->should_index( $post );
	}

	/**
	 * The address a post's indexed document holds (T1372): the permalink, or whatever the
	 * `viglet_turing_document` filter put there, such as a shortcut's outside destination; a
	 * PDF's file (Turing T1438). Empty when it is not an http(s) address, so nothing links to it.
	 *
	 * @param WP_Post $post The post.
	 */
	public function indexed_url( WP_Post $post ): string {
		$url = Viglet_Turing_Pdf::is_pdf( $post )
			? (string) wp_get_attachment_url( $post->ID )
			: (string) ( $this->build_attributes( $post )['url'] ?? '' );

		return self::web_url( $url );
	}

	/**
	 * `$url` when it is an http(s) address, else empty (T1372).
	 *
	 * @param string $url A document's address.
	 */
	public static function web_url( string $url ): string {
		$parts  = wp_parse_url( $url );
		$scheme = is_array( $parts ) ? strtolower( (string) ( $parts['scheme'] ?? '' ) ) : '';

		return in_array( $scheme, array( 'http', 'https' ), true ) ? $url : '';
	}

	/**
	 * Whether a post is in search by the settings, the mapping and its own date (D308).
	 *
	 * @param WP_Post $post The candidate post.
	 */
	private function indexable( WP_Post $post ): bool {
		if ( 'publish' !== $post->post_status ) {
			return false;
		}

		if ( wp_is_post_revision( $post->ID ) ) {
			return false;
		}

		$indexable_types = viglet_turing_get_indexable_types();
		if ( ! in_array( $post->post_type, $indexable_types, true ) ) {
			return false;
		}

		$exclude_ids = $this->get_excluded_ids();
		if ( in_array( $post->ID, $exclude_ids, true ) ) {
			return false;
		}

		if ( $this->mapping->excludes_type( $post->post_type ) ) {
			return false;
		}

		// A post past its type's "Leaves search on" date is out (D308).
		$expiry = $this->mapping->expiry( $post );
		if ( null !== $expiry && $expiry <= time() ) {
			return false;
		}

		return ! get_post_meta( $post->ID, Viglet_Turing_Mapping::EXCLUDE_META, true );
	}

	/**
	 * The hook that takes a post out of search when its date passes (D308).
	 */
	public const EXPIRE_HOOK = 'viglet_turing_expire';

	/**
	 * Schedule a post's leaving search for the moment its date passes, replacing whatever was
	 * scheduled for it before; a post with no date, or one already past, gets none.
	 *
	 * @param WP_Post $post The post being indexed.
	 */
	public function schedule_expiry( WP_Post $post ): void {
		wp_clear_scheduled_hook( self::EXPIRE_HOOK, array( $post->ID ) );
		$expiry = $this->mapping->expiry( $post );
		if ( null !== $expiry && $expiry > time() ) {
			wp_schedule_single_event( $expiry, self::EXPIRE_HOOK, array( $post->ID ) );
		}
	}

	/**
	 * The scheduled moment: take the post out of search when it no longer belongs there. A
	 * post whose date moved forward meanwhile stays, and its new moment is scheduled.
	 *
	 * @param int $post_id The post.
	 */
	public function expire( int $post_id ): void {
		$post = get_post( $post_id );
		if ( ! $post instanceof WP_Post || ! $this->should_index( $post ) ) {
			if ( $this->deindex_post( $post_id )['success'] ) {
				// The PDFs it alone held leave with it (D319).
				( new Viglet_Turing_Pdf( $this->settings ) )->settle( array(), array( $post_id ) );
			}
			return;
		}
		$this->schedule_expiry( $post );
	}

	/**
	 * Index a single post.
	 *
	 * @param WP_Post $post The post to index.
	 */
	public function index_post( WP_Post $post ): array {
		return $this->client->import( array( $this->build_create_item( $post ) ) );
	}

	/**
	 * Remove a post from the index.
	 *
	 * @param int $post_id The post to remove.
	 */
	public function deindex_post( int $post_id ): array {
		return $this->client->deindex( array( $this->build_delete_item( $post_id ) ) );
	}

	/**
	 * The job item that indexes a post.
	 *
	 * @param WP_Post $post The post to index.
	 */
	public function build_create_item( WP_Post $post ): array {
		// Every path that indexes a post comes through here, so each one schedules its leaving.
		$this->schedule_expiry( $post );

		return $this->client->build_create_item( $this->build_attributes( $post ) );
	}

	/**
	 * The job item that removes a post from the index.
	 *
	 * @param int $post_id The post to remove.
	 */
	public function build_delete_item( int $post_id ): array {
		return $this->client->build_delete_item( $this->build_doc_id( $post_id ) );
	}

	/**
	 * The job item that removes a post's copy under the id used before the site key (D148).
	 *
	 * @param int $post_id The post.
	 */
	public function build_legacy_delete_item( int $post_id ): array {
		return $this->client->build_delete_item( $this->legacy_doc_id( $post_id ) );
	}

	/**
	 * Index a batch of posts. Returns progress info.
	 *
	 * @param string $post_type Post type to index.
	 * @param int    $offset    Offset to start from.
	 * @return array{indexed: int, total: int, offset: int, done: bool, percent: float, message: string, error?: bool} `error` is set when Turing refused or did not answer the import, and the offset is not advanced.
	 */
	public function index_batch( string $post_type = 'post', int $offset = 0 ): array {
		$batch_size = (int) $this->settings['batch_size'];
		if ( $batch_size <= 0 ) {
			$batch_size = 50;
		}

		if ( 0 === $offset ) {
			$this->provision();
		}

		$types = ( 'all' === $post_type ) ? viglet_turing_get_indexable_types() : array( $post_type );

		$args = array(
			'post_type'      => $types,
			'post_status'    => 'publish',
			'posts_per_page' => $batch_size,
			'offset'         => $offset,
			'orderby'        => 'ID',
			'order'          => 'ASC',
			'no_found_rows'  => false,
		);

		$exclude_ids = $this->get_excluded_ids();
		if ( ! empty( $exclude_ids ) ) {
			// The settings' "Exclude IDs": a short list an admin types, not a growing set.
			$args['post__not_in'] = $exclude_ids; // phpcs:ignore WordPressVIPMinimum.Performance.WPQueryParams.PostNotIn_post__not_in
		}

		$query     = new WP_Query( $args );
		$total     = (int) $query->found_posts;
		$job_items = array();
		$result    = array( 'success' => true );

		if ( $query->have_posts() ) {
			foreach ( $query->posts as $post ) {
				$job_items[] = $this->build_create_item( $post );
				// Index All is also the migration: the copy indexed under the id used before the
				// site key (D148) goes in the same call. Deleting an id that is not there is a no-op.
				$job_items[] = $this->client->build_delete_item( $this->legacy_doc_id( $post->ID ) );
			}

			if ( ! empty( $job_items ) ) {
				$result = $this->client->import( $job_items );
			}
			if ( $result['success'] ) {
				// The PDFs these posts newly attach or link go with them (D319).
				( new Viglet_Turing_Pdf( $this->settings ) )->settle( $query->posts, array() );
			}
		}

		wp_reset_postdata();

		if ( ! $result['success'] ) {
			return array(
				'indexed' => 0,
				'total'   => $total,
				'offset'  => $offset,
				'done'    => false,
				'percent' => $total > 0 ? round( ( $offset / $total ) * 100, 1 ) : 0,
				'error'   => true,
				'message' => $result['message'],
			);
		}

		$indexed    = count( $query->posts );
		$new_offset = $offset + $indexed;
		$done       = $new_offset >= $total;
		$percent    = $total > 0 ? round( ( $new_offset / $total ) * 100, 1 ) : 100;

		return array(
			'indexed' => $indexed,
			'total'   => $total,
			'offset'  => $new_offset,
			'done'    => $done,
			'percent' => min( $percent, 100 ),
			'message' => $done
				/* translators: %d: how many documents were indexed. */
				? sprintf( __( 'Indexing complete. %d documents indexed.', 'viglet-turing-search' ), $new_offset )
				/* translators: 1: documents indexed so far, 2: documents to index in all. */
				: sprintf( __( 'Indexed %1$d of %2$d documents...', 'viglet-turing-search' ), $new_offset, $total ),
		);
	}

	/**
	 * Delete this site's documents from Turing, and only this site's: the ones whose
	 * `site_key` is this site key, so other sites sharing the SN site keep theirs.
	 *
	 * Turing's import deletes by id or by type and by nothing else, so the ids are listed
	 * through search (`fq[]=site_key:<key>`) and removed by id until Turing deletes by field
	 * (T1112). Documents indexed before the
	 * site key carry no `site_key` and are not found here; Index All removes those.
	 */
	public function delete_all(): bool {
		$this->provision();
		// One delete by the field this site's documents share (Turing T1112), not a listing
		// paged through and deleted one id at a time.
		$result = $this->client->deindex( array( $this->client->build_delete_by_fields( array( 'site_key' => $this->site_key() ) ) ) );

		return $result['success'];
	}

	/**
	 * Every document id Turing holds under this site key, or null when the search failed.
	 *
	 * @return array<int, string>|null
	 */
	public function list_site_ids(): ?array {
		$rows = 100;
		$ids  = array();

		// A ceiling, not a limit anyone should meet: 1000 pages of 100 is a site of 100k documents.
		for ( $page = 1; $page <= 1000; $page++ ) {
			$response = $this->client->search( '*', $page, $rows, array( 'fq[]' => $this->own_filter() ) );
			if ( is_wp_error( $response ) ) {
				return null;
			}

			$documents = $response['results']['document'] ?? array();
			foreach ( $documents as $document ) {
				if ( isset( $document['fields']['id'] ) ) {
					$ids[] = (string) $document['fields']['id'];
				}
			}

			$total = (int) ( $response['queryContext']['count'] ?? 0 );
			if ( count( $documents ) < $rows || count( $ids ) >= $total ) {
				break;
			}
		}

		return array_values( array_unique( $ids ) );
	}

	/**
	 * The key that starts every document id and fills the `site_key` field: the configured
	 * one, or this site's host and path (so each site of a multisite network has its own).
	 */
	public function site_key(): string {
		$configured = self::sanitize_site_key( (string) ( $this->settings['site_key'] ?? '' ) );
		if ( '' !== $configured ) {
			return $configured;
		}

		$home = wp_parse_url( home_url() );
		$key  = self::sanitize_site_key( ( $home['host'] ?? '' ) . ( $home['path'] ?? '' ) );

		return '' !== $key ? $key : 'WordPress';
	}

	/**
	 * The filter query that names this site's own documents, for what only ever reads them:
	 * delete, the sweep's listing, Tuning's preview and the counts the admin shows.
	 */
	public function own_filter(): string {
		return 'site_key:' . $this->site_key();
	}

	/**
	 * The other sites of a shared SN site that a search here also reads (D303, "Also search
	 * these sites"): each one's key, label and address, never this site's own key.
	 *
	 * @return array<int, array{key: string, label: string, url: string}>
	 */
	public function sibling_sites(): array {
		$own = $this->site_key();

		return array_values(
			array_filter(
				Viglet_Turing_Settings::search_sites( $this->settings['search_site_keys'] ?? array() ),
				static fn ( array $site ): bool => $site['key'] !== $own
			)
		);
	}

	/**
	 * The site keys a visitor's search reads: this site's own first, then its siblings'.
	 *
	 * @return array<int, string>
	 */
	public function scope_keys(): array {
		return array_merge( array( $this->site_key() ), array_column( $this->sibling_sites(), 'key' ) );
	}

	/**
	 * Every filter query that keeps a visitor's search to the documents this site searches
	 * (D303): the one seam the search page, its first paint, the editor's preview and the
	 * template results share with the browser's `scopeFilters` (`public/search.js`). Its
	 * values are alternatives, which only scope_query() says to Turing.
	 *
	 * @return array<int, string>
	 */
	public function scope_filters(): array {
		return array_map( static fn ( string $key ): string => 'site_key:' . $key, $this->scope_keys() );
	}

	/**
	 * The filter parameters of a visitor's search (D303): the scope, then the filters given.
	 *
	 * A given `site_key` filter naming a key in scope narrows the search to the keys named
	 * that way (the site facet); one naming any other key is dropped, so a filter in the URL
	 * cannot widen the search past the scope. With more than one key left, `fqi.op=OR` makes
	 * them alternatives: Turing intersects one field's values otherwise. It is request-wide
	 * (Turing T1223), so two values a visitor picks in another facet are alternatives too.
	 *
	 * @param array<int, string> $fq The block's fixed filters and the visitor's.
	 * @return array{'fq[]': array<int, string>, 'fqi.op'?: string}
	 */
	public function scope_query( array $fq = array() ): array {
		$keys   = $this->scope_keys();
		$picked = array();
		$rest   = array();
		foreach ( $fq as $filter ) {
			$filter = (string) $filter;
			if ( ! str_starts_with( $filter, 'site_key:' ) ) {
				$rest[] = $filter;
				continue;
			}
			$key = substr( $filter, strlen( 'site_key:' ) );
			if ( in_array( $key, $keys, true ) && ! in_array( $key, $picked, true ) ) {
				$picked[] = $key;
			}
		}
		$sites  = array() !== $picked ? $picked : $keys;
		$params = array( 'fq[]' => array_merge( array_map( static fn ( string $key ): string => 'site_key:' . $key, $sites ), $rest ) );
		if ( count( $sites ) > 1 ) {
			$params['fqi.op'] = 'OR';
		}

		return $params;
	}

	/**
	 * The label a document's site goes by on a card and in the site facet (D303): a sibling's
	 * configured label, this site's name for its own key, and empty for any other key.
	 *
	 * @param string $key The document's site key.
	 */
	public function site_label( string $key ): string {
		if ( $key === $this->site_key() ) {
			return (string) get_bloginfo( 'name' );
		}
		foreach ( $this->sibling_sites() as $site ) {
			if ( $site['key'] === $key ) {
				return $site['label'];
			}
		}

		return '';
	}

	/**
	 * The sibling a Turing document id belongs to (`<site key>:…`), or null for this site's own
	 * or a document of a site out of scope.
	 *
	 * @param string $doc_id The document's id.
	 * @return array{key: string, label: string, url: string}|null
	 */
	public function sibling_of( string $doc_id ): ?array {
		foreach ( $this->sibling_sites() as $site ) {
			if ( str_starts_with( $doc_id, $site['key'] . ':' ) ) {
				return $site;
			}
		}

		return null;
	}

	/**
	 * A site key as ids and filter queries can carry it: lower case letters, digits, dots,
	 * dashes and underscores, anything else turned into a dash.
	 *
	 * @param string $key The key as typed or derived.
	 */
	public static function sanitize_site_key( string $key ): string {
		$key = strtolower( trim( $key ) );
		$key = (string) preg_replace( '/[^a-z0-9._-]+/', '-', $key );

		return trim( $key, '-.' );
	}

	/**
	 * A post's trail as a reader would walk to it (T1365): its type's listing for a custom type
	 * (the archive's name, or the page at the type's slug), its parents' titles, then its own
	 * title last. A search card shows all but the last; the own title is always there, so a
	 * document indexed with no ancestors still carries the field, and one without the field is
	 * one indexed before it existed.
	 *
	 * @param WP_Post $post The post.
	 * @return string[]
	 */
	public static function crumb( WP_Post $post ): array {
		$trail = array();
		if ( ! in_array( $post->post_type, array( 'post', 'page' ), true ) ) {
			$trail[] = self::type_listing( $post->post_type );
		}
		foreach ( array_reverse( get_post_ancestors( $post ) ) as $ancestor ) {
			$trail[] = (string) get_post_field( 'post_title', $ancestor );
		}
		$trail = array_values( array_filter( array_map( 'strval', $trail ), static fn ( string $title ): bool => '' !== $title ) );

		/**
		 * Filters the ancestors' titles a post's search card shows as its crumb, outermost first.
		 *
		 * @param string[] $trail The titles; empty shows no crumb.
		 * @param WP_Post  $post  The post.
		 */
		$trail = (array) apply_filters( 'viglet_turing_crumb', $trail, $post );

		$trail[] = '' !== $post->post_title ? $post->post_title : (string) $post->ID;

		return array_values( array_map( 'strval', $trail ) );
	}

	/**
	 * The title a custom type's listing goes by: its archive's name, else the title of the page
	 * at the type's slug (a theme that lists the type on a page), else empty.
	 *
	 * @param string $post_type The post type.
	 */
	private static function type_listing( string $post_type ): string {
		$type = get_post_type_object( $post_type );
		if ( ! is_object( $type ) ) {
			return '';
		}
		if ( ! empty( $type->has_archive ) ) {
			return (string) ( $type->labels->name ?? '' );
		}
		$slug = is_array( $type->rewrite ) && ! empty( $type->rewrite['slug'] ) ? (string) $type->rewrite['slug'] : $post_type;
		// get_page_by_path() is cached by WordPress, so a reindex asks the database once per type.
		$page = get_page_by_path( $slug );

		return $page instanceof WP_Post ? (string) $page->post_title : '';
	}

	/**
	 * Build document attributes from a WordPress post.
	 * Maps to Turing's standard TurSNFieldName constants.
	 *
	 * @param WP_Post $post The post to describe.
	 */
	private function build_attributes( WP_Post $post ): array {
		$content = $post->post_content;
		// phpcs:ignore WordPress.NamingConventions.PrefixAllGlobals.NonPrefixedHooknameFound -- core's own filter, applied so the index sees the rendered body.
		$content = apply_filters( 'the_content', $content );
		$content = wp_strip_all_tags( strip_shortcodes( self::strip_non_content( (string) $content ) ) );
		$content = preg_replace( '/\s+/', ' ', trim( $content ) );

		$attributes = array(
			'id'                => $this->build_doc_id( $post->ID ),
			'site_key'          => $this->site_key(),
			'title'             => $post->post_title,
			'text'              => $content,
			'abstract'          => wp_trim_words( $content, 55, '...' ),
			'url'               => get_permalink( $post->ID ),
			'type'              => $post->post_type,
			'author'            => get_the_author_meta( 'display_name', (int) $post->post_author ),
			'publication_date'  => get_post_time( 'c', true, $post ),
			'modification_date' => get_post_modified_time( 'c', true, $post ),
			'site'              => get_bloginfo( 'name' ),
			'image'             => $this->get_post_thumbnail_url( $post->ID ),
			// What Search tuning's "sticky posts first" boost matches (D172).
			'sticky'            => 'post' === $post->post_type && is_sticky( $post->ID ) ? 'true' : 'false',
			// The trail a search card shows (T1365): the ancestors' titles, then the post's own.
			'crumb'             => self::crumb( $post ),
		);

		if ( $this->settings['index_categories'] ) {
			$categories = wp_get_post_categories( $post->ID, array( 'fields' => 'names' ) );
			if ( ! empty( $categories ) && ! is_wp_error( $categories ) ) {
				$attributes['categories'] = $categories;
				$attributes['section']    = $categories[0] ?? '';
			}
		}

		if ( $this->settings['index_tags'] ) {
			$tags = wp_get_post_tags( $post->ID, array( 'fields' => 'names' ) );
			if ( ! empty( $tags ) && ! is_wp_error( $tags ) ) {
				$attributes['tags'] = $tags;
			}
		}

		if ( $this->settings['index_comments'] ) {
			$comments = $this->get_post_comments( $post->ID );
			if ( ! empty( $comments ) ) {
				$attributes['comments'] = $comments;
			}
		}

		$custom_fields = $this->get_custom_field_names();
		foreach ( $custom_fields as $field ) {
			$value = get_post_meta( $post->ID, $field, true );
			if ( ! empty( $value ) ) {
				$attributes[ $field ] = $value;
			}
		}

		$attributes = array_merge( $attributes, $this->mapping->values( $post ) );

		/**
		 * Filters the document a post becomes, just before it is sent to Turing.
		 *
		 * @param array   $attributes The document's fields.
		 * @param WP_Post $post       The post.
		 */
		return apply_filters( 'viglet_turing_document', $attributes, $post );
	}

	/**
	 * Remove what a rendered body shows no reader: scripts, styles, forms, inline SVG, and any
	 * element marked hidden (the `hidden` attribute, `aria-hidden="true"`, `screen-reader-text`).
	 *
	 * Blocks render UI around the content (a button's label, an icon's title, a "skip to"
	 * link), and once the tags are stripped that text reads as body copy to the index.
	 *
	 * @param string $html The rendered body.
	 */
	public static function strip_non_content( string $html ): string {
		$html = preg_replace( '@<(script|style|noscript|template|svg|form|button|select)\b[^>]*>.*?</\1>@si', '', $html ) ?? $html;

		if ( '' === trim( $html ) || ! class_exists( 'DOMDocument' ) ) {
			return $html;
		}

		$dom      = new DOMDocument();
		$previous = libxml_use_internal_errors( true );
		$loaded   = $dom->loadHTML( '<?xml encoding="utf-8"?><div id="viglet-turing-root">' . $html . '</div>', LIBXML_HTML_NOIMPLIED | LIBXML_HTML_NODEFDTD );
		libxml_clear_errors();
		libxml_use_internal_errors( $previous );
		if ( ! $loaded ) {
			return $html;
		}

		$xpath  = new DOMXPath( $dom );
		$hidden = $xpath->query( '//*[@hidden or @aria-hidden="true" or contains(concat(" ", normalize-space(@class), " "), " screen-reader-text ")]' );
		if ( false !== $hidden ) {
			foreach ( iterator_to_array( $hidden ) as $node ) {
				$node->parentNode?->removeChild( $node ); // phpcs:ignore WordPress.NamingConventions.ValidVariableName.UsedPropertyNotSnakeCase -- DOM's own property.
			}
		}

		$root = $dom->getElementById( 'viglet-turing-root' );
		if ( null === $root ) {
			return $html;
		}

		$out = '';
		foreach ( $root->childNodes as $child ) { // phpcs:ignore WordPress.NamingConventions.ValidVariableName.UsedPropertyNotSnakeCase -- DOM's own property.
			$out .= $dom->saveHTML( $child );
		}

		return $out;
	}

	/**
	 * The document id: `<site key>:post:<post ID>`, unique across every site sharing the SN site.
	 *
	 * @param int $post_id The post.
	 */
	public function build_doc_id( int $post_id ): string {
		return $this->site_key() . ':post:' . $post_id;
	}

	/**
	 * The id a post was indexed under before the site key, which Index All removes.
	 *
	 * @param int $post_id The post.
	 */
	private function legacy_doc_id( int $post_id ): string {
		if ( is_multisite() ) {
			return get_current_blog_id() . '-' . $post_id;
		}
		return 'wp-' . $post_id;
	}

	/**
	 * Get post thumbnail URL.
	 *
	 * @param int $post_id The post.
	 */
	private function get_post_thumbnail_url( int $post_id ): string {
		$url = get_the_post_thumbnail_url( $post_id, 'large' );
		return is_string( $url ) ? $url : '';
	}

	/**
	 * Get approved comments for a post.
	 *
	 * @param int $post_id The post.
	 */
	private function get_post_comments( int $post_id ): array {
		$comments = get_comments(
			array(
				'post_id' => $post_id,
				'status'  => 'approve',
				'number'  => 100,
			)
		);

		$texts = array();
		foreach ( $comments as $comment ) {
			$text = wp_strip_all_tags( $comment->comment_content );
			if ( ! empty( $text ) ) {
				$texts[] = $text;
			}
		}

		return $texts;
	}

	/**
	 * Get custom field names to index.
	 */
	private function get_custom_field_names(): array {
		$fields = $this->settings['index_custom_fields'] ?? '';
		if ( empty( $fields ) ) {
			return array();
		}

		return array_map( 'trim', explode( ',', $fields ) );
	}

	/**
	 * Get excluded post IDs.
	 */
	private function get_excluded_ids(): array {
		$ids = $this->settings['exclude_ids'] ?? '';
		if ( empty( $ids ) ) {
			return array();
		}

		return array_map( 'intval', array_filter( array_map( 'trim', explode( ',', $ids ) ) ) );
	}
}
