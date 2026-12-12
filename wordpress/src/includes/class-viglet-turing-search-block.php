<?php
/**
 * Viglet Turing Search Block
 *
 * The Turing search block's markup, in pieces (D185): the parent block draws them in its
 * default order, and its inner blocks (search box, filters, results, pages) each draw their
 * own, so a theme can reorder the parts or put its own blocks between them. Every piece
 * reads the one Interactivity store the parent declares.
 *
 * @package Viglet_Turing
 */

if ( ! defined( 'ABSPATH' ) ) {
	exit;
}

/**
 * Renders the pieces of the search block and keeps the id they share.
 */
class Viglet_Turing_Search_Block {

	/** The inner blocks, each with the pieces it draws, in order. */
	public const PARTS = array(
		'box'     => array( 'box', 'aimode', 'correction', 'trending' ),
		'filters' => array( 'applied', 'suggested', 'toggle', 'facets' ),
		'results' => array( 'toolbar', 'answer', 'main' ),
		'pages'   => array( 'pages' ),
	);

	/**
	 * What starts the context key of each parent attribute its inner blocks read: a block
	 * provides one attribute per key (`providesContext` in blocks/search/block.json).
	 */
	public const CONTEXT = 'viglet-turing/search/';

	/**
	 * The id of the block being drawn, shared by its pieces.
	 *
	 * @var string
	 */
	private static string $id = '';

	/**
	 * The id the pieces of the block being drawn share: made by the first piece that asks,
	 * since WordPress draws inner blocks before their parent, and forgotten by done().
	 */
	public static function id(): string {
		if ( '' === self::$id ) {
			self::$id = wp_unique_id( 'viglet-turing-search-' );
		}

		return self::$id;
	}

	/**
	 * The parent block is drawn: the next block makes its own id.
	 */
	public static function done(): void {
		self::$id = '';
	}

	/**
	 * The block's fixed filters (D306), as `field:value` filter queries: the `filters`
	 * attribute with anything that is not one dropped. Every search the block makes stays
	 * inside them, and a visitor never sees them as a filter to remove.
	 *
	 * @param mixed $filters The attribute as stored.
	 * @return array<int, string>
	 */
	public static function fixed_filters( $filters ): array {
		$fixed = array();
		foreach ( is_array( $filters ) ? $filters : array() as $filter ) {
			$filter = trim( sanitize_text_field( (string) $filter ) );
			if ( preg_match( '/^\w+:\S.*$/', $filter ) && ! in_array( $filter, $fixed, true ) ) {
				$fixed[] = $filter;
			}
		}

		return $fixed;
	}

	/**
	 * The scope the block searches inside (D306): its own fixed filters, then the scope a
	 * box-only block carried here in the URL (`scope[]`), never as a plain `fq[]`, so it shows
	 * as the context rather than as a filter to remove.
	 *
	 * @param array $attributes The search block's attributes.
	 * @return array<int, string>
	 */
	public static function scope( array $attributes ): array {
		// phpcs:ignore WordPress.Security.NonceVerification.Recommended -- a read-only search.
		$carried = isset( $_GET['scope'] ) ? array_map( 'sanitize_text_field', (array) wp_unslash( $_GET['scope'] ) ) : array();

		return self::fixed_filters( array_merge( (array) ( $attributes['filters'] ?? array() ), $carried ) );
	}

	/**
	 * The facets the block puts first, in this order (Turing T1443): field names, each once.
	 * The others follow in Turing's order.
	 *
	 * @param array $attributes The search block's attributes.
	 * @return array<int, string>
	 */
	public static function facet_order( array $attributes ): array {
		$names = array_map(
			static fn ( $name ) => (string) preg_replace( '/[^A-Za-z0-9_]/', '', (string) $name ),
			(array) ( $attributes['facetOrder'] ?? array() )
		);

		return array_values( array_unique( array_filter( $names, static fn ( $name ) => '' !== $name ) ) );
	}

