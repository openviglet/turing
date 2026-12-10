<?php
/**
 * The search block in pieces (D185): the id its parts share, and the block's attributes as
 * its inner blocks read them.
 *
 * @package Viglet_Turing
 */

namespace Viglet\Turing\Tests;

use Brain\Monkey\Functions;
use Viglet_Turing_Search_Block;

final class SearchBlockTest extends PluginTestCase {

	protected function setUp(): void {
		parent::setUp();
		$count = 0;
		Functions\when( 'wp_unique_id' )->alias(
			function ( $prefix ) use ( &$count ) {
				return $prefix . ( ++$count );
			}
		);
	}

	public function test_the_parts_of_one_block_share_an_id_and_the_next_block_gets_its_own(): void {
		$first = Viglet_Turing_Search_Block::id();
		// Inner blocks are drawn before their parent: both ask, both get the same.
		$this->assertSame( $first, Viglet_Turing_Search_Block::id() );

		Viglet_Turing_Search_Block::done();
		$this->assertNotSame( $first, Viglet_Turing_Search_Block::id() );
		Viglet_Turing_Search_Block::done();
	}

	public function test_an_inner_block_reads_the_blocks_attributes_from_its_context(): void {
		$this->assertSame(
			array(
				'showSort'    => false,
				'placeholder' => 'Find a course',
			),
			Viglet_Turing_Search_Block::attributes_from(
				array(
					'viglet-turing/search/showSort'    => false,
					'viglet-turing/search/placeholder' => 'Find a course',
					'postId'                           => 12,
				)
			)
		);
	}

	/**
	 * T1375: AI mode draws its tabs and conversation only for a block that asks for it, hidden
	 * until the script hears that chat is on, with its follow-up box labelled.
	 */
	public function test_ai_mode_is_drawn_only_when_the_block_asks_for_it(): void {
		Functions\stubEscapeFunctions();
		Functions\stubTranslationFunctions();
		Functions\stubs( array( 'wp_unique_id' => 'viglet-turing-search-1' ) );

		ob_start();
		Viglet_Turing_Search_Block::render( array( 'aimode' ), array() );
		$this->assertSame( '', trim( (string) ob_get_clean() ) );

		ob_start();
		Viglet_Turing_Search_Block::render( array( 'aimode' ), array( 'aiMode' => true ) );
		$html = (string) ob_get_clean();
		Viglet_Turing_Search_Block::done();

		$this->assertStringContainsString( 'role="tablist"', $html );
		$this->assertMatchesRegularExpression( '/class="viglet-turing-search__modes"[^>]*hidden data-wp-bind--hidden="!state.aiAvailable"/', $html );
		$this->assertStringContainsString( 'data-wp-on--click="actions.showAi"', $html );
		$this->assertStringContainsString( 'data-wp-each--turn="state.aiTurns"', $html );
		$this->assertMatchesRegularExpression( '/<label for="([^"]+)-ai-question">.*?<\/label>\s*<input\s+type="text"\s+id="\1-ai-question"/s', $html );
		// Turing T1460: before any question, a question, not a follow-up, and no AI notice over
		// an empty thread; the first questions wait for the script, which knows whether any exist.
		$this->assertMatchesRegularExpression( '/<span hidden data-wp-bind--hidden="!state.aiAsked">Ask a follow-up<\/span>\s*<span data-wp-bind--hidden="state.aiAsked">Ask a question<\/span>/', $html );
		$this->assertMatchesRegularExpression( '/class="viglet-turing-search__ai-generated" hidden data-wp-bind--hidden="!state.aiAsked"/', $html );
		$this->assertMatchesRegularExpression( '/class="[^"]*viglet-turing-search__ai-starters"[^>]*hidden data-wp-bind--hidden="!state.aiStarting"/', $html );
		$this->assertStringContainsString( 'data-wp-on--click="actions.aiStart"', $html );
	}

	/**
	 * T1375: a block built from its parts draws AI mode in its box part, which reads the
	 * parent's aiMode through its context.
	 */
	public function test_ai_mode_reaches_the_box_part_of_a_block_built_from_parts(): void {
		$this->assertContains( 'aimode', Viglet_Turing_Search_Block::PARTS['box'] );

		$parent = json_decode( (string) file_get_contents( VIGLET_TURING_DIR . 'blocks/search/block.json' ), true );
		$box    = json_decode( (string) file_get_contents( VIGLET_TURING_DIR . 'blocks/search-parts/box/block.json' ), true );
		$this->assertSame( 'aiMode', $parent['providesContext'][ Viglet_Turing_Search_Block::CONTEXT . 'aiMode' ] );
		$this->assertContains( Viglet_Turing_Search_Block::CONTEXT . 'aiMode', $box['usesContext'] );
		$this->assertSame(
			array( 'aiMode' => true ),
			Viglet_Turing_Search_Block::attributes_from( array( Viglet_Turing_Search_Block::CONTEXT . 'aiMode' => true ) )
		);
	}

	/**
	 * T1374: the submit button says the verb, its own msgid apart from the noun "Search", and a
	 * block's own text replaces it; a blank one keeps the verb.
	 */
	public function test_the_submit_button_says_the_verb_or_the_blocks_own_words(): void {
		$asked = array();
		Functions\when( '_x' )->alias(
			static function ( $text, $context ) use ( &$asked ) {
				$asked[] = array( $text, $context );
				return 'Buscar';
			}
		);

		$this->assertSame( 'Buscar', Viglet_Turing_Search_Block::button_text( array() ) );
		$this->assertSame( 'Buscar', Viglet_Turing_Search_Block::button_text( array( 'buttonText' => '  ' ) ) );
		$this->assertSame( array( 'Search', 'submit button' ), $asked[0] );
		$this->assertSame( 'Pesquisar', Viglet_Turing_Search_Block::button_text( array( 'buttonText' => ' Pesquisar ' ) ) );
	}

