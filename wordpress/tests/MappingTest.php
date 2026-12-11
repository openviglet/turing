<?php
/**
 * The per-post-type mapping: typed values, the manifest it provisions, and what stays out.
 *
 * @package Viglet_Turing
 */

namespace Viglet\Turing\Tests;

use Brain\Monkey\Filters;
use Brain\Monkey\Functions;
use Viglet_Turing_API_Client;
use Viglet_Turing_Indexer;
use Viglet_Turing_Mapping;
use WP_Post;

final class MappingTest extends PluginTestCase {

	/** The options table, in memory. */
	private array $options = array();

	/** Post meta of post 42, by key; a list holds every value of a multi-valued key. */
	private array $meta = array();

	private WP_Post $post;

	protected function setUp(): void {
		parent::setUp();

		$this->post = new WP_Post(
			array(
				'ID'           => 42,
				'post_title'   => 'Workshop',
				'post_content' => 'Body',
				'post_type'    => 'evento',
				'post_excerpt' => 'Short',
			)
		);

		Functions\when( 'get_option' )->alias( fn ( $name, $fallback = false ) => $this->options[ $name ] ?? $fallback );
		Functions\when( 'update_option' )->alias(
			function ( $name, $value ) {
				$this->options[ $name ] = $value;
				return true;
			}
		);
		Functions\when( 'get_post_meta' )->alias(
			function ( $id, $key, $single = false ) {
				$value = $this->meta[ $key ] ?? ( $single ? '' : array() );
				if ( $single ) {
					return is_array( $value ) ? ( $value[0] ?? '' ) : $value;
				}
				return is_array( $value ) ? $value : array( $value );
			}
		);
		Functions\when( 'viglet_turing_get_indexable_types' )->justReturn( array( 'post', 'evento' ) );
		Functions\when( 'wp_get_post_terms' )->alias(
			static fn ( $id, $taxonomy ) => 'area' === $taxonomy ? array( 'Culture', 'Education' ) : array()
		);
		Functions\stubs(
			array(
				'strip_shortcodes'           => static fn ( $text ) => $text,
				'wp_strip_all_tags'          => static fn ( $text ) => strip_tags( $text ),
				'wp_trim_words'              => static fn ( $text ) => $text,
				'get_permalink'              => 'https://site.example.org/workshop/',
				'get_post_time'              => '2026-10-01T09:00:00+00:00',
				'get_post_modified_time'     => '2026-10-02T09:00:00+00:00',
				'get_bloginfo'               => 'Institutional',
				'get_the_post_thumbnail_url' => false,
				'wp_get_post_categories'     => array(),
				'wp_get_post_tags'           => array(),
				'get_the_author_meta'        => 'Ana',
				'is_multisite'               => false,
				'wp_is_post_revision'        => false,
			)
		);
	}

	protected function tearDown(): void {
		\WP_Query::$ids = array();
		parent::tearDown();
	}

	private function store( array $fields, bool $exclude = false ): void {
		$this->options[ Viglet_Turing_Mapping::OPTION ] = array(
			'evento' => array(
				'exclude' => $exclude,
				'fields'  => $fields,
			),
		);
	}

	private function mapping(): Viglet_Turing_Mapping {
		return new Viglet_Turing_Mapping( $this->settings() );
	}

	public function test_mapped_sources_become_typed_values(): void {
		$this->store(
			array(
				array(
					'source' => 'meta:start_date',
					'field'  => 'start_date',
					'type'   => 'DATE',
				),
				array(
					'source' => 'meta:seats',
					'field'  => 'seats',
					'type'   => 'INT',
				),
				array(
					'source' => 'meta:open',
					'field'  => 'open',
					'type'   => 'BOOL',
				),
				array(
					'source' => 'taxonomy:area',
					'field'  => 'area',
					'type'   => 'STRING',
					'multi'  => true,
				),
				array(
					'source' => 'meta:speakers',
					'field'  => 'speakers',
					'type'   => 'STRING',
					'multi'  => true,
				),
				array(
					'source' => 'core:excerpt',
					'field'  => 'summary',
					'type'   => 'TEXT',
				),
			)
		);
		$this->meta = array(
			'start_date' => '20261130',
			'seats'      => '40',
			'open'       => '1',
			'speakers'   => array( 'Ana', 'Bruno' ),
		);

		$this->assertSame(
			array(
				'start_date' => '2026-11-30T00:00:00Z',
				'seats'      => 40,
				'open'       => true,
				'area'       => array( 'Culture', 'Education' ),
				'speakers'   => array( 'Ana', 'Bruno' ),
				'summary'    => 'Short',
			),
			$this->mapping()->values( $this->post )
		);
	}

	/**
	 * Turing T1461: one line naming several people, with their role, is each person once.
	 */
	public function test_a_string_typed_as_one_line_is_split_into_its_names(): void {
		$this->store(
			array(
				array(
					'source'    => 'meta:book_authors',
					'field'     => 'book_authors',
					'type'      => 'STRING',
					'facet'     => true,
					'separator' => 'e ; and',
					'strip'     => "(orgs.)\n(org.)\n– Organizadores",
				),
			)
		);
		$this->meta = array( 'book_authors' => 'Ana Lima e Rafael Costa – Organizadores; Eva Reis (ORG.); ana lima and Ôscar Leão' );

		$values = $this->mapping()->values( $this->post );

		$this->assertSame( array( 'Ana Lima', 'Rafael Costa', 'Eva Reis', 'Ôscar Leão' ), $values['book_authors'], 'a word splits between spaces only ("Rafael" keeps its "e"), a phrase goes whatever its case, a name is kept once' );
		$field = $this->mapping()->all()['evento']['fields'][0];
		$this->assertTrue( $field['multi'], 'split, the field holds several values' );
		$this->assertSame( array( 'e', ';', 'and' ), $field['separator'] );
		$this->assertSame( array( '(orgs.)', '(org.)', '– Organizadores' ), $field['strip'] );
	}