	/**
	 * The facets to show, put in the block's order and, when it asks, without one that has a
	 * single value and nothing chosen in it (Turing T1443). The order is stable: a facet the
	 * order does not name keeps its place among the rest. search-block.js's facets() does the
	 * same.
	 *
	 * @param array<int, array>  $facets The facets, each with `name`, `items` and `selectedCount`.
	 * @param array<int, string> $order  facet_order().
	 * @param bool               $single Whether a facet with a single value shows.
	 * @return array<int, array>
	 */
	public static function arrange_facets( array $facets, array $order, bool $single ): array {
		if ( ! $single ) {
			$facets = array_values(
				array_filter(
					$facets,
					static fn ( array $facet ) => count( (array) ( $facet['items'] ?? array() ) ) > 1 || (int) ( $facet['selectedCount'] ?? 0 ) > 0
				)
			);
		}
		$rank = array_flip( $order );
		$at   = array_flip( array_keys( $facets ) );
		uksort(
			$facets,
			static function ( $a, $b ) use ( $facets, $rank, $at ) {
				$ra = $rank[ $facets[ $a ]['name'] ?? '' ] ?? PHP_INT_MAX;
				$rb = $rank[ $facets[ $b ]['name'] ?? '' ] ?? PHP_INT_MAX;
				return 0 !== ( $ra <=> $rb ) ? $ra <=> $rb : $at[ $a ] <=> $at[ $b ];
			}
		);

		return array_values( $facets );
	}

	/**
	 * The scope as a reader names it: a post type by its own name, a facet value as it is.
	 *
	 * @param array<int, string> $scope scope().
	 */
	public static function scope_label( array $scope ): string {
		$names = array();
		foreach ( $scope as $filter ) {
			[ $field, $value ] = explode( ':', $filter, 2 );
			$type              = 'type' === $field ? get_post_type_object( $value ) : null;
			$names[]           = $type ? (string) $type->labels->name : $value;
		}

		return implode( ', ', $names );
	}

	/**
	 * Where "Search the whole site" leads from a scoped block (D306): the site's search page,
	 * with no scope; '' when that is this very page and the scope is the block's own, since
	 * the link would land on the same scoped search.
	 *
	 * @param array $attributes The search block's attributes.
	 */
	public static function whole_site_url( array $attributes ): string {
		$target = ( new Viglet_Turing_Native_Search() )->search_page();
		$here   = untrailingslashit( (string) get_permalink() ) === untrailingslashit( $target['searchPage'] );
		if ( $here && array() !== self::fixed_filters( $attributes['filters'] ?? array() ) ) {
			return '';
		}

		return remove_query_arg( 'scope', $target['searchPage'] );
	}

	/**
	 * The popular-search chips in a block's drawn parts, pointed at the page its searches go
	 * to: a box without results of its own sends its query to the search page (D208), and its
	 * chips, drawn before the block knew that, linked to the page they sat on.
	 *
	 * @param string $html       The block's inner blocks, drawn.
	 * @param string $page       The search page.
	 * @param string $query_arg  The parameter it reads the query from.
	 * @return string The same HTML, with each chip's link on that page.
	 */
	public static function chips_to( string $html, string $page, string $query_arg ): string {
		$tags = new WP_HTML_Tag_Processor( $html );
		while ( $tags->next_tag(
			array(
				'tag_name'   => 'A',
				'class_name' => 'viglet-turing-search__chip',
			)
		) ) {
			$args = wp_parse_args( (string) wp_parse_url( (string) $tags->get_attribute( 'href' ), PHP_URL_QUERY ) );
			if ( ! isset( $args['q'] ) ) {
				continue;
			}
			$tags->set_attribute( 'href', add_query_arg( $query_arg, rawurlencode( (string) $args['q'] ), $page ) );
		}

		return $tags->get_updated_html();
	}

	/**
	 * The search form in a block's drawn parts, submitting to the page its searches go to
	 * without JavaScript too (T1387): the script sends a box without results of its own to the
	 * search page with the block's scope (D208, D306), and with the script off or still
	 * loading, Enter used to send `?q=` to the page the box sat on, which shows no results and
	 * drops the scope. The form now names that page, reads its query parameter, and carries
	 * the scope and the page's own query arguments as hidden fields, so both land on one URL.
	 *
	 * @param string   $html      The block's inner blocks, drawn.
	 * @param string   $page      The search page.
	 * @param string   $query_arg The parameter it reads the query from.
	 * @param string[] $scope     The block's fixed filters.
	 * @return string The same HTML, with the form pointed at that page.
	 */
	public static function form_to( string $html, string $page, string $query_arg, array $scope ): string {
		$tags = new WP_HTML_Tag_Processor( $html );
		if ( ! $tags->next_tag(
			array(
				'tag_name'   => 'FORM',
				'class_name' => 'viglet-turing-search__form',
			)
		) ) {
			return $html;
		}
		// A GET form drops its action's query string: the page's own arguments travel as fields.
		$tags->set_attribute( 'action', (string) strtok( $page, '?' ) );
		$tags->set_attribute( 'method', 'get' );
		while ( $tags->next_tag( array( 'tag_name' => 'INPUT' ) ) ) {
			if ( 'q' === $tags->get_attribute( 'name' ) ) {
				$tags->set_attribute( 'name', $query_arg );
				break;
			}
		}

		$fields  = self::hidden_fields( $page, $query_arg, $scope );
		$updated = $tags->get_updated_html();
		if ( '' === $fields ) {
			return $updated;
		}
		return (string) preg_replace( '/<form\b[^>]*\bviglet-turing-search__form\b[^>]*>/', '$0' . str_replace( array( '\\', '$' ), array( '\\\\', '\\$' ), $fields ), $updated, 1 );
	}