	/**
	 * T1368: the block starts from the address bar's query, unless a theme gives another
	 * through viglet_turing_search_initial_query, such as a 404's words.
	 */
	public function test_a_theme_can_give_the_query_the_block_starts_with(): void {
		Functions\stubs( array( 'wp_unslash' => static fn ( $value ) => $value ) );
		$_GET = array( 's' => 'workshop' );
		$this->assertSame( 'workshop', Viglet_Turing_Search_Block::query() );
		$this->assertSame( 'workshop', Viglet_Turing_Search_Block::address_query() );

		$_GET  = array();
		$given = array();
		Functions\when( 'apply_filters' )->alias(
			static function ( $hook, $value, ...$args ) use ( &$given ) {
				if ( 'viglet_turing_search_initial_query' !== $hook ) {
					return $value;
				}
				$given = array( $value, $args[0] );
				return '<b>abertas inscricoes pos</b>';
			}
		);
		$this->assertSame( 'abertas inscricoes pos', Viglet_Turing_Search_Block::query( array( 'perPage' => 5 ) ), 'cleaned like the address bar\'s' );
		$this->assertSame( array( '', array( 'perPage' => 5 ) ), $given );
		$this->assertSame( '', Viglet_Turing_Search_Block::address_query(), 'the address bar holds none' );
	}

	/**
	 * T1387: a box sending its searches to the search page carries, without JavaScript, the
	 * page's own query arguments (a GET form drops them from its action) and the scope.
	 */
	public function test_a_box_sent_elsewhere_carries_the_pages_arguments_and_the_scope_as_fields(): void {
		Functions\stubEscapeFunctions();
		Functions\when( 'wp_parse_url' )->alias( 'parse_url' );
		Functions\when( 'wp_parse_args' )->alias(
			static function ( $query ) {
				parse_str( (string) $query, $args );
				return $args;
			}
		);

		$this->assertSame(
			'<input type="hidden" name="page_id" value="7" /><input type="hidden" name="scope[]" value="type:evento" />',
			Viglet_Turing_Search_Block::hidden_fields( 'https://example.org/?page_id=7&q=old', 'q', array( 'type:evento' ) )
		);
		$this->assertSame( '', Viglet_Turing_Search_Block::hidden_fields( 'https://example.org/busca/', 's', array() ) );
	}

	/**
	 * T1388: the block's own search says where it came from, from its attribute or a theme's
	 * filter, as a short slug Turing stores.
	 */
	public function test_the_origin_comes_from_the_attribute_or_a_themes_filter(): void {
		Functions\when( 'sanitize_key' )->alias(
			static fn ( $key ) => preg_replace( '/[^a-z0-9_\-]/', '', strtolower( (string) $key ) )
		);
		$this->assertSame( '404', Viglet_Turing_Search_Block::origin( array( 'origin' => '404' ) ) );
		$this->assertSame( '', Viglet_Turing_Search_Block::origin() );

		Functions\when( 'apply_filters' )->alias(
			static fn ( $hook, $value ) => 'viglet_turing_search_origin' === $hook ? 'Not Found Page!' : $value
		);
		$this->assertSame( 'notfoundpage', Viglet_Turing_Search_Block::origin() );
		Functions\when( 'apply_filters' )->alias(
			static fn ( $hook, $value ) => 'viglet_turing_search_origin' === $hook ? str_repeat( 'a', 80 ) : $value
		);
		$this->assertSame( 64, strlen( Viglet_Turing_Search_Block::origin() ) );
	}

	/** The block's fixed filters keep only `field:value` queries, once each (D306). */
	public function test_fixed_filters_keep_only_field_value_queries(): void {
		$this->assertSame(
			array( 'type:page', 'editora:ensino e cultura' ),
			Viglet_Turing_Search_Block::fixed_filters( array( ' type:page ', 'no-colon', ':value', 'type:', 'type:page', 'editora:ensino e cultura' ) )
		);
		$this->assertSame( array(), Viglet_Turing_Search_Block::fixed_filters( 'type:page' ) );
	}

	/**
	 * The scope is the block's own filters and what a box-only block carried in `scope[]`, and
	 * reads as the post type's name or the value (D306).
	 */
	public function test_the_scope_joins_the_carried_one_and_reads_as_names(): void {
		Functions\when( 'wp_unslash' )->returnArg();
		Functions\when( 'get_post_type_object' )->alias(
			static fn ( $type ) => 'page' === $type ? (object) array( 'labels' => (object) array( 'name' => 'Pages' ) ) : null
		);
		$_GET = array( 'scope' => array( 'editora:ensino', 'bad' ) );

		$scope = Viglet_Turing_Search_Block::scope( array( 'filters' => array( 'type:page' ) ) );

		$this->assertSame( array( 'type:page', 'editora:ensino' ), $scope );
		$this->assertSame( 'Pages, ensino', Viglet_Turing_Search_Block::scope_label( $scope ) );
		$_GET = array();
	}

	public function test_every_part_draws_pieces_that_exist(): void {
		foreach ( Viglet_Turing_Search_Block::PARTS as $part => $pieces ) {
			foreach ( $pieces as $piece ) {
				$this->assertFileExists( dirname( __DIR__ ) . "/src/blocks/search/parts/$piece.php", $part );
			}
		}
	}
}