	/**
	 * Turing T1461: a comma splits wherever it stands, surname-first names included, which is
	 * why the Fields screen says to leave it out for those.
	 */
	public function test_a_comma_separator_also_cuts_a_name_written_surname_first(): void {
		$this->assertSame(
			array( 'Lima', 'Ana', 'Costa', 'Rui' ),
			Viglet_Turing_Mapping::split_values( array( 'Lima, Ana; Costa, Rui' ), array( ',', ';' ), array() )
		);
		$this->assertSame(
			array( 'Lima, Ana', 'Costa, Rui', 'Ana L.' ),
			Viglet_Turing_Mapping::split_values( array( 'Lima, Ana; Costa, Rui; Ana L.' ), array( ';' ), array() ),
			'without it, the name stays whole and an initial keeps its dot'
		);
	}

	/**
	 * Turing T1461: only a STRING is split; a TEXT or a number keeps its value as sent.
	 */
	public function test_only_a_string_is_split(): void {
		$this->store(
			array(
				array(
					'source'    => 'meta:summary',
					'field'     => 'summary',
					'type'      => 'TEXT',
					'separator' => array( 'e' ),
				),
			)
		);
		$this->meta = array( 'summary' => 'Ana e Rui' );

		$this->assertSame( array( 'summary' => 'Ana e Rui' ), $this->mapping()->values( $this->post ) );
		$this->assertSame( array(), $this->mapping()->all()['evento']['fields'][0]['separator'] );
	}

	public function test_a_value_that_does_not_convert_is_left_out_rather_than_guessed(): void {
		$this->store(
			array(
				array(
					'source' => 'meta:start_date',
					'field'  => 'start_date',
					'type'   => 'DATE',
				),
				array(
					'source' => 'meta:seats',
					'field'  => 'seats',
					'type'   => 'INT',
				),
			)
		);
		$this->meta = array(
			'start_date' => 'soon',
			'seats'      => 'forty',
		);

		$this->assertSame( array(), $this->mapping()->values( $this->post ) );
	}

	public function test_an_invalid_or_reserved_field_is_dropped_from_the_mapping(): void {
		$this->store(
			array(
				array(
					'source' => 'meta:x',
					'field'  => 'title',
					'type'   => 'STRING',
				),
				array(
					'source' => 'unknown:x',
					'field'  => 'x',
					'type'   => 'STRING',
				),
				array(
					'source' => 'meta:x',
					'field'  => 'x',
					'type'   => 'GEO',
				),
				array(
					'source' => 'core:post_password',
					'field'  => 'pw',
					'type'   => 'STRING',
				),
			)
		);

		$this->assertSame( array(), $this->mapping()->all()['evento']['fields'] );
	}

	/**
	 * A type's card date and image name one of its own fields of a type that can hold one
	 * (D305); anything else is the default, never a field the cards cannot read.
	 */
	public function test_a_types_card_date_and_image_must_be_its_own_fitting_fields(): void {
		$fields = array(
			array(
				'source' => 'meta:inicio',
				'field'  => 'event_start',
				'type'   => 'DATE',
				'card'   => true,
			),
			array(
				'source' => 'meta:capa',
				'field'  => 'cover',
				'type'   => 'STRING',
			),
		);
		$this->options[ Viglet_Turing_Mapping::OPTION ] = array(
			'evento' => array(
				'fields'     => $fields,
				'card_date'  => 'event_start',
				'card_image' => 'cover',
			),
			'post'   => array(
				'fields'     => $fields,
				// A STRING is no date, a DATE is no image, and a field the type lacks is nothing.
				'card_date'  => 'cover',
				'card_image' => 'missing',
			),
		);

		$all = $this->mapping()->all();
		$this->assertSame( 'event_start', $all['evento']['card_date'] );
		$this->assertSame( 'cover', $all['evento']['card_image'] );
		$this->assertTrue( $all['evento']['fields'][0]['card'] );
		$this->assertSame( '', $all['post']['card_date'] );
		$this->assertSame( '', $all['post']['card_image'] );
	}

	/**
	 * D327: a catalog record's `type` may be several values, as `dc:type` gives them; a badge, a
	 * label and a card's looks read the first. A plain string reads as it always did.
	 */
	public function test_a_documents_type_is_its_first_value_without_highlights(): void {
		$this->assertSame( 'Article', Viglet_Turing_Mapping::document_type( array( 'Article', 'Thesis' ) ) );
		$this->assertSame( 'post', Viglet_Turing_Mapping::document_type( 'post' ) );
		$this->assertSame( 'post', Viglet_Turing_Mapping::document_type( '<mark>post</mark>' ) );
		$this->assertSame( 'Article', Viglet_Turing_Mapping::document_type( array( '<mark>Article</mark>' ) ) );
		$this->assertSame( '', Viglet_Turing_Mapping::document_type( array() ) );
		$this->assertSame( '', Viglet_Turing_Mapping::document_type( null ) );
		$this->assertSame( '', Viglet_Turing_Mapping::document_type( array( array( 'nested' ) ) ) );
	}

	/**
	 * T1367: a result's data-type is the raw type as a key, whatever its highlights or case.
	 */
	public function test_a_documents_type_key_is_the_raw_type_as_a_key(): void {
		$this->assertSame( 'post', Viglet_Turing_Mapping::type_key( '<mark>post</mark>' ) );
		$this->assertSame( 'pdf', Viglet_Turing_Mapping::type_key( 'pdf' ) );
		$this->assertSame( 'article', Viglet_Turing_Mapping::type_key( array( 'Article', 'Thesis' ) ) );
		$this->assertSame( 'journalarticle', Viglet_Turing_Mapping::type_key( 'Journal article' ) );
		$this->assertSame( 'my_type-2', Viglet_Turing_Mapping::type_key( 'my_type-2' ) );
		$this->assertSame( '', Viglet_Turing_Mapping::type_key( null ) );
	}