	/**
	 * The hidden fields a search form sent to `$page` carries without JavaScript (T1387): the
	 * page's own query arguments, which a GET form would drop from its action (a plain
	 * permalink's `?page_id=`), then one `scope[]` per fixed filter, as the script sends them.
	 *
	 * @param string   $page      The search page.
	 * @param string   $query_arg The parameter it reads the query from, which the field carries.
	 * @param string[] $scope     The block's fixed filters.
	 */
	public static function hidden_fields( string $page, string $query_arg, array $scope ): string {
		$fields = '';
		foreach ( wp_parse_args( (string) wp_parse_url( $page, PHP_URL_QUERY ) ) as $name => $value ) {
			if ( is_scalar( $value ) && $name !== $query_arg ) {
				$fields .= sprintf( '<input type="hidden" name="%s" value="%s" />', esc_attr( (string) $name ), esc_attr( (string) $value ) );
			}
		}
		foreach ( $scope as $filter ) {
			$fields .= sprintf( '<input type="hidden" name="scope[]" value="%s" />', esc_attr( (string) $filter ) );
		}
		return $fields;
	}

	/**
	 * The query the block starts with: the one the page was opened with (?q=, or WordPress's
	 * ?s=), or what a theme gives through `viglet_turing_search_initial_query` (T1368), such
	 * as the words of a 404's failed address.
	 *
	 * @param array $attributes The block's attributes.
	 */
	public static function query( array $attributes = array() ): string {
		/**
		 * Filters the query the search block starts with, drawn on the server and kept by the
		 * script while the address bar holds no query of its own.
		 *
		 * @param string $query      The address bar's query (`q`, else `s`), or empty.
		 * @param array  $attributes The block's attributes.
		 */
		return sanitize_text_field( (string) apply_filters( 'viglet_turing_search_initial_query', self::address_query(), $attributes ) );
	}

	/**
	 * Where the block's own search comes from (T1388): a short tag, such as `404` on a 404 page
	 * that searches what its broken address said, sent with the search the site starts so
	 * Turing's search insights read it apart from the searches visitors type. The block's
	 * `origin` attribute, or what a theme gives through `viglet_turing_search_origin`; empty
	 * for a block whose query is the address bar's, which a visitor typed.
	 *
	 * @param array $attributes The block's attributes.
	 * @return string Letters, digits, `-` and `_`, lower case, at most 64; or empty.
	 */
	public static function origin( array $attributes = array() ): string {
		/**
		 * Filters the origin the search block's own search is sent with (T1388).
		 *
		 * @param string $origin     The block's `origin` attribute, or empty.
		 * @param array  $attributes The block's attributes.
		 */
		$origin = (string) apply_filters( 'viglet_turing_search_origin', (string) ( $attributes['origin'] ?? '' ), $attributes );
		return substr( sanitize_key( $origin ), 0, 64 );
	}

	/**
	 * The query the page was opened with (?q=, or WordPress's ?s=), unfiltered.
	 */
	public static function address_query(): string {
		// phpcs:ignore WordPress.Security.NonceVerification.Recommended -- a public, read-only page parameter.
		return sanitize_text_field( wp_unslash( $_GET['q'] ?? ( $_GET['s'] ?? '' ) ) );
	}

	/**
	 * The post the visitor came from (`?from=`), which the Site assistant's launcher puts in its
	 * link to AI mode (Turing T1460); 0 for none.
	 */
	public static function from_post(): int {
		// phpcs:ignore WordPress.Security.NonceVerification.Recommended -- a public, read-only page parameter.
		return absint( wp_unslash( $_GET['from'] ?? 0 ) );
	}

	/** Turing T1472: how many conversations AI mode's history keeps by default. */
	public const AI_HISTORY_MAX = 30;

