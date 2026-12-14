<?php
/**
 * Turing answers WordPress's own search query; the theme renders it.
 *
 * @package Viglet_Turing
 */

namespace Viglet\Turing\Tests;

use Brain\Monkey\Filters;
use Brain\Monkey\Functions;
use Viglet_Turing_Native_Search;
use WP_Error;
use WP_Post;

final class NativeSearchTest extends PluginTestCase {

	/** The document ids Turing answers with. */
	private array $held = array();

	protected function setUp(): void {
		parent::setUp();

		// Page reads check and set the "Turing is down" mark (D328); none is set here.
		Functions\stubs(
			array(
				'get_transient' => false,
				'set_transient' => true,
			)
		);
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) {
				$this->requests[] = array( $url, $args );
				return array(
					'response' => array( 'code' => $this->status ),
					'body'     => json_encode(
						array(
							'queryContext' => array( 'count' => 42 ),
							'results'      => array(
								'document' => array_map(
									static fn ( $id ) => array(
										'fields' => array(
											'id'  => $id,
											'url' => 'https://example.org/' . $id,
										),
									),
									$this->held
								),
							),
						)
					),
				);
			}
		);
	}

	private function search(): Viglet_Turing_Native_Search {
		return new Viglet_Turing_Native_Search( $this->settings( array( 'site_key' => 'site-a' ) ) );
	}

	public function test_the_answer_is_this_sites_post_ids_in_turings_order_with_the_total(): void {
		$this->held = array( 'site-a:post:7', 'site-a:post:3', 'wp-9', 'site-a:post:x' );

		$found = $this->search()->search( 'workshop', 2, 10 );

		$this->assertSame(
			array(
				'ids'    => array( 7, 3 ),
				'remote' => array(),
				'order'  => array( 7, 3 ),
				'total'  => 42,
			),
			$found
		);
		$this->assertStringContainsString( 'fq%5B%5D=site_key%3Asite-a', $this->requests[0][0] );
		$this->assertStringContainsString( 'p=2', $this->requests[0][0] );
		// One site: one value, no operator, and the key goes with it as before.
		$this->assertStringNotContainsString( 'fqi.op', $this->requests[0][0] );
		$this->assertSame( 'secret', $this->requests[0][1]['headers']['Key'] );
	}

	/**
	 * A site that also searches a sibling (D303) asks Turing for both keys as alternatives,
	 * without the key a partition (D190) would confine to its own documents, and answers the
	 * theme with the sibling's documents in Turing's order, never another site's.
	 */
	public function test_the_theme_search_reads_the_siblings_as_alternatives_without_the_key(): void {
		$this->held = array( 'site-b:post:4', 'site-a:post:7', 'site-c:post:1' );

		$found = ( new Viglet_Turing_Native_Search(
			$this->settings(
				array(
					'site_key'         => 'site-a',
					'search_site_keys' => array(
						array(
							'key'   => 'site-b',
							'label' => 'Site B',
							'url'   => 'https://b.example.org',
						),
					),
				)
			)
		) )->search( 'workshop', 1, 10 );

		$url = $this->requests[0][0];
		$this->assertStringContainsString( 'fq%5B%5D=site_key%3Asite-a', $url );
		$this->assertStringContainsString( 'fq%5B%5D=site_key%3Asite-b', $url );
		$this->assertStringContainsString( 'fqi.op=OR', $url );
		$this->assertArrayNotHasKey( 'Key', $this->requests[0][1]['headers'] );
		$this->assertSame( array( 7 ), $found['ids'] );
		$this->assertSame( array( 'r0', 7 ), $found['order'] );
		$this->assertSame( 'Site B', $found['remote']['r0']['site'] );
		$this->assertCount( 1, $found['remote'], 'site-c is out of scope' );
	}

	public function test_an_unreachable_turing_answers_null_so_wordpress_searches_instead(): void {
		Functions\when( 'wp_remote_request' )->justReturn( new WP_Error( 'http_request_failed', 'refused' ) );

		$this->assertNull( $this->search()->search( 'workshop', 1, 10 ) );
	}

	public function test_a_refined_search_page_is_noindex_and_the_plain_one_is_not(): void {
		Functions\when( 'is_singular' )->justReturn( true );
		Functions\when( 'get_queried_object' )->justReturn( null );
		Functions\when( 'has_block' )->justReturn( true );

		$_GET = array( 'q' => 'workshop' );
		$this->assertSame( array(), Viglet_Turing_Native_Search::robots( array() ) );

		foreach ( array(
			'fq'       => array( 'seats:40' ),
			'pg'       => '2',
			'sort'     => 'newest',
			// A research's own address (Turing T1404) is one of endless questions too.
			'research' => 'o que a fundação já fez em saúde pública?',
		) as $key => $value ) {
			$_GET = array(
				'q'  => 'workshop',
				$key => $value,
			);
			$this->assertSame(
				array(
					'noindex' => true,
					'follow'  => true,
				),
				Viglet_Turing_Native_Search::robots( array() ),
				$key
			);
		}

		// A refined URL on a page without the block is not this plugin's to judge.
		Functions\when( 'has_block' )->justReturn( false );
		$this->assertSame( array(), Viglet_Turing_Native_Search::robots( array() ) );
		$_GET = array();
	}

	/**
	 * T1375: the search page says whether its search block has AI mode on, nested in other
	 * blocks or not, so the Site assistant offers to continue there only when it does.
	 */
	public function test_the_search_page_says_whether_its_block_has_ai_mode(): void {
		Functions\when( 'get_permalink' )->alias( static fn ( $id ) => "https://example.org/?page_id=$id" );
		Functions\when( 'get_post_status' )->justReturn( 'publish' );
		Functions\when( 'get_post_field' )->justReturn( '<!-- the page -->' );
		$parsed = array(
			array(
				'blockName'   => 'core/group',
				'attrs'       => array(),
				'innerBlocks' => array(
					array(
						'blockName'   => 'viglet-turing/search',
						'attrs'       => array( 'aiMode' => true ),
						'innerBlocks' => array(),
					),
				),
			),
		);
		Functions\when( 'parse_blocks' )->justReturn( $parsed );
		$search = new Viglet_Turing_Native_Search( $this->settings( array( 'search_page' => 12 ) ) );
		$this->assertTrue( $search->search_page()['aiMode'] );

		$this->assertFalse( $search->search_page()['research'] );

		$parsed[0]['innerBlocks'][0]['attrs'] = array();
		Functions\when( 'parse_blocks' )->justReturn( $parsed );
		$this->assertFalse( $search->search_page()['aiMode'] );

		// Turing T1404b: a block showing an answer opens a research there.
		$parsed[0]['innerBlocks'][0]['attrs'] = array( 'showAnswer' => true );
		Functions\when( 'parse_blocks' )->justReturn( $parsed );
		$this->assertTrue( $search->search_page()['research'] );
	}

	public function test_the_overlay_sends_enter_to_the_chosen_page_then_the_block_page_then_wordpress_search(): void {
		Functions\when( 'get_post_field' )->justReturn( '' );
		Functions\when( 'parse_blocks' )->justReturn( array() );
		Functions\when( 'get_permalink' )->alias( static fn ( $id ) => "https://example.org/?page_id=$id" );
		Functions\when( 'home_url' )->justReturn( 'https://example.org/' );
		Functions\when( 'get_post_status' )->justReturn( 'publish' );
		Functions\when( 'get_posts' )->justReturn( array( 7 ) );

		$chosen = new Viglet_Turing_Native_Search( $this->settings( array( 'search_page' => 12 ) ) );
		$this->assertSame(
			array(
				'searchPage' => 'https://example.org/?page_id=12',
				'queryParam' => 'q',
				'aiMode'     => false,
				'research'   => false,
			),
			$chosen->search_page()
		);

		$found = new Viglet_Turing_Native_Search( $this->settings( array( 'search_page' => 0 ) ) );
		$this->assertSame( 'https://example.org/?page_id=7', $found->search_page()['searchPage'] );

		Functions\when( 'get_posts' )->justReturn( array() );
		$this->assertSame(
			array(
				'searchPage' => 'https://example.org/',
				'queryParam' => 's',
				'aiMode'     => false,
				'research'   => false,
			),
			$found->search_page()
		);
	}

	/**
	 * An index-only site sends its searches to the results page another site shows (D304):
	 * the first branch of search_page(), so the overlay, the box-only block and the forms move
	 * together, and a theme's `?s=` page on the other site keeps its own parameter.
	 */
	public function test_a_results_page_on_another_site_is_where_every_search_goes(): void {
		Functions\when( 'esc_url_raw' )->returnArg();
		Functions\expect( 'get_posts' )->never();

		$remote = new Viglet_Turing_Native_Search( $this->settings( array( 'search_url' => 'https://www.example.org/busca/' ) ) );
		$this->assertSame(
			array(
				'searchPage' => 'https://www.example.org/busca/',
				'queryParam' => 'q',
				'aiMode'     => false,
				'research'   => false,
			),
			$remote->search_page()
		);

		$theme = new Viglet_Turing_Native_Search( $this->settings( array( 'search_url' => 'https://www.example.org/?s=' ) ) );
		$this->assertSame( 's', $theme->search_page()['queryParam'] );
	}

	/**
	 * A form sent to the results page on another site carries this site's key as `from`
	 * (Turing T1410), which that page ranks first; a form that stays here is left alone.
	 */
	public function test_a_form_sent_to_another_site_says_which_site_it_came_from(): void {
		Functions\when( 'esc_url_raw' )->returnArg();
		Functions\when( 'esc_attr' )->returnArg();
		$form = '<form role="search" action="/"><input name="q" /></form>';

		$remote = new Viglet_Turing_Native_Search(
			$this->settings(
				array(
					'search_url' => 'https://www.example.org/busca/',
					'site_key'   => 'projetos',
				)
			)
		);
		$this->assertSame(
			'<form role="search" action="/"><input type="hidden" name="from" value="projetos" /><input name="q" /></form>',
			$remote->with_origin( $form )
		);

		$here = new Viglet_Turing_Native_Search( $this->settings( array( 'site_key' => 'projetos' ) ) );
		$this->assertSame( $form, $here->with_origin( $form ) );
	}

	/** Only an absolute https page on another site is kept (D304). */
	public function test_a_results_page_url_must_be_https_and_not_this_site(): void {
		Functions\when( 'esc_url_raw' )->returnArg();

		$this->assertSame( 'https://www.example.org/busca/', Viglet_Turing_Native_Search::sanitize_search_url( ' https://www.example.org/busca/ ' ) );
		$this->assertSame( '', Viglet_Turing_Native_Search::sanitize_search_url( 'http://www.example.org/busca/' ), 'not https' );
		$this->assertSame( '', Viglet_Turing_Native_Search::sanitize_search_url( '/busca/' ), 'not absolute' );
		$this->assertSame( '', Viglet_Turing_Native_Search::sanitize_search_url( 'https://site.example.org/?s=' ), 'this site' );
		$this->assertSame( '', Viglet_Turing_Native_Search::sanitize_search_url( '' ) );

		// A local stack served over http may point at another http site of the same stack.
		Functions\when( 'home_url' )->justReturn( 'http://localhost:8081/second/' );
		$this->assertSame( 'http://localhost:8081/busca/', Viglet_Turing_Native_Search::sanitize_search_url( 'http://localhost:8081/busca/' ) );
	}

	/** The Explore row keeps labelled http(s) or site-relative links only, at most 8 (D311). */
	public function test_explore_links_keep_a_label_and_a_safe_url_and_at_most_eight(): void {
		Functions\when( 'esc_url_raw' )->returnArg();
		Functions\when( 'sanitize_text_field' )->alias( static fn ( $text ) => trim( strip_tags( (string) $text ) ) );

		$typed = implode(
			"\n",
			array(
				'Events | /events/',
				'  Library hours  |  https://www.example.org/library  ',
				'A | B | /a-b/',
				'No url here',
				'Script | javascript:alert(1)',
				'Protocol relative | //elsewhere.example.org/',
				'Backslash | /\\elsewhere.example.org/',
				'Bare | events',
				'Data | data:text/html,hi',
				' | /no-label/',
				'<b>Bold</b> | http://example.org/bold',
			)
		);
		$this->assertSame(
			array(
				array(
					'label' => 'Events',
					'url'   => '/events/',
				),
				array(
					'label' => 'Library hours',
					'url'   => 'https://www.example.org/library',
				),
				array(
					'label' => 'A | B',
					'url'   => '/a-b/',
				),
				array(
					'label' => 'Bold',
					'url'   => 'http://example.org/bold',
				),
			),
			Viglet_Turing_Native_Search::sanitize_explore( $typed )
		);

		$many = implode( "\n", array_map( static fn ( $i ) => "Link $i | /l$i/", range( 1, 12 ) ) );
		$kept = Viglet_Turing_Native_Search::sanitize_explore( $many );
		$this->assertCount( Viglet_Turing_Native_Search::EXPLORE_MAX, $kept );
		$this->assertSame( '/l8/', $kept[7]['url'] );

		// The stored list saves again unchanged, and a broken entry in it is dropped.
		$stored = Viglet_Turing_Native_Search::sanitize_explore( "Events | /events/\nA | B | /a-b/" );
		$this->assertSame( $stored, Viglet_Turing_Native_Search::sanitize_explore( array_merge( $stored, array( 'junk', array( 'url' => '/x/' ) ) ) ) );
		$this->assertSame( array(), Viglet_Turing_Native_Search::sanitize_explore( '' ) );
	}

	/** Only the immersive overlay shows the Explore row, from the stored list (D311). */
	public function test_the_overlay_config_carries_the_explore_row_only_when_immersive(): void {
		Functions\when( 'esc_url_raw' )->returnArg();
		Functions\when( 'sanitize_text_field' )->alias( static fn ( $text ) => trim( (string) $text ) );
		$links = array(
			array(
				'label' => 'Events',
				'url'   => '/events/',
			),
		);

		$immersive = new Viglet_Turing_Native_Search(
			$this->settings(
				array(
					'overlay_layout'  => 'immersive',
					'overlay_explore' => array_merge(
						$links,
						array(
							array(
								'label' => 'Bad',
								'url'   => 'javascript:void(0)',
							),
						)
					),
				)
			)
		);
		$this->assertSame( $links, $immersive->overlay_explore() );

		$list = new Viglet_Turing_Native_Search( $this->settings( array( 'overlay_explore' => $links ) ) );
		$this->assertSame( array(), $list->overlay_explore() );
	}

	public function test_the_public_config_names_the_results_page_on_another_site(): void {
		Functions\when( 'esc_url_raw' )->returnArg();
		Functions\when( 'get_option' )->alias( static fn ( $name, $fallback = false ) => $fallback );

		$config = ( new Viglet_Turing_Native_Search( $this->settings( array( 'search_url' => 'https://www.example.org/busca/' ) ) ) )->public_config();
		$this->assertSame( 'https://www.example.org/busca/', $config['searchUrl'] );

		$this->assertArrayNotHasKey( 'searchUrl', ( new Viglet_Turing_Native_Search( $this->settings() ) )->public_config() );
	}

	public function test_the_public_config_carries_no_key_and_lists_the_facets(): void {
		$options = array(
			'viglet_turing_mapping' => array(
				'post' => array(
					'fields' => array(
						array(
							'source'      => 'taxonomy:area',
							'field'       => 'area',
							'type'        => 'STRING',
							'multi'       => true,
							'facet'       => true,
							'facet_label' => 'Área',
						),
					),
				),
			),
		);
		Functions\when( 'get_option' )->alias( static fn ( $name, $fallback = false ) => $options[ $name ] ?? $fallback );

		$config = ( new Viglet_Turing_Native_Search( $this->settings( array( 'public_url' => 'https://search.example.org/' ) ) ) )->public_config();

		$this->assertSame( 'https://search.example.org', $config['url'] );
		$this->assertSame( 'Sample Site', $config['site'] );
		// Where a result indexed by another WordPress opens on this one (D239).
		$this->assertSame( 'https://site.example.org', $config['home'] );
		$this->assertSame(
			array(
				array(
					'field' => 'area',
					'label' => 'Área',
					'type'  => 'STRING',
					'multi' => true,
				),
			),
			$config['facets']
		);
		$this->assertStringNotContainsString( 'secret', (string) json_encode( $config ) );
		$this->assertArrayNotHasKey( 'analytics', $config, 'a site that reports nothing says nothing about it' );
	}

	/**
	 * A mapped field marked "Show on result cards" reaches the browser as a card line (D305),
	 * labelled, once even when two types map it, and only when marked.
	 */
	public function test_the_public_config_lists_the_card_fields_in_mapping_order(): void {
		$options = array(
			'viglet_turing_mapping' => array(
				'post' => array(
					'fields' => array(
						array(
							'source'      => 'meta:inicio',
							'field'       => 'event_start',
							'type'        => 'DATE',
							'facet_label' => 'Starts',
							'card'        => true,
						),
						array(
							'source' => 'meta:local',
							'field'  => 'venue',
							'type'   => 'STRING',
							'card'   => true,
						),
						array(
							'source' => 'meta:sala',
							'field'  => 'room',
							'type'   => 'STRING',
						),
					),
				),
				'page' => array(
					'fields' => array(
						array(
							'source' => 'meta:local',
							'field'  => 'venue',
							'type'   => 'STRING',
							'card'   => true,
						),
					),
				),
			),
		);
		Functions\when( 'get_option' )->alias( static fn ( $name, $fallback = false ) => $options[ $name ] ?? $fallback );

		$this->assertSame(
			array(
				array(
					'field' => 'event_start',
					'label' => 'Starts',
					'type'  => 'DATE',
				),
				array(
					'field' => 'venue',
					'label' => 'venue',
					'type'  => 'STRING',
				),
			),
			( new Viglet_Turing_Native_Search( $this->settings() ) )->public_config()['cards']
		);
	}

	/** A card line is what a reader can use: a date in the site's format, a list, never a raw URL. */
	public function test_card_values_format_dates_join_lists_and_drop_urls(): void {
		Functions\when( 'wp_strip_all_tags' )->alias( 'strip_tags' );
		Functions\when( 'get_option' )->justReturn( 'd/m/Y' );
		Functions\when( 'wp_date' )->alias( static fn ( $format, $timestamp ) => gmdate( $format, $timestamp ) );

		$cards = array(
			array(
				'field' => 'event_start',
				'label' => 'Starts',
				'type'  => 'DATE',
			),
			array(
				'field' => 'authors',
				'label' => 'Authors',
				'type'  => 'STRING',
			),
			array(
				'field' => 'link',
				'label' => 'Link',
				'type'  => 'STRING',
			),
			array(
				'field' => 'absent',
				'label' => 'Absent',
				'type'  => 'STRING',
			),
		);
		$lines = Viglet_Turing_Native_Search::card_values(
			$cards,
			array(
				'event_start' => '2026-11-20T13:00:00Z',
				'authors'     => array( 'Ana <mark>Lima</mark>', '', 'Rui Costa' ),
				'link'        => 'https://example.org/inscricao',
			)
		);

		$this->assertSame(
			array(
				array(
					'field' => 'event_start',
					'label' => 'Starts',
					'value' => '20/11/2026',
				),
				array(
					'field' => 'authors',
					'label' => 'Authors',
					'value' => 'Ana Lima, Rui Costa',
				),
			),
			$lines
		);
	}

	public function test_analytics_say_what_is_reported_and_whether_consent_comes_first(): void {
		$both = new Viglet_Turing_Native_Search(
			$this->settings(
				array(
					'track_clicks'      => 1,
					'analytics_ga'      => 1,
					'ga_measurement_id' => 'G-ABC123',
				)
			)
		);
		// Without a consent plugin, nothing is sent: every visitor must say yes first.
		$this->assertSame(
			array(
				'clicks'         => true,
				'ga'             => true,
				'measurementId'  => 'G-ABC123',
				'requireConsent' => true,
			),
			$both->analytics()
		);

		Filters\expectApplied( 'viglet_turing_tracking_consent' )->andReturn( true );
		$this->assertFalse( $both->analytics()['requireConsent'], 'a site that gathers consent itself opts in through the filter' );

		$clicks = new Viglet_Turing_Native_Search(
			$this->settings(
				array(
					'track_clicks'      => 1,
					'ga_measurement_id' => 'G-ABC123',
				)
			)
		);
		$this->assertSame( '', $clicks->analytics()['measurementId'], 'no measurement without the Google Analytics sink' );
		$this->assertNull( $this->search()->analytics() );
	}

	public function test_only_a_ga4_measurement_id_is_kept(): void {
		$this->assertSame( 'G-ABC123XYZ', Viglet_Turing_Native_Search::sanitize_measurement_id( ' g-abc123xyz ' ) );
		$this->assertSame( '', Viglet_Turing_Native_Search::sanitize_measurement_id( 'UA-1234-1' ) );
		$this->assertSame( '', Viglet_Turing_Native_Search::sanitize_measurement_id( 'G-"><script>' ) );
	}

	public function test_a_page_opened_with_a_query_draws_its_first_page_unrecorded_in_the_shape_the_script_keeps(): void {
		Functions\stubs(
			array(
				'wp_date'            => static fn ( $format, $ts ) => gmdate( 'Y-m-d', $ts ),
				'get_option'         => static fn ( $name, $fallback = false ) => $fallback,
				'number_format_i18n' => static fn ( $n ) => (string) $n,
				'wp_unslash'         => static fn ( $v ) => $v,
				'wp_strip_all_tags'  => static fn ( $v ) => trim( strip_tags( $v ) ),
				'_n'                 => static fn ( $one, $many, $n ) => 1 === $n ? $one : $many,
			)
		);
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) {
				$this->requests[] = array( $url, $args );
				return array(
					'response' => array( 'code' => 200 ),
					'body'     => json_encode(
						array(
							'queryContext' => array(
								'count'         => 7,
								'defaultFields' => array(
									'title'       => 'title',
									'description' => 'abstract',
									'url'         => 'url',
								),
							),
							'results'      => array(
								'document' => array(
									array(
										'fields' => array(
											'id'       => 'site-b:post:8', // Another site's: one of this site's posts would open here by id (D239).
											'title'    => 'Workshop on <mark>search</mark>',
											'abstract' => 'About <mark>search</mark> and facets.',
											'url'      => 'https://example.org/workshop/',
											'type'     => 'post',
										),
									),
								),
							),
							'pagination'   => array(
								array(
									'type' => 'CURRENT',
									'page' => 1,
									'text' => '1',
								),
								array(
									'type' => 'PAGE',
									'page' => 2,
									'text' => '2',
								),
								array(
									'type' => 'NEXT',
									'page' => 2,
									'text' => 'Next',
								),
							),
							'widget'       => array(
								'facet' => array(
									array(
										'name'   => 'seats',
										'label'  => array( 'text' => 'Seats' ),
										'facets' => array(
											array(
												'label' => '40',
												'count' => 3,
												'filterQuery' => 'seats:40',
											),
											array(
												'label' => '20',
												'count' => 0,
												'filterQuery' => 'seats:20',
											),
										),
									),
								),
							),
						)
					),
				);
			}
		);

		$page = $this->search()->first_page(
			array(
				'query'      => 'search',
				'perPage'    => 10,
				'sort'       => 'newest',
				'typeLabels' => array( 'post' => 'Post' ),
				'cartLabel'  => 'Add to cart: %s',
				'noneLabel'  => 'No results found.',
			)
		);

		[ $url, $args ] = $this->requests[0];
		$this->assertSame( 'POST', $args['method'] );
		// The JSON search, which Turing answers in the same shape, with or without a key (D303).
		$this->assertStringEndsWith( '/search/query', $url );
		$body = json_decode( $args['body'], true );
		$this->assertFalse( $body['populateMetrics'], 'the script\'s search is the one counted' );
		$this->assertSame( 'search', $body['q'] );
		$this->assertSame( 'newest', $body['sort'] );
		$this->assertSame( 'pt_BR', $body['locale'] );
		$this->assertSame( array( 'site_key:site-a' ), $body['fq'], 'no fixed filter, none sent' );
		$this->assertArrayNotHasKey( 'fqItemOperator', $body, 'one site needs no operator' );

		$result = $page['results'][0];
		$this->assertSame( 'Workshop on search', $result['title'] );
		$this->assertSame( 'Post', $result['type'] );
		$this->assertSame( 'post', $result['typeKey'], 'the raw type, for data-type (T1367)' );
		$this->assertSame( 'example.org › workshop', $result['crumb'], 'a result on another site names its domain' );
		$this->assertSame(
			array(
				array(
					'text' => 'About ',
					'mark' => false,
				),
				array(
					'text' => 'search',
					'mark' => true,
				),
				array(
					'text' => ' and facets.',
					'mark' => false,
				),
			),
			$result['snippet'],
			'the spaces between highlights kept'
		);
		$this->assertSame( 'About search and facets.', $result['snippetText'] );
		$this->assertSame( '7 results', $page['summary'] );
		$this->assertTrue( $page['hasResults'] );
		$this->assertTrue( $page['hasPages'] );
		$this->assertCount( 2, $page['pages'], 'the page links, not Next' );
		$this->assertSame( array( '40' ), array_column( $page['facets'][0]['items'], 'label' ), 'a value with no results dropped' );
		$this->assertSame( 'seats:40', $page['facets'][0]['items'][0]['target']['filterQuery'] );
		// T1366: a facet shorter than the limit hides "show more" and has nothing left, not -4.
		$this->assertFalse( $page['facets'][0]['hasMore'] );
		$this->assertSame( 0, $page['facets'][0]['more'] );
	}

	/**
	 * A type whose cards show a mapped date and image draws them on the first page (D305),
	 * with the card lines, and the card goes through viglet_turing_result_card.
	 */
	/**
	 * Turing T1455: a pinned document the results already lead with (elevate) is drawn there
	 * alone, matched by id and else by URL; a spotlight the page does not carry stays featured.
	 */
	public function test_a_spotlight_the_results_already_lead_with_is_not_drawn_twice(): void {
		$documents  = array(
			array(
				'elevate' => true,
				'fields'  => array(
					'id'  => 'wp:post:7',
					'url' => 'https://example.org/cultural-space/',
				),
			),
			array(
				'elevate' => true,
				'fields'  => array(
					'id'  => 'other',
					'url' => 'https://example.org/library/',
				),
			),
			array(
				'elevate' => false,
				'fields'  => array(
					'id'  => 'wp:post:9',
					'url' => 'https://example.org/theatre/',
				),
			),
		);
		$spotlights = array(
			array(
				'referenceId' => 'wp:post:7',
				'url'         => 'https://example.org/cultural-space/',
			),
			array( 'url' => 'https://example.org/library/' ),
			array(
				'referenceId' => 'wp:post:9',
				'url'         => 'https://example.org/theatre/',
			),
			array(
				'referenceId' => 'wp:post:11',
				'url'         => 'https://example.org/museum/',
			),
		);

		$featured = Viglet_Turing_Native_Search::featured_spotlights( $spotlights, $documents );

		$this->assertSame(
			array( 'https://example.org/theatre/', 'https://example.org/museum/' ),
			array_column( $featured, 'url' )
		);
		$this->assertSame( $spotlights, Viglet_Turing_Native_Search::featured_spotlights( $spotlights, array() ) );
	}

	public function test_the_first_page_draws_a_types_card_date_image_and_lines(): void {
		$options = array(
			'viglet_turing_mapping' => array(
				'post' => array(
					'fields'     => array(
						array(
							'source'      => 'meta:inicio',
							'field'       => 'event_start',
							'type'        => 'DATE',
							'facet_label' => 'Starts',
							'card'        => true,
						),
						array(
							'source' => 'meta:capa',
							'field'  => 'cover',
							'type'   => 'STRING',
						),
					),
					'card_date'  => 'event_start',
					'card_image' => 'cover',
				),
			),
		);
		Functions\stubs(
			array(
				'wp_date'            => static fn ( $format, $ts ) => gmdate( 'Y-m-d', $ts ),
				'get_option'         => static fn ( $name, $fallback = false ) => $options[ $name ] ?? $fallback,
				'wp_unslash'         => static fn ( $v ) => $v,
				'wp_strip_all_tags'  => static fn ( $v ) => trim( strip_tags( $v ) ),
				'number_format_i18n' => static fn ( $n ) => (string) $n,
				'_n'                 => static fn ( $one, $many, $n ) => 1 === $n ? $one : $many,
			)
		);
		$answer = array(
			'response' => array( 'code' => 200 ),
			'body'     => json_encode(
				array(
					'queryContext' => array( 'count' => 1 ),
					'results'      => array(
						'document' => array(
							array(
								'fields' => array(
									'id'               => 'site-a:post:8',
									'title'            => 'Open day',
									'url'              => 'https://site.example.org/open-day/',
									'type'             => 'post',
									'publication_date' => '2026-01-01T00:00:00Z',
									'event_start'      => '2026-11-20T13:00:00Z',
									'image'            => 'https://site.example.org/thumb.jpg',
									'cover'            => 'https://site.example.org/cover.jpg',
								),
							),
						),
					),
				)
			),
		);
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) use ( $answer ) {
				$this->requests[] = array( $url, $args );
				return $answer;
			}
		);
		Filters\expectApplied( 'viglet_turing_result_card' )->once()->andReturnUsing(
			static fn ( array $card ) => array_merge( $card, array( 'title' => 'Filtered' ) )
		);

		$result = $this->search()->first_page(
			array(
				'query'        => 'open',
				'perPage'      => 10,
				'sort'         => '',
				'typeLabels'   => array(),
				'cartLabel'    => '%s',
				'noneLabel'    => 'None',
				'fixedFilters' => array( 'type:post' ),
			)
		)['results'][0];

		$this->assertSame( '2026-11-20', $result['date'], 'the event starts, not the day it was posted' );
		$this->assertSame( 'https://site.example.org/cover.jpg', $result['image'] );
		$this->assertTrue( $result['hasFields'] );
		$this->assertSame( 'Starts', $result['fields'][0]['label'] );
		$this->assertSame( 'Filtered', $result['title'] );
		// The block's fixed filter (D306) right after the site's scope.
		$this->assertSame( array( 'site_key:site-a', 'type:post' ), json_decode( $this->requests[0][1]['body'], true )['fq'] );
	}

	/**
	 * D327: a record another source sent, typed ["Article","Thesis"], reads as Article: its
	 * badge is the label Fields gave Article, and its card date is the field chosen for Article.
	 * The same looks reach the browser as `cardTypes`.
	 */
	public function test_a_foreign_types_label_and_card_date_follow_its_first_value(): void {
		$options = array(
			'viglet_turing_foreign_types' => array(
				'Article' => array(
					'label'      => 'Journal article',
					'card_date'  => 'defense_date',
					'card_image' => 'cover_url',
				),
				// Its second value configured too: never what the record reads as.
				'Thesis'  => array(
					'label'     => 'Thesis',
					'card_date' => 'issued',
				),
			),
		);
		Functions\stubs(
			array(
				'wp_date'            => static fn ( $format, $ts ) => gmdate( 'Y-m-d', $ts ),
				'get_option'         => static fn ( $name, $fallback = false ) => $options[ $name ] ?? $fallback,
				'wp_unslash'         => static fn ( $v ) => $v,
				'wp_strip_all_tags'  => static fn ( $v ) => trim( strip_tags( $v ) ),
				'number_format_i18n' => static fn ( $n ) => (string) $n,
				'_n'                 => static fn ( $one, $many, $n ) => 1 === $n ? $one : $many,
			)
		);
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) {
				$this->requests[] = array( $url, $args );
				return array(
					'response' => array( 'code' => 200 ),
					'body'     => json_encode(
						array(
							'queryContext' => array( 'count' => 1 ),
							'results'      => array(
								'document' => array(
									array(
										'fields' => array(
											'id'           => 'oai:repo.example:1',
											'title'        => 'Tidal marshes',
											'url'          => 'https://repo.example/record/1',
											'type'         => array( 'Article', 'Thesis' ),
											'publication_date' => '2020-01-01T00:00:00Z',
											'defense_date' => '2024-03-15T00:00:00Z',
											'issued'       => '2019-05-05T00:00:00Z',
											'cover_url'    => 'https://repo.example/cover.png',
										),
									),
								),
							),
						)
					),
				);
			}
		);
		$mapping = new \Viglet_Turing_Mapping( $this->settings() );
		$state   = array(
			'query'      => 'marshes',
			'perPage'    => 10,
			'sort'       => '',
			// As render.php gives it: the post types' names, then the foreign labels.
			'typeLabels' => array( 'post' => 'Post' ) + $mapping->foreign_labels(),
			'cartLabel'  => '%s',
			'noneLabel'  => 'None',
		);

		$result = $this->search()->first_page( $state )['results'][0];
		$this->assertSame( 'Journal article', $result['type'] );
		$this->assertSame( '2024-03-15', $result['date'], 'the date chosen for Article, not Thesis\'s nor the publication date' );
		$this->assertSame( 'https://repo.example/cover.png', $result['image'] );

		$preview = $this->search()->preview_state( 10, $state + array( 'errorLabel' => 'Error' ) )['results'][0];
		$this->assertSame( 'Journal article', $preview['type'] );
		$this->assertSame( '2024-03-15', $preview['date'] );

		$this->assertSame(
			array(
				'date'  => 'defense_date',
				'image' => 'cover_url',
			),
			$this->search()->public_config()['cardTypes']['Article']
		);
	}

	/**
	 * Turing T1479: a result standing for one work indexed by several sources lists the other
	 * copies, each named by the site its id names, else its source, else its host, and never
	 * itself; a result with no duplicate lists none.
	 */
	public function test_also_in_lists_the_other_copies_of_one_work_by_their_site(): void {
		Functions\when( 'get_bloginfo' )->justReturn( 'Projects' );
		Functions\when( 'home_url' )->justReturn( 'https://projects.example.org/' );
		Functions\when( 'wp_parse_url' )->alias( 'parse_url' );
		$indexer = new \Viglet_Turing_Indexer(
			array(
				'server_url'       => 'https://turing.example.org',
				'site_name'        => 'projects',
				'site_key'         => 'projects',
				'search_site_keys' => 'news | News',
			)
		);
		$handle  = 'https://repo.example.org/handle/1/147';
		$cluster = array(
			'duplicate' => true,
			'members'   => array(
				array(
					'id'     => 'item-147',
					'url'    => $handle,
					'source' => 'Repository',
				),
				array(
					'id'  => 'projects:post:7',
					'url' => 'https://projects.example.org/report/',
				),
				array(
					'id'  => 'news:post:9',
					'url' => 'https://news.example.org/report/',
				),
				array(
					'id'  => 'item-148',
					'url' => 'https://repo.example.org/handle/1/148',
				),
			),
		);

		$this->assertSame(
			array(
				array(
					'key'   => 'projects:post:7',
					'url'   => 'https://projects.example.org/report/',
					'label' => 'Projects',
				),
				array(
					'key'   => 'news:post:9',
					'url'   => 'https://news.example.org/report/',
					'label' => 'News',
				),
				array(
					'key'   => 'item-148',
					'url'   => 'https://repo.example.org/handle/1/148',
					'label' => 'repo.example.org',
				),
			),
			Viglet_Turing_Native_Search::also_in( $cluster, 'item-147', $indexer )
		);
		$this->assertSame( 'Repository', Viglet_Turing_Native_Search::also_in( $cluster, 'projects:post:7', $indexer )[0]['label'] );
		$this->assertSame( array(), Viglet_Turing_Native_Search::also_in( array(), 'item-147', $indexer ) );
		$single = array(
			'duplicate' => false,
			'members'   => $cluster['members'],
		);
		$this->assertSame( array(), Viglet_Turing_Native_Search::also_in( $single, 'item-147', $indexer ) );
	}

	/**
	 * Turing T1484: with no match in the description, the card shows the passage of the field
	 * that matched (the theme's field first, then `text`, then any other by name, never the
	 * title), its page label set apart; with one, the description stays.
	 */
	public function test_a_card_snippet_comes_from_the_field_that_matched(): void {
		Filters\expectApplied( 'viglet_turing_search_snippet_field' )->andReturn( array( 'text_pages' ) );
		Filters\expectApplied( 'viglet_turing_search_snippet_label' )->andReturn( '^p\. \d+: ' );
		$rule   = Viglet_Turing_Native_Search::snippet_rule();
		$fields = array(
			'title'      => 'The <mark>notificantes</mark> report',
			'text'       => 'all <mark>notificantes</mark> here',
			'text_pages' => array( 'p. 1: none', 'p. 3: os <mark>notificantes</mark>' ),
		);

		$this->assertSame( array( 'text_pages' ), $rule['fields'] );
		$this->assertSame(
			array(
				'parts' => array(
					array(
						'text' => 'os ',
						'mark' => false,
					),
					array(
						'text' => 'notificantes',
						'mark' => true,
					),
				),
				'label' => 'p. 3',
			),
			Viglet_Turing_Native_Search::card_snippet( 'An abstract.', $fields, $rule )
		);

		unset( $fields['text_pages'] );
		$this->assertSame( 'all ', Viglet_Turing_Native_Search::card_snippet( 'An abstract.', $fields, $rule )['parts'][0]['text'] );

		unset( $fields['text'] );
		$this->assertSame(
			array(
				'parts' => array(
					array(
						'text' => 'An abstract.',
						'mark' => false,
					),
				),
				'label' => '',
			),
			Viglet_Turing_Native_Search::card_snippet( 'An abstract.', $fields, $rule ),
			'a marked title never stands in'
		);
		$this->assertSame( 'An ', Viglet_Turing_Native_Search::card_snippet( 'An <mark>abstract</mark>.', array( 'text' => '<mark>x</mark>' ), $rule )['parts'][0]['text'] );
	}

	/**
	 * Turing T1484: a long passage is cut around its first match, an ellipsis where cut.
	 */
	public function test_a_long_card_passage_is_cut_around_its_match(): void {
		$rule    = array(
			'fields' => array(),
			'label'  => '',
			'skip'   => array(),
		);
		$value   = str_repeat( 'palavra ', 80 ) . '<mark>achado</mark>' . str_repeat( ' fim', 80 );
		$snippet = Viglet_Turing_Native_Search::card_snippet( 'Resumo', array( 'text' => $value ), $rule );
		$text    = implode( '', array_column( $snippet['parts'], 'text' ) );

		$this->assertStringStartsWith( '…', $text );
		$this->assertStringEndsWith( '…', $text );
		$this->assertContains(
			array(
				'text' => 'achado',
				'mark' => true,
			),
			$snippet['parts']
		);
		$this->assertLessThanOrEqual( 282, mb_strlen( $text ) );
	}

	/**
	 * D263: the crumb drops this site's domain, and keeps another site's.
	 */
	public function test_crumb_names_the_host_only_for_another_site(): void {
		$this->assertSame( 'product › catbells', Viglet_Turing_Native_Search::crumb( 'https://site.example.org/product/catbells/' ) );
		$this->assertSame( 'other.example › journal › hut', Viglet_Turing_Native_Search::crumb( 'https://other.example/journal/hut/' ) );
		$this->assertSame( 'other.example:8081 › hut', Viglet_Turing_Native_Search::crumb( 'http://other.example:8081/hut' ) );
	}

	/**
	 * T1365: a document's crumb field gives the ancestors' titles, never its own; a sibling's
	 * keeps its host first, one with no ancestors shows none, and one without the field keeps
	 * the URL's path.
	 */
	public function test_crumb_reads_the_ancestors_titles_from_the_document(): void {
		Functions\when( 'wp_strip_all_tags' )->alias( 'strip_tags' );
		$url = 'https://site.example.org/eventos/desigualdade-e-o-poder-politico/';

		$this->assertSame( 'Eventos', Viglet_Turing_Native_Search::crumb( $url, array( 'Eventos', 'Desigualdade e o poder político' ) ) );
		$this->assertSame( 'About & us › Board', Viglet_Turing_Native_Search::crumb( $url, array( 'About &amp; us', 'Board', 'Minutes' ) ) );
		$this->assertSame( '', Viglet_Turing_Native_Search::crumb( $url, array( 'Desigualdade' ) ), 'no ancestors, no crumb' );
		$this->assertSame( '', Viglet_Turing_Native_Search::crumb( $url, 'Desigualdade' ), 'a single value reads as a list of one' );
		$this->assertSame( 'other.example › Journal', Viglet_Turing_Native_Search::crumb( 'https://other.example/journal/hut/', array( 'Journal', 'Hut' ) ) );
		$this->assertSame( 'eventos › desigualdade-e-o-poder-politico', Viglet_Turing_Native_Search::crumb( $url ), 'indexed before the field' );
	}

	/**
	 * D239: an index built by another WordPress links this site's own posts there; the card
	 * opens them here by id, and asks for the picture that WordPress served by id too.
	 */
	public function test_a_post_indexed_by_another_wordpress_links_and_shows_here_by_id(): void {
		$this->assertSame(
			array( 'https://site.example.org?p=10300', 'https://site.example.org?viglet_turing_image=10300' ),
			Viglet_Turing_Native_Search::local_card( 'http://localhost:38082/product/catbells/', 'http://localhost:38082/wp-content/uploads/2026/11/catbells.webp', 'tarnfell:post:10300', 'tarnfell' )
		);
		// A picture on another host (a CDN) is shown as indexed.
		$this->assertSame(
			array( 'https://site.example.org?p=10300', 'https://cdn.example/catbells.webp' ),
			Viglet_Turing_Native_Search::local_card( 'http://localhost:38082/product/catbells/', 'https://cdn.example/catbells.webp', 'tarnfell:post:10300', 'tarnfell' )
		);
		// This site's own address, a sibling's document and a catalog record stay as indexed.
		foreach ( array(
			array( 'https://site.example.org/product/catbells/', 'https://site.example.org/a.webp', 'tarnfell:post:10300' ),
			array( 'https://other.example/hut/', 'https://other.example/a.webp', 'other:post:7' ),
			array( 'https://other.example/hut/', 'https://other.example/a.webp', 'tarnfell:record:7' ),
		) as list( $url, $image, $id ) ) {
			$this->assertSame( array( $url, $image ), Viglet_Turing_Native_Search::local_card( $url, $image, $id, 'tarnfell' ) );
		}
	}

	/**
	 * D239: the picture asked for by id is a public post's featured image, at the size indexed.
	 */
	public function test_image_url_answers_a_public_posts_featured_image_only(): void {
		$posts = array(
			7 => new WP_Post(
				array(
					'ID'          => 7,
					'post_status' => 'publish',
				)
			),
			8 => new WP_Post(
				array(
					'ID'          => 8,
					'post_status' => 'draft',
				)
			),
		);
		Functions\when( 'get_post' )->alias( static fn ( $id ) => $posts[ $id ] ?? null );
		Functions\when( 'post_password_required' )->justReturn( false );
		Functions\expect( 'get_the_post_thumbnail_url' )->once()->with( $posts[7], 'large' )->andReturn( 'https://site.example.org/a.webp' );

		$this->assertSame( 'https://site.example.org/a.webp', Viglet_Turing_Native_Search::image_url( 7 ) );
		$this->assertSame( '', Viglet_Turing_Native_Search::image_url( 8 ) );
		$this->assertSame( '', Viglet_Turing_Native_Search::image_url( 9 ) );
		$this->assertSame( '', Viglet_Turing_Native_Search::image_url( 0 ) );
	}
}