	/**
	 * D327: a foreign type keeps a label and two field names, cleaned; one of this site's own
	 * types, an empty type or one that changes nothing is not kept.
	 */
	public function test_a_foreign_types_looks_are_stored_sanitized(): void {
		$stored = $this->mapping()->save_foreign(
			array(
				'Article'     => array(
					'label'      => '<b>Article</b> ',
					'card_date'  => 'defense-date; DROP',
					'card_image' => 'cover_url',
					'extra'      => 'dropped',
				),
				'Thesis'      => array( 'label' => 'Thesis' ),
				// This site's own types are configured as post types, never here.
				'post'        => array( 'label' => 'Not here' ),
				'pdf'         => array( 'label' => 'Not here' ),
				''            => array( 'label' => 'No type' ),
				'Dataset'     => array(
					'label'      => '',
					'card_date'  => '',
					'card_image' => '',
				),
				'Not a looks' => 'Article',
				'Listed'      => array( 'label' => array( 'not text' ) ),
			)
		);

		$this->assertSame(
			array(
				'Article' => array(
					'label'      => 'Article',
					'card_date'  => 'defensedateDROP',
					'card_image' => 'cover_url',
				),
				'Thesis'  => array(
					'label'      => 'Thesis',
					'card_date'  => '',
					'card_image' => '',
				),
			),
			$stored
		);
		$this->assertSame( $stored, $this->options[ Viglet_Turing_Mapping::FOREIGN_OPTION ] );
		$this->assertSame( $stored, $this->mapping()->foreign() );
		$this->assertSame(
			array(
				'Article' => 'Article',
				'Thesis'  => 'Thesis',
			),
			$this->mapping()->foreign_labels()
		);
	}