	/**
	 * AI mode's history (Turing T1472): on when the block has both AI mode and **Keep a
	 * history**, and at most this many conversations, kept in the visitor's browser only. The
	 * `viglet_turing_ai_history` filter has the last word, since a site's privacy text has to
	 * describe what the browser keeps.
	 *
	 * @param array $attributes The search block's attributes.
	 * @return array{enabled: bool, max: int}
	 */
	public static function ai_history( array $attributes ): array {
		$history  = array(
			'enabled' => ! empty( $attributes['aiMode'] ) && ! empty( $attributes['aiHistory'] ),
			'max'     => self::AI_HISTORY_MAX,
		);
		$filtered = apply_filters( 'viglet_turing_ai_history', $history, $attributes );
		if ( is_array( $filtered ) ) {
			// A history needs AI mode; the filter can turn it on or off on a block that has it.
			$history['enabled'] = ! empty( $attributes['aiMode'] ) && ! empty( $filtered['enabled'] );
			$history['max']     = max( 1, min( 200, (int) ( $filtered['max'] ?? $history['max'] ) ) );
		}

		return $history;
	}

	/**
	 * The orders Turing offers, by value.
	 *
	 * @return array<string, string>
	 */
	public static function sorts(): array {
		return array(
			'relevance' => __( 'Relevance', 'viglet-turing-search' ),
			'newest'    => __( 'Newest', 'viglet-turing-search' ),
			'oldest'    => __( 'Oldest', 'viglet-turing-search' ),
		);
	}

	/**
	 * The order the URL's `sort` picks (search-block.js reads the rest of the URL).
	 */
	public static function sort(): string {
		// phpcs:ignore WordPress.Security.NonceVerification.Recommended -- read-only, as above.
		$sort = sanitize_key( wp_unslash( $_GET['sort'] ?? '' ) );

		return isset( self::sorts()[ $sort ] ) ? $sort : 'relevance';
	}

	/**
	 * The field a WooCommerce product's price is indexed under, and the name a filter on it
	 * shows (D199): what a price a sentence names ("under R$400") filters, read in code. Null
	 * when no mapping sends the shop's price.
	 *
	 * @return array{field: string, label: string}|null
	 */
	public static function price_field(): ?array {
		foreach ( ( new Viglet_Turing_Mapping( viglet_turing_get_settings() ) )->all() as $type_mapping ) {
			foreach ( $type_mapping['fields'] as $field ) {
				if ( 'woo:price' === $field['source'] ) {
					return array(
						'field' => $field['field'],
						'label' => '' !== $field['facet_label'] ? $field['facet_label'] : __( 'Price', 'viglet-turing-search' ),
					);
				}
			}
		}

		return null;
	}

	/**
	 * The submit button's text (T1374): the block's own `buttonText`, else "Search" as a verb,
	 * its own msgid in the "submit button" context, so pt_BR reads "Buscar" on the button while
	 * the column and the panel keep the noun "Busca".
	 *
	 * @param array $attributes The search block's attributes.
	 */
	public static function button_text( array $attributes ): string {
		$own = trim( (string) ( $attributes['buttonText'] ?? '' ) );

		return '' !== $own ? $own : _x( 'Search', 'submit button', 'viglet-turing-search' );
	}

	/**
	 * The parent's attributes as an inner block sees them through its context.
	 *
	 * @param array $context The inner block's context.
	 * @return array
	 */
	public static function attributes_from( array $context ): array {
		$attributes = array();
		foreach ( $context as $key => $value ) {
			if ( str_starts_with( (string) $key, self::CONTEXT ) ) {
				$attributes[ substr( (string) $key, strlen( self::CONTEXT ) ) ] = $value;
			}
		}

		return $attributes;
	}

	/**
	 * Draw some pieces, in order. Each piece escapes its own output where it prints it, so
	 * nothing here echoes markup it holds in a variable.
	 *
	 * @param string[] $pieces     Piece names: files in blocks/search/parts/.
	 * @param array    $attributes The parent block's attributes.
	 */
	public static function render( array $pieces, array $attributes ): void {
		foreach ( $pieces as $piece ) {
			self::piece( $piece, $attributes );
		}
	}

	/**
	 * Draw one piece.
	 *
	 * @param string $piece      A file in blocks/search/parts/, without `.php`.
	 * @param array  $attributes The parent block's attributes.
	 */
	private static function piece( string $piece, array $attributes ): void {
		$file = VIGLET_TURING_DIR . 'blocks/search/parts/' . sanitize_key( $piece ) . '.php';
		if ( ! file_exists( $file ) ) {
			return;
		}
		$viglet_turing_id   = self::id();
		$viglet_turing_show = static fn ( string $part ): bool => (bool) ( $attributes[ $part ] ?? true );

		include $file;
	}
}