	/**
	 * D327: the Fields screen lists the types other sources sent under this site key, by their
	 * first value, with the fields their documents carry as dates and as text; the plugin's own
	 * documents and this site's types are not among them.
	 */
	public function test_the_foreign_types_are_read_from_the_sites_other_documents(): void {
		$documents = array(
			array(
				'fields' => array(
					'id'          => 'site-a:post:1',
					'type'        => 'post',
					'source_apps' => 'wordpress',
				),
			),
			array(
				'fields' => array(
					'id'           => 'oai:repo.example:1',
					'type'         => array( 'Article', 'Thesis' ),
					'source_apps'  => 'catalog',
					'defense_date' => '2024-03-15T00:00:00Z',
					'cover_url'    => 'https://repo.example/cover.png',
					'pages'        => 120,
					'title'        => 'Tidal marshes',
				),
			),
			array(
				'fields' => array(
					'id'          => 'oai:repo.example:2',
					'type'        => 'Article',
					'source_apps' => 'catalog',
					'issued'      => 1710460800000,
				),
			),
			array(
				'fields' => array(
					'id'          => 'oai:repo.example:3',
					'type'        => 'Dataset',
					'source_apps' => array( 'catalog' ),
				),
			),
		);
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) use ( $documents ) {
				$this->requests[] = array( $url, $args );
				// The plugin's own post still comes back, as from a Turing older than T1233.
				return array(
					'response' => array( 'code' => 200 ),
					'body'     => json_encode(
						array(
							'queryContext' => array( 'count' => 3 ),
							'results'      => array( 'document' => $documents ),
						)
					),
				);
			}
		);

		$found = ( new Viglet_Turing_Mapping( $this->settings( array( 'site_key' => 'site-a' ) ) ) )->discover_foreign( new Viglet_Turing_API_Client( $this->settings() ) );

		$this->assertSame(
			array(
				array(
					'type'  => 'Article',
					'count' => 2,
					'dates' => array( 'defense_date', 'issued' ),
					'texts' => array( 'cover_url' ),
				),
				array(
					'type'  => 'Dataset',
					'count' => 1,
					'dates' => array(),
					'texts' => array(),
				),
			),
			$found
		);
		// D334: a count, then one page, the plugin's own excluded by a negative filter (Turing T1233).
		$this->assertCount( 2, $this->requests, 'a count, then one page holds every foreign document' );
		$this->assertStringContainsString( 'fq%5B%5D=site_key%3Asite-a', $this->requests[1][0] );
		$this->assertStringContainsString( 'fq%5B%5D=' . rawurlencode( '-source_apps:wordpress' ), $this->requests[1][0] );
	}

	/**
	 * D334: a Turing older than T1233 answers the negative filter with nothing, so the screen
	 * counts the key's documents less the plugin's own and pages the key, as before.
	 */
	public function test_an_older_turing_without_negative_filters_is_paged_as_before(): void {
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) {
				$this->requests[] = array( $url, $args );
				$negative         = str_contains( $url, rawurlencode( '-source_apps:wordpress' ) );
				$mine             = ! $negative && str_contains( $url, rawurlencode( 'source_apps:wordpress' ) );
				$count            = $negative ? 0 : ( $mine ? 1 : 2 );
				return array(
					'response' => array( 'code' => 200 ),
					'body'     => json_encode(
						array(
							'queryContext' => array( 'count' => $count ),
							'results'      => array(
								'document' => $negative || $mine || str_contains( $url, 'rows=0' ) ? array() : array(
									array(
										'fields' => array(
											'type'        => 'post',
											'source_apps' => 'wordpress',
										),
									),
									array(
										'fields' => array(
											'type'        => 'Article',
											'source_apps' => 'catalog',
										),
									),
								),
							),
						)
					),
				);
			}
		);

		$found = $this->mapping()->discover_foreign( new Viglet_Turing_API_Client( $this->settings() ) );

		$this->assertSame( array( 'Article' ), array_column( $found, 'type' ) );
		$this->assertCount( 4, $this->requests, 'the negative count, the two legacy counts, one page' );
		$this->assertStringNotContainsString( rawurlencode( '-source_apps' ), $this->requests[3][0] );
	}

	/**
	 * D334: with nothing but the plugin's own documents under the key, only counts are read.
	 */
	public function test_with_no_foreign_document_only_counts_are_read(): void {
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) {
				$this->requests[] = array( $url, $args );
				return array(
					'response' => array( 'code' => 200 ),
					'body'     => json_encode( array( 'queryContext' => array( 'count' => 0 ) ) ),
				);
			}
		);

		$this->assertSame( array(), $this->mapping()->discover_foreign( new Viglet_Turing_API_Client( $this->settings() ) ) );
		$this->assertCount( 3, $this->requests, 'the negative count, then the two legacy counts, no page' );
	}

	/**
	 * D308: a type's "Leaves search on" date takes a post out of search once it has passed,
	 * a day-only date lasting to that day's end, and a post before it schedules its leaving.
	 */
	public function test_a_post_leaves_search_once_its_date_has_passed(): void {
		$this->options[ Viglet_Turing_Mapping::OPTION ] = array(
			'evento' => array(
				'fields'  => array(
					array(
						'source' => 'meta:prazo',
						'field'  => 'deadline',
						'type'   => 'DATE',
					),
				),
				'expires' => 'deadline',
			),
		);
		$this->post->post_status                        = 'publish';
		$scheduled                                      = array();
		Functions\when( 'wp_schedule_single_event' )->alias(
			function ( $at, $hook, $args ) use ( &$scheduled ) {
				$scheduled[] = array( $at, $hook, $args );
				return true;
			}
		);
		$indexer = new Viglet_Turing_Indexer( $this->settings() );

		$this->meta['prazo'] = gmdate( 'Y-m-d', time() - 86400 );
		$this->assertSame( strtotime( 'today' ), $this->mapping()->expiry( $this->post ), 'yesterday lasts until today begins' );
		$this->assertFalse( $indexer->should_index( $this->post ) );

		$this->meta['prazo'] = gmdate( 'Y-m-d', time() + 3 * 86400 );
		$indexer             = new Viglet_Turing_Indexer( $this->settings() );
		$this->assertTrue( $indexer->should_index( $this->post ), 'moved forward, it is back' );
		$indexer->schedule_expiry( $this->post );
		$this->assertSame( array( array( strtotime( 'today' ) + 4 * 86400, 'viglet_turing_expire', array( 42 ) ) ), $scheduled );

		// The filter has the last word, for rules no field can say.
		Filters\expectApplied( 'viglet_turing_should_index' )->once()->andReturn( false );
		$this->assertFalse( $indexer->should_index( $this->post ) );
	}

	/**
	 * T1295: a date-time with no offset is the site's wall clock; a date stays a day, and
	 * offsets and timestamps keep the moment they name.
	 */
	public function test_a_wall_clock_date_is_read_in_the_site_timezone(): void {
		Functions\when( 'wp_timezone' )->justReturn( new \DateTimeZone( 'America/Sao_Paulo' ) );
		$this->store(
			array(
				array(
					'source' => 'meta:start',
					'field'  => 'start',
					'type'   => 'DATE',
				),
			)
		);
		$shapes = array(
			'2026-11-20T19:00'          => '2026-11-20T22:00:00Z',
			'2026-11-20 19:00:30'       => '2026-11-20T22:00:30Z',
			// T1303: a time on exactly midnight UTC is stored a second later, so it is not a day.
			'2026-11-20T21:00'          => '2026-11-21T00:00:01Z',
			'2026-11-20'                => '2026-11-20T00:00:00Z',
			'20261120'                  => '2026-11-20T00:00:00Z',
			'2026-11-20T19:00:00-05:00' => '2026-11-21T00:00:01Z',
			'2026-11-20T19:00:00Z'      => '2026-11-20T19:00:00Z',
			'1795464000'                => gmdate( 'Y-m-d\TH:i:s\Z', 1795464000 ),
		);
		foreach ( $shapes as $stored => $indexed ) {
			$this->meta = array( 'start' => $stored );
			$this->assertSame( array( 'start' => $indexed ), $this->mapping()->values( $this->post ), $stored );
		}
	}

	/**
	 * T1295: an expiry with a time leaves at that local time; one at 21h in UTC-3 (exactly
	 * midnight UTC) is still a time, not a day lasting until the next one ends.
	 */
	public function test_an_expiry_with_a_time_leaves_at_that_local_time(): void {
		Functions\when( 'wp_timezone' )->justReturn( new \DateTimeZone( 'America/Sao_Paulo' ) );
		$this->options[ Viglet_Turing_Mapping::OPTION ] = array(
			'evento' => array(
				'fields'  => array(
					array(
						'source' => 'meta:prazo',
						'field'  => 'deadline',
						'type'   => 'DATE',
					),
				),
				'expires' => 'deadline',
			),
		);

		$this->meta['prazo'] = '2026-11-20T18:00';
		$this->assertSame( strtotime( '2026-11-20T21:00:00Z' ), $this->mapping()->expiry( $this->post ) );

		$this->meta['prazo'] = '2026-11-20T21:00';
		$this->assertSame( strtotime( '2026-11-21T00:00:01Z' ), $this->mapping()->expiry( $this->post ) );

		$this->meta['prazo'] = '2026-11-20';
		$this->assertSame( strtotime( '2026-11-21T03:00:00Z' ), $this->mapping()->expiry( $this->post ), 'the last day lasts to its local end' );
	}

	public function test_with_nothing_stored_a_public_custom_taxonomy_is_a_facet(): void {
		Functions\when( 'get_object_taxonomies' )->justReturn(
			array(
				(object) array(
					'name'   => 'area',
					'label'  => 'Areas',
					'public' => true,
				),
				(object) array(
					'name'   => 'category',
					'label'  => 'Categories',
					'public' => true,
				),
				(object) array(
					'name'   => 'internal',
					'label'  => 'Internal',
					'public' => false,
				),
			)
		);

		$fields = $this->mapping()->all()['evento']['fields'];

		$this->assertCount( 1, $fields );
		$this->assertSame( 'taxonomy:area', $fields[0]['source'] );
		$this->assertTrue( $fields[0]['multi'] );
		$this->assertTrue( $fields[0]['facet'] );
		$this->assertSame( 'Areas', $fields[0]['facet_label'] );
	}

	public function test_the_manifest_declares_each_field_once_with_its_facet_label_and_weight(): void {
		$this->options[ Viglet_Turing_Mapping::OPTION ] = array(
			'post'   => array(
				'fields' => array(
					array(
						'source'      => 'taxonomy:area',
						'field'       => 'area',
						'type'        => 'STRING',
						'multi'       => true,
						'facet'       => true,
						'facet_label' => 'Área',
						'weight'      => 5,
					),
				),
			),
			'evento' => array(
				'fields' => array(
					array(
						'source' => 'meta:area',
						'field'  => 'area',
						'type'   => 'TEXT',
					),
				),
			),
		);

		$this->assertSame(
			array(
				'name'           => 'Sample Site',
				'locales'        => array( 'pt_BR' ),
				'fields'         => array(
					array(
						'name'        => 'site_key',
						'type'        => 'STRING',
						'mandatory'   => false,
						'multiValued' => false,
						'facet'       => true,
						'facetName'   => array( 'pt_BR' => 'Site' ),
					),
					array(
						'name'        => 'author',
						'type'        => 'STRING',
						'mandatory'   => false,
						'multiValued' => true,
						'facet'       => true,
						'facetName'   => array( 'pt_BR' => 'Author' ),
					),
					array(
						'name'        => 'sticky',
						'type'        => 'STRING',
						'mandatory'   => false,
						'multiValued' => false,
						'facet'       => false,
					),
					array(
						'name'        => 'crumb',
						'type'        => 'STRING',
						'mandatory'   => false,
						'multiValued' => true,
						'facet'       => false,
					),
					array(
						'name'         => 'area',
						'type'         => 'STRING',
						'mandatory'    => false,
						'multiValued'  => true,
						'facet'        => true,
						'facetName'    => array( 'pt_BR' => 'Área' ),
						'searchWeight' => 5.0,
					),
				),
				'migrations'     => array(
					array(
						'field'  => 'author',
						'action' => 'RECREATE',
					),
				),
				// Turing T1296: a field turned off or relabelled converges, not only a new one.
				'convergeFields' => true,
				// Turing T1330: the site's own days, for "hoje" and "amanhã".
				'timeZone'       => 'UTC',
			),
			$this->mapping()->manifest()
		);
	}

	public function test_a_date_or_number_field_with_ranges_declares_a_range_facet(): void {
		$this->store(
			array(
				array(
					'source'      => 'meta:start_date',
					'field'       => 'start_date',
					'type'        => 'DATE',
					'facet_label' => 'Date',
					'range'       => true,
				),
				array(
					'source' => 'meta:seats',
					'field'  => 'seats',
					'type'   => 'INT',
					'range'  => true,
					'ranges' => array(
						array(
							'label' => 'Small',
							'from'  => '0',
							'to'    => '20',
						),
						array(
							'from' => '20',
							'to'   => '50.5',
						),
						array( 'from' => '50' ),
						array( 'label' => 'Unbounded' ),
						array(
							'label' => 'Small',
							'to'    => '5',
						),
					),
				),
				array(
					'source' => 'meta:title_alt',
					'field'  => 'title_alt',
					'type'   => 'STRING',
					'range'  => true,
					'ranges' => array( array( 'from' => 1 ) ),
				),
			)
		);

		$facets = $this->mapping()->manifest()['customFacets'];

		$this->assertSame( array( 'start_date_range', 'seats_range' ), array_column( $facets, 'name' ) );
		$this->assertSame( 'start_date', $facets[0]['field'] );
		$this->assertSame( array( 'pt_BR' => 'Date' ), $facets[0]['label'] );
		$this->assertSame(
			array(
				'label'          => 'Last 7 days',
				'rangeStartDate' => 'NOW-7DAYS',
				'rangeEndDate'   => 'NOW',
			),
			$facets[0]['items'][1]
		);
		$this->assertSame(
			array(
				'label'        => 'Before this year',
				'rangeEndDate' => 'NOW/YEAR',
			),
			$facets[0]['items'][4]
		);
		// A range with no bound is dropped, one with no label is named after its bounds, and a
		// label already taken keeps the first range that had it.
		$this->assertSame(
			array(
				array(
					'label'      => 'Small',
					'rangeStart' => 0,
					'rangeEnd'   => 20,
				),
				array(
					'label'      => '20 – 50.5',
					'rangeStart' => 20,
					'rangeEnd'   => 50.5,
				),
				array(
					'label'      => '50 or more',
					'rangeStart' => 50,
				),
			),
			$facets[1]['items']
		);
		$this->assertSame( 'seats', $facets[1]['defaultLabel'] );
	}

	/**
	 * A date's periods are a set to choose (D307): an agenda's look forward from today, and a
	 * field's own keep only bounds in Turing's date math, a label each.
	 */
	public function test_a_date_range_facet_takes_the_agenda_or_its_own_periods(): void {
		$this->store(
			array(
				array(
					'source'  => 'meta:inicio',
					'field'   => 'event_start',
					'type'    => 'DATE',
					'range'   => true,
					'periods' => 'agenda',
				),
				array(
					'source'  => 'meta:prazo',
					'field'   => 'deadline',
					'type'    => 'DATE',
					'range'   => true,
					'periods' => 'custom',
					'ranges'  => array(
						array(
							'label' => 'Closing soon',
							'from'  => 'now/day',
							'to'    => 'NOW/DAY+3DAYS',
						),
						array(
							'label' => 'Bad bound',
							'from'  => 'tomorrow',
						),
						array( 'from' => 'NOW' ),
						array(
							'label' => 'Open',
							'from'  => '2026-12-01',
						),
					),
				),
				array(
					'source'  => 'meta:seats',
					'field'   => 'seats',
					'type'    => 'INT',
					'periods' => 'agenda',
				),
			)
		);

		$facets = $this->mapping()->manifest()['customFacets'];

		$this->assertSame( array( 'Today', 'Next 7 days', 'This month', 'Upcoming', 'Past' ), array_column( $facets[0]['items'], 'label' ) );
		$this->assertSame(
			array(
				'label'          => 'Next 7 days',
				'rangeStartDate' => 'NOW/DAY',
				'rangeEndDate'   => 'NOW/DAY+7DAYS-1SECOND',
			),
			$facets[0]['items'][1]
		);
		$this->assertSame(
			array(
				array(
					'label'          => 'Closing soon',
					'rangeStartDate' => 'NOW/DAY',
					'rangeEndDate'   => 'NOW/DAY+3DAYS',
				),
				array(
					'label'          => 'Open',
					'rangeStartDate' => '2026-12-01',
				),
			),
			$facets[1]['items']
		);
		$fields = $this->mapping()->all()['evento']['fields'];
		$this->assertSame( 'past', $fields[2]['periods'], 'only a date has periods' );
	}

	/**
	 * A date's range facet can end on another DATE field of its type (T1356), sent as Turing's
	 * `endField` (T1224), so a running exhibition is on Today and not under Past. An end field
	 * the type does not map as a DATE, the field itself, or one without a range is dropped.
	 */
	public function test_a_date_range_facet_sends_its_end_field_as_a_span(): void {
		$this->store(
			array(
				array(
					'source'    => 'meta:inicio',
					'field'     => 'evento_inicio',
					'type'      => 'DATE',
					'range'     => true,
					'periods'   => 'agenda',
					'range_end' => 'evento_ate',
				),
				array(
					'source' => 'meta:ate',
					'field'  => 'evento_ate',
					'type'   => 'DATE',
				),
				array(
					'source'    => 'meta:abertura',
					'field'     => 'abertura',
					'type'      => 'DATE',
					'range'     => true,
					'range_end' => 'seats',
				),
				array(
					'source'    => 'meta:prazo',
					'field'     => 'prazo',
					'type'      => 'DATE',
					'range'     => true,
					'range_end' => 'prazo',
				),
				array(
					'source'    => 'meta:fim',
					'field'     => 'fim',
					'type'      => 'DATE',
					'range_end' => 'evento_ate',
				),
				array(
					'source'    => 'meta:seats',
					'field'     => 'seats',
					'type'      => 'INT',
					'range'     => true,
					'ranges'    => array( array( 'from' => 1 ) ),
					'range_end' => 'evento_ate',
				),
			)
		);

		$facets = array_column( $this->mapping()->manifest()['customFacets'], null, 'field' );

		$this->assertSame( 'evento_ate', $facets['evento_inicio']['endField'] );
		$this->assertSame( array( 'Today', 'Next 7 days', 'This month', 'Upcoming', 'Past' ), array_column( $facets['evento_inicio']['items'], 'label' ) );
		$this->assertArrayNotHasKey( 'endField', $facets['abertura'], 'an end field must be a DATE the type maps' );
		$this->assertArrayNotHasKey( 'endField', $facets['prazo'], 'a field cannot end on itself' );
		$this->assertArrayNotHasKey( 'endField', $facets['seats'], 'only a date spans' );

		$fields = array_column( $this->mapping()->all()['evento']['fields'], 'range_end', 'field' );
		$this->assertSame( '', $fields['fim'], 'a field without a range keeps no end' );
		$this->assertSame( '', $fields['seats'] );
	}

	public function test_without_a_range_the_manifest_declares_no_custom_facet(): void {
		$this->store(
			array(
				array(
					'source' => 'meta:seats',
					'field'  => 'seats',
					'type'   => 'INT',
					'ranges' => array( array( 'from' => 1 ) ),
				),
				array(
					'source' => 'meta:size',
					'field'  => 'size',
					'type'   => 'INT',
					'range'  => true,
				),
			)
		);

		$this->assertArrayNotHasKey( 'customFacets', $this->mapping()->manifest() );
	}

	public function test_provisioning_posts_the_manifest_once_until_it_changes(): void {
		$this->store(
			array(
				array(
					'source' => 'meta:seats',
					'field'  => 'seats',
					'type'   => 'INT',
				),
			)
		);
		$client = new Viglet_Turing_API_Client( $this->settings() );

		$first  = $this->mapping()->provision( $client );
		$second = $this->mapping()->provision( $client );

		$this->assertTrue( $first['sent'] );
		$this->assertFalse( $second['sent'] );
		$this->assertCount( 1, $this->requests );
		$this->assertSame( 'https://turing.example.org/api/sn/manifest', $this->requests[0][0] );
		$this->assertSame( array( 'site_key', 'author', 'sticky', 'crumb', 'seats' ), array_column( $this->body()['fields'], 'name' ) );

		$this->mapping()->provision( $client, true );
		$this->assertCount( 2, $this->requests );
	}

	/**
	 * A range facet the mapping stops declaring is retired on Turing (T1357), so search never
	 * shows two "When" facets: one whose field lost its range, and one whose field left the
	 * mapping, which only the record of the last provisioning still knows.
	 */
	public function test_a_range_facet_the_mapping_drops_is_retired(): void {
		$start  = array(
			'source' => 'meta:inicio',
			'field'  => 'evento_inicio',
			'type'   => 'DATE',
		);
		$end    = array(
			'source' => 'meta:ate',
			'field'  => 'evento_ate',
			'type'   => 'DATE',
		);
		$ranged = array(
			'range'       => true,
			'periods'     => 'agenda',
			'facet_label' => 'Quando',
		);
		$client = new Viglet_Turing_API_Client( $this->settings() );

		$this->store( array( $start + $ranged, $end ) );
		$this->mapping()->provision( $client );
		$this->assertSame(
			array(
				array(
					'field' => 'evento_ate',
					'name'  => 'evento_ate_range',
				),
			),
			$this->body( 0 )['retiredCustomFacets']
		);
		$this->assertSame( array( 'evento_inicio' ), $this->options[ Viglet_Turing_Mapping::PROVISIONED_OPTION ]['range_facets'] );

		$this->store( array( $start, $end + $ranged ) );
		$this->mapping()->provision( $client );
		$this->assertSame( array( 'evento_ate_range' ), array_column( $this->body( 1 )['customFacets'], 'name' ) );
		$this->assertSame( array( 'evento_inicio_range' ), array_column( $this->body( 1 )['retiredCustomFacets'], 'name' ) );

		$this->store( array( $start ) );
		$this->mapping()->provision( $client );
		$this->assertArrayNotHasKey( 'customFacets', $this->body( 2 ) );
		$this->assertSame( array( 'evento_ate_range', 'evento_inicio_range' ), array_column( $this->body( 2 )['retiredCustomFacets'], 'name' ) );
		$this->assertSame( array(), $this->options[ Viglet_Turing_Mapping::PROVISIONED_OPTION ]['range_facets'] );
	}

	public function test_a_refused_manifest_is_recorded_and_sent_again_next_time(): void {
		$this->status = 409;
		$this->store(
			array(
				array(
					'source' => 'meta:seats',
					'field'  => 'seats',
					'type'   => 'INT',
				),
			)
		);
		$client = new Viglet_Turing_API_Client( $this->settings() );

		$result = $this->mapping()->provision( $client );

		$this->assertFalse( $result['success'] );
		$this->assertStringContainsString( 'type', $result['message'] );
		$this->assertNotSame( '', $this->options[ Viglet_Turing_Mapping::PROVISIONED_OPTION ]['error'] );

		$this->mapping()->provision( $client );
		$this->assertCount( 2, $this->requests );
	}

	public function test_the_built_in_fields_are_provisioned_even_with_no_mapped_field(): void {
		$result = $this->mapping()->provision( new Viglet_Turing_API_Client( $this->settings() ) );

		$this->assertTrue( $result['sent'] );
		$this->assertSame( array( 'site_key', 'author', 'sticky', 'crumb' ), array_column( $this->body()['fields'], 'name' ) );
	}

	public function test_author_is_declared_as_the_archive_sources_declare_it(): void {
		// D326: a post and an OAI-PMH or DSpace record share one author facet on one SN site, so
		// the plugin declares Turing's `author` with several values, and takes a site an older
		// plugin left single-valued there through a declared migration.
		$manifest = $this->mapping()->manifest();
		$author   = array_values( array_filter( $manifest['fields'], static fn ( $f ) => 'author' === $f['name'] ) );

		$this->assertTrue( $author[0]['multiValued'] );
		$this->assertTrue( $author[0]['facet'] );
		$this->assertSame( array( 'author' ), array_column( $manifest['migrations'], 'field' ) );
	}

	/**
	 * Turing's answer to a manifest, naming the fields it recreated (T1464).
	 *
	 * @param string[] $migrated The fields recreated.
	 */
	private function answer_migrated( array $migrated ): void {
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) use ( $migrated ) {
				$this->requests[] = array( $url, $args );
				return array(
					'response' => array( 'code' => 200 ),
					'body'     => json_encode( array( 'fieldsMigrated' => $migrated ) ),
				);
			}
		);
		Functions\stubs(
			array(
				'wp_cache_delete'          => true,
				'delete_option'            => true,
				'wp_next_scheduled'        => false,
				'wp_schedule_single_event' => true,
			)
		);
	}

	public function test_a_field_the_mapping_splits_or_retypes_is_recreated_and_its_posts_sent_again(): void {
		$authors = array(
			'source' => 'meta:autores',
			'field'  => 'livro_autores',
			'type'   => 'STRING',
			'facet'  => true,
		);
		$seats   = array(
			'source' => 'meta:seats',
			'field'  => 'seats',
			'type'   => 'INT',
		);
		$client  = new Viglet_Turing_API_Client( $this->settings() );
		$this->store( array( $authors, $seats ) );
		$this->mapping()->provision( $client );
		$this->assertSame( array( 'author' ), array_column( $this->body( 0 )['migrations'], 'field' ) );

		// The mapping splits the names into several values and widens the number.
		$this->store(
			array(
				$authors + array( 'separator' => array( ';' ) ),
				array( 'type' => 'LONG' ) + $seats,
			)
		);
		$this->answer_migrated( array( 'livro_autores', 'seats' ) );
		\WP_Query::$ids = array( 42, 43 );
		$this->mapping()->provision( $client );

		$this->assertSame( array( 'author', 'livro_autores', 'seats' ), array_column( $this->body( 1 )['migrations'], 'field' ) );
		$this->assertSame( array( 'RECREATE' ), array_unique( array_column( $this->body( 1 )['migrations'], 'action' ) ) );
		$this->assertSame( array( 'evento' ), \WP_Query::$last_args['post_type'], 'only the type that maps the fields' );
		$this->assertSame( array( 42, 43 ), array_keys( $this->options[ \Viglet_Turing_Queue::OPTION ] ) );
		$this->assertSame( 'index', $this->options[ \Viglet_Turing_Queue::OPTION ][42]['action'] );

		// Once Turing took them, the same mapping is the site as it is: nothing to send or migrate.
		$this->mapping()->provision( $client );
		$this->assertCount( 2, $this->requests );
		$this->assertSame( array( 'author' ), array_column( $this->mapping()->manifest()['migrations'], 'field' ) );
	}

	public function test_a_field_the_mapping_did_not_change_is_never_recreated(): void {
		// On an SN site shared with other sources (D326) a live field that differs from the mapping
		// may be another source's: neither a field the plugin never provisioned nor one it sends
		// as before is migrated, whatever Turing holds.
		$this->options[ Viglet_Turing_Mapping::PROVISIONED_OPTION ] = array(
			'hash'   => 'older',
			'error'  => 'refused',
			'fields' => array(
				'seats' => array(
					'type'        => 'INT',
					'multiValued' => false,
				),
			),
		);
		$this->store(
			array(
				array(
					'source' => 'meta:seats',
					'field'  => 'seats',
					'type'   => 'INT',
				),
				array(
					'source' => 'meta:autores',
					'field'  => 'livro_autores',
					'type'   => 'STRING',
					'multi'  => true,
				),
			)
		);

		$this->assertSame( array( 'author' ), array_column( $this->mapping()->manifest()['migrations'], 'field' ) );
	}

	public function test_a_refused_migration_is_declared_again(): void {
		$seats  = array(
			'source' => 'meta:seats',
			'field'  => 'seats',
			'type'   => 'INT',
		);
		$client = new Viglet_Turing_API_Client( $this->settings() );
		$this->store( array( $seats ) );
		$this->mapping()->provision( $client );

		$this->status = 409;
		$this->store( array( array( 'type' => 'DOUBLE' ) + $seats ) );
		$this->mapping()->provision( $client );
		$this->mapping()->provision( $client );

		$this->assertCount( 3, $this->requests );
		$this->assertSame( array( 'author', 'seats' ), array_column( $this->body( 2 )['migrations'], 'field' ) );
		$this->assertSame( 'INT', $this->options[ Viglet_Turing_Mapping::PROVISIONED_OPTION ]['fields']['seats']['type'] );
	}

	public function test_the_plan_says_which_field_the_next_send_recreates(): void {
		Functions\when( 'wp_remote_request' )->justReturn(
			array(
				'response' => array( 'code' => 200 ),
				'body'     => json_encode(
					array(
						'breakingChanges' => array(
							array(
								'field'             => 'livro_autores',
								'attribute'         => 'multiValued',
								'liveValue'         => 'false',
								'manifestValue'     => 'true',
								'migrationDeclared' => true,
							),
						),
					)
				),
			)
		);

		$status = $this->mapping()->field_status( new Viglet_Turing_API_Client( $this->settings() ) );

		$this->assertSame( 'recreate', $status['livro_autores']['status'] );
	}

	public function test_the_plan_says_where_each_field_stands(): void {
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) {
				$this->requests[] = array( $url, $args );
				return array(
					'response' => array( 'code' => 200 ),
					'body'     => json_encode(
						array(
							'fieldsUnchanged' => array( 'site_key' ),
							'fieldsToAdd'     => array( 'seats' ),
							'breakingChanges' => array(
								array(
									'field'         => 'area',
									'attribute'     => 'type',
									'liveValue'     => 'TEXT',
									'manifestValue' => 'STRING',
								),
							),
						)
					),
				);
			}
		);

		$status = $this->mapping()->field_status( new Viglet_Turing_API_Client( $this->settings() ) );

		$this->assertStringEndsWith( '/api/sn/manifest/plan', $this->requests[0][0] );
		$this->assertSame( 'provisioned', $status['site_key']['status'] );
		$this->assertSame( 'pending', $status['seats']['status'] );
		$this->assertSame( 'conflict', $status['area']['status'] );
		$this->assertSame( 'type is TEXT in Viglet Turing, STRING here', $status['area']['detail'] );
	}

	public function test_the_manifest_turns_generative_ai_on_only_when_the_setting_does(): void {
		$this->assertArrayNotHasKey( 'genAi', $this->mapping()->manifest() );

		$manifest = ( new Viglet_Turing_Mapping( $this->settings( array( 'generative_ai' => 1 ) ) ) )->manifest();

		$this->assertEquals( new \stdClass(), $manifest['genAi'], 'no agent named: the site keeps the one it has' );
		$this->assertSame( '{}', wp_json_encode( $manifest['genAi'] ) );
	}

	public function test_turning_generative_ai_on_sends_the_manifest_again(): void {
		$client = new Viglet_Turing_API_Client( $this->settings() );
		$this->mapping()->provision( $client );
		( new Viglet_Turing_Mapping( $this->settings( array( 'generative_ai' => 1 ) ) ) )->provision( $client );

		$this->assertCount( 2, $this->requests );
		$this->assertStringContainsString( '"genAi":{}', $this->requests[1][1]['body'] );
	}

	public function test_the_plan_says_whether_the_site_s_generative_ai_changes(): void {
		Functions\when( 'wp_remote_request' )->justReturn(
			array(
				'response' => array( 'code' => 200 ),
				'body'     => '{"fieldsUnchanged":["site_key"],"genAiToChange":true}',
			)
		);

		$plan = $this->mapping()->plan_status( new Viglet_Turing_API_Client( $this->settings() ) );

		$this->assertTrue( $plan['genai_to_change'] );
		$this->assertSame( 'provisioned', $plan['fields']['site_key']['status'] );
	}

	public function test_an_excluded_type_or_post_is_not_indexed(): void {
		$indexer = new Viglet_Turing_Indexer( $this->settings() );
		$this->assertTrue( $indexer->should_index( $this->post ) );

		$this->meta[ Viglet_Turing_Mapping::EXCLUDE_META ] = '1';
		$this->assertFalse( $indexer->should_index( $this->post ) );

		$this->meta = array();
		$this->store( array(), true );
		$this->assertFalse( ( new Viglet_Turing_Indexer( $this->settings() ) )->should_index( $this->post ) );
	}

	public function test_the_document_carries_the_mapped_fields_and_passes_through_the_filter(): void {
		$this->store(
			array(
				array(
					'source' => 'taxonomy:area',
					'field'  => 'area',
					'type'   => 'STRING',
					'multi'  => true,
				),
			)
		);
		Filters\expectApplied( 'viglet_turing_document' )->once()->andReturnUsing(
			static fn ( $attributes ) => array_merge( $attributes, array( 'origin' => 'theme' ) )
		);

		$item = ( new Viglet_Turing_Indexer( $this->settings() ) )->build_create_item( $this->post );

		$this->assertSame( array( 'Culture', 'Education' ), $item['attributes']['area'] );
		$this->assertSame( 'theme', $item['attributes']['origin'] );
	}

	public function test_hidden_ui_text_is_stripped_from_the_body(): void {
		$html = '<p>Visible <span class="screen-reader-text">opens in a new tab</span>text.</p>'
			. '<div hidden>Draft note</div><span aria-hidden="true">★</span>'
			. '<button>Share</button><svg><title>Icon</title></svg><p>Ção</p>';

		$this->assertSame(
			'Visible text.Ção',
			strip_tags( Viglet_Turing_Indexer::strip_non_content( $html ) )
		);
	}
}
