<?php
/**
 * Search tuning writes only what is its own to Turing, and applies synonyms once written.
 *
 * @package Viglet_Turing
 */

namespace Viglet\Turing\Tests;

use Brain\Monkey\Functions;
use Viglet_Turing_Tuning;
use WP_Error;

final class TuningTest extends PluginTestCase {

	protected function setUp(): void {
		parent::setUp();

		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) {
				$this->requests[] = array( $url, $args );
				$path             = (string) parse_url( $url, PHP_URL_PATH );
				$bodies           = array(
					'/api/sn'                       => array(
						array(
							'id'   => 'other',
							'name' => 'Another',
						),
						array(
							'id'   => 's1',
							'name' => 'sample site',
						),
					),
					'/api/sn/s1/synonym/operator'   => array(
						'id'   => 'operator',
						'name' => 'set in the console',
					),
					'/api/sn/s1/synonym/ours'       => array(
						'id'   => 'ours',
						'name' => 'WordPress: lecture, talk',
					),
					'/api/sn/s1/ranking-expression' => array(
						array(
							'id'   => 'old',
							'name' => 'WordPress: newer first',
						),
						array(
							'id'   => 'operator',
							'name' => 'set in the console',
						),
					),
					'/api/sn/s1/synonym/mine'       => array(
						array( 'terms' => array( 'workshop', 'workshop*' ) ),
						array( 'terms' => array( 'work', 'workshop' ) ),
						array( 'terms' => array( 'lecture', 'talk' ) ),
						array( 'terms' => array( 'talk' ) ),
					),
				);
				return array(
					'response' => array( 'code' => 200 ),
					'body'     => json_encode( $bodies[ $path ] ?? array( 'ok' => true ) ),
				);
			}
		);
	}

	private function calls(): array {
		return array_map( static fn ( $r ) => $r[1]['method'] . ' ' . parse_url( $r[0], PHP_URL_PATH ), $this->requests );
	}

	public function test_a_synonym_is_named_as_the_plugins_and_applied_to_the_engine(): void {
		$result = ( new Viglet_Turing_Tuning( $this->settings() ) )->add_synonym( array( ' lecture ', 'talk', 'talk', '' ) );

		$this->assertTrue( $result );
		$this->assertSame(
			array( 'GET /api/sn', 'POST /api/sn/s1/synonym', 'POST /api/sn/s1/synonym/apply' ),
			$this->calls(),
			'the site is found by name, case aside'
		);
		$this->assertSame(
			array(
				'name'     => 'WordPress: lecture, talk',
				'type'     => 'REGULAR',
				'language' => 'pt_BR',
				'terms'    => array( 'lecture', 'talk' ),
				'enabled'  => true,
			),
			$this->body( 1 )
		);
	}

	/**
	 * Turing T1467: a group of long phrases is saved whole in its terms, under a name cut at a
	 * word to fit Turing's 100-character column, still the plugin's by its prefix.
	 */
	public function test_a_group_of_long_phrases_gets_a_name_that_fits_and_keeps_every_term(): void {
		$terms = array(
			'acronym',
			'the full name of the institution in many words',
			'the institution',
			'the foundation the institution was before its name changed',
		);

		$this->assertTrue( ( new Viglet_Turing_Tuning( $this->settings() ) )->add_synonym( $terms ) );

		$body = $this->body( 1 );
		$this->assertSame( $terms, $body['terms'] );
		$this->assertLessThanOrEqual( 100, mb_strlen( $body['name'] ) );
		$this->assertStringStartsWith( Viglet_Turing_Tuning::PREFIX . 'acronym, the full name', $body['name'] );
		$this->assertStringEndsWith( '…', $body['name'] );
		// Cut between words: what the name keeps of the joined terms is followed there by a space or a comma.
		$kept = mb_substr( $body['name'], mb_strlen( Viglet_Turing_Tuning::PREFIX ), -1 );
		$this->assertContains( mb_substr( implode( ', ', $terms ), mb_strlen( $kept ), 1 ), array( ' ', ',' ) );
	}

	public function test_a_derived_name_fits_each_kinds_column(): void {
		$query = 'where can I find the opening hours of the library on weekends';

		$this->assertSame( 'WordPress: short', Viglet_Turing_Tuning::name( 'short', 'spotlight' ) );
		$this->assertSame( 'WordPress: where can I find the opening hours of…', Viglet_Turing_Tuning::name( $query, 'spotlight' ) );
		$this->assertLessThanOrEqual( 50, mb_strlen( Viglet_Turing_Tuning::name( $query, 'spotlight' ) ) );
		$this->assertLessThanOrEqual( 50, mb_strlen( Viglet_Turing_Tuning::name( str_repeat( 'x', 80 ), 'ranking-expression' ) ) );
	}

	/**
	 * The posts a spotlight may name: 1 public, 2 a draft, 3 behind a password, 4 a shortcut
	 * (a non-public type the site indexes) whose document points outside the site (T1372),
	 * 5 a shortcut whose document holds no web address.
	 */
	private function spotlight_posts(): void {
		$posts = array(
			1 => array( 'post_title' => 'Public' ),
			2 => array(
				'post_title'  => 'Draft',
				'post_status' => 'draft',
			),
			3 => array(
				'post_title'    => 'Protected',
				'post_password' => 'secret',
			),
			4 => array(
				'post_title' => 'Graduação',
				'post_type'  => 'atalho',
			),
			5 => array(
				'post_title' => 'Broken',
				'post_type'  => 'atalho',
			),
		);
		$posts = array_map( static fn ( $id, $fields ) => new \WP_Post( array( 'ID' => $id ) + $fields ), array_keys( $posts ), $posts );
		$posts = array_combine( array_column( $posts, 'ID' ), $posts );
		Functions\when( 'get_post' )->alias( static fn ( $id ) => $posts[ $id ] ?? null );
		// The shortcut type is in search though WordPress does not show it.
		Functions\when( 'viglet_turing_get_indexable_types' )->justReturn( array( 'post', 'page', 'atalho' ) );
		Functions\when( 'is_post_publicly_viewable' )->alias( static fn ( $post ) => 'post' === $post->post_type );
		Functions\when( 'get_the_title' )->alias( static fn ( $post ) => $post->post_title );
		Functions\when( 'get_the_excerpt' )->justReturn( 'An excerpt' );
		Functions\when( 'wp_strip_all_tags' )->returnArg();
		Functions\when( 'get_permalink' )->alias( static fn ( $id ) => 'https://example.com/?p=' . ( $id instanceof \WP_Post ? $id->ID : $id ) );
		Functions\stubs(
			array(
				'wp_is_post_revision'        => false,
				'get_post_meta'              => '',
				'strip_shortcodes'           => static fn ( $text ) => $text,
				'wp_trim_words'              => static fn ( $text ) => $text,
				'get_the_author_meta'        => 'Ana',
				'get_post_time'              => '2026-10-01T09:00:00+00:00',
				'get_post_modified_time'     => '2026-10-02T09:00:00+00:00',
				'get_bloginfo'               => 'Institutional',
				'get_the_post_thumbnail_url' => false,
				'wp_get_post_categories'     => array(),
				'wp_get_post_tags'           => array(),
				'is_multisite'               => false,
			)
		);
		// What the theme's filter does to a shortcut's document: its address is the destination.
		\Brain\Monkey\Filters\expectApplied( 'viglet_turing_document' )->zeroOrMoreTimes()->andReturnUsing(
			static function ( array $document, \WP_Post $post ): array {
				$document['url'] = array(
					4 => 'https://vestibular.example.org/',
					5 => 'javascript:alert(1)',
				)[ $post->ID ] ?? $document['url'];
				return $document;
			}
		);
	}

	public function test_a_spotlight_promotes_only_posts_a_visitor_can_open(): void {
		$this->spotlight_posts();

		$result = ( new Viglet_Turing_Tuning( $this->settings() ) )->add_spotlight( 'workshop', array( 2, 3, 5, 1 ) );

		$this->assertTrue( $result );
		$this->assertSame( array( 'GET /api/sn', 'POST /api/sn/s1/spotlight' ), $this->calls() );
		$documents = $this->body( 1 )['turSNSiteSpotlightDocuments'];
		$this->assertSame( array( 'Public' ), array_column( $documents, 'title' ), 'a draft, a protected post and one with no web address never reach the search' );
		$this->assertSame( 1, $documents[0]['position'] );
		$this->assertSame( 'https://example.com/?p=1', $documents[0]['link'] );
	}

	/**
	 * The WordPress.org review of 26 Nov 2026: a promoted result needs a post a visitor can
	 * open, so a shortcut WordPress does not show is never pinned, even though the site indexes
	 * it and its document points at a web address.
	 */
	public function test_a_spotlight_never_pins_a_post_type_wordpress_does_not_show(): void {
		$this->spotlight_posts();

		$result = ( new Viglet_Turing_Tuning( $this->settings() ) )->add_spotlight( 'graduação', array( 4 ) );

		$this->assertInstanceOf( WP_Error::class, $result );
		$this->assertSame( array(), $this->calls() );
		// T1419: the refusal names the post, its type and the way to let that type in.
		$this->assertStringContainsString( 'post 4', $result->get_error_message() );
		$this->assertStringContainsString( 'atalho', $result->get_error_message() );
		$this->assertStringContainsString( 'viglet_turing_spotlight_pinnable', $result->get_error_message() );
	}

	/**
	 * T1419: a site whose shortcut type is meant for visitors says so through the filter, and
	 * the shortcut is pinned where its document points; one with no web address still is not.
	 */
	public function test_a_site_lets_a_shortcut_type_in_and_it_is_pinned_at_its_destination(): void {
		$this->spotlight_posts();
		\Brain\Monkey\Filters\expectApplied( 'viglet_turing_spotlight_pinnable' )->zeroOrMoreTimes()->andReturnUsing(
			static fn ( bool $pinnable, \WP_Post $post ): bool => $pinnable || 'atalho' === $post->post_type
		);

		$result = ( new Viglet_Turing_Tuning( $this->settings() ) )->add_spotlight( 'graduação', array( 5, 4 ) );

		$this->assertTrue( $result );
		$documents = $this->body( 1 )['turSNSiteSpotlightDocuments'];
		$this->assertSame( array( 'Graduação' ), array_column( $documents, 'title' ) );
		$this->assertSame( 'https://vestibular.example.org/', $documents[0]['link'] );
	}

	public function test_a_spotlight_of_no_public_post_sends_nothing(): void {
		$this->spotlight_posts();

		$result = ( new Viglet_Turing_Tuning( $this->settings() ) )->add_spotlight( 'workshop', array( 2, 3, 99 ) );

		$this->assertInstanceOf( WP_Error::class, $result );
		$this->assertSame( array(), $this->calls() );
		$message = $result->get_error_message();
		$this->assertStringContainsString( 'post 2, not published in search', $message );
		$this->assertStringContainsString( 'post 3, behind a password', $message );
		$this->assertStringContainsString( 'post 99, no such post', $message );
	}

	/**
	 * Turing T1438: a PDF in search, an attachment never published as a post, is promoted at
	 * its file, titled and typed as its document in search, with its caption as excerpt.
	 *
	 * @return string The file standing for the PDF, to delete.
	 */
	private function spotlight_pdf( int $parent_status_id = 1 ): string {
		$this->spotlight_posts();
		$file = (string) tempnam( sys_get_temp_dir(), 'pdf' );
		file_put_contents( $file, '%PDF-1.4 handbook' );
		$posts = array(
			1  => new \WP_Post(
				array(
					'ID'          => 1,
					'post_title'  => 'Public',
					'post_status' => 1 === $parent_status_id ? 'publish' : 'draft',
				)
			),
			20 => new \WP_Post(
				array(
					'ID'             => 20,
					'post_type'      => 'attachment',
					'post_status'    => 'inherit',
					'post_mime_type' => 'application/pdf',
					'post_parent'    => 1,
					'post_title'     => 'Student handbook',
					'post_excerpt'   => 'Rules and <b>dates</b> for the year.',
				)
			),
		);
		Functions\when( 'get_post' )->alias( static fn ( $id ) => $posts[ (int) $id ] ?? null );
		Functions\when( 'get_attached_file' )->justReturn( $file );
		Functions\when( 'wp_get_attachment_url' )->justReturn( 'https://example.com/wp-content/uploads/handbook.pdf' );
		Functions\when( 'wp_strip_all_tags' )->alias( static fn ( $text ) => strip_tags( (string) $text ) );
		Functions\when( 'is_post_publicly_viewable' )->alias( static fn ( $post ) => in_array( $post->post_type, array( 'post', 'attachment' ), true ) );

		return $file;
	}

	public function test_a_pdf_in_search_is_promoted_at_its_file_as_its_document(): void {
		$file = $this->spotlight_pdf();

		$result = ( new Viglet_Turing_Tuning( $this->settings( array( 'index_pdfs' => 1 ) ) ) )->add_spotlight( 'handbook', array( 20 ) );
		unlink( $file );

		$this->assertTrue( $result );
		$document = $this->body( 1 )['turSNSiteSpotlightDocuments'][0];
		$this->assertSame( 'Student handbook', $document['title'] );
		$this->assertSame( 'pdf', $document['type'] );
		$this->assertSame( 'Rules and dates for the year.', $document['content'] );
		$this->assertSame( 'https://example.com/wp-content/uploads/handbook.pdf', $document['link'] );
		$this->assertStringEndsWith( ':post:20', $document['referenceId'] );
	}

	public function test_a_pdf_out_of_search_is_refused_with_the_reason(): void {
		$file = $this->spotlight_pdf();

		$off   = ( new Viglet_Turing_Tuning( $this->settings() ) )->add_spotlight( 'handbook', array( 20 ) );
		$draft = $this->spotlight_pdf( 2 );
		$held  = ( new Viglet_Turing_Tuning( $this->settings( array( 'index_pdfs' => 1 ) ) ) )->add_spotlight( 'handbook', array( 20 ) );
		unlink( $file );
		unlink( $draft );

		$this->assertInstanceOf( WP_Error::class, $off, 'PDF indexing off' );
		$this->assertStringContainsString( 'post 20, a PDF that is not in search', $off->get_error_message() );
		$this->assertInstanceOf( WP_Error::class, $held, 'no post in search holds it' );
		$this->assertSame( array(), $this->calls() );
	}

	public function test_one_word_is_not_a_synonym_and_nothing_is_sent(): void {
		$result = ( new Viglet_Turing_Tuning( $this->settings() ) )->add_synonym( array( 'talk' ) );

		$this->assertInstanceOf( WP_Error::class, $result );
		$this->assertSame( array(), $this->requests );
	}

	public function test_what_an_operator_set_in_the_console_is_never_removed_here(): void {
		$result = ( new Viglet_Turing_Tuning( $this->settings() ) )->remove_synonym( 'operator' );

		$this->assertInstanceOf( WP_Error::class, $result );
		$this->assertSame( 'viglet_turing_not_ours', $result->get_error_code() );
		$this->assertNotContains( 'DELETE /api/sn/s1/synonym/operator', $this->calls() );
	}

	public function test_boosts_replace_the_plugins_ranking_expressions_and_leave_an_operators(): void {
		$result = ( new Viglet_Turing_Tuning( $this->settings() ) )->set_boosts( true, false, array( 'page' => 'down' ) );

		$this->assertTrue( $result );
		$this->assertContains( 'DELETE /api/sn/s1/ranking-expression/old', $this->calls() );
		$this->assertNotContains( 'DELETE /api/sn/s1/ranking-expression/operator', $this->calls() );
		$posted = array_values(
			array_filter(
				array_keys( $this->requests ),
				fn ( $i ) => 'POST' === $this->requests[ $i ][1]['method']
			)
		);
		$this->assertCount( 2, $posted );
		$this->assertSame(
			array(
				'attribute' => 'publication_date',
				'condition' => 1,
				'value'     => 'asc',
			),
			$this->body( $posted[0] )['turSNRankingConditions'][0],
			'newer first is Turing\'s recency form'
		);
		$this->assertSame( 2, $this->body( $posted[1] )['turSNRankingConditions'][0]['condition'], 'down is "is not": the others go up' );
	}

	public function test_suggestions_leave_out_wildcards_prefixes_and_single_words(): void {
		$this->assertSame(
			array( array( 'terms' => array( 'lecture', 'talk' ) ) ),
			( new Viglet_Turing_Tuning( $this->settings() ) )->suggestions()
		);
	}

	public function test_the_plugins_own_synonym_is_removed_and_the_rest_reapplied(): void {
		$result = ( new Viglet_Turing_Tuning( $this->settings() ) )->remove_synonym( 'ours' );

		$this->assertTrue( $result );
		$this->assertSame(
			array( 'GET /api/sn', 'GET /api/sn/s1/synonym/ours', 'DELETE /api/sn/s1/synonym/ours', 'POST /api/sn/s1/synonym/apply' ),
			$this->calls()
		);
	}

	/**
	 * Turing's 403 for a key bound to this site's partition.
	 *
	 * @param string $error Turing's reason.
	 */
	private function refuse_with( string $error ): void {
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url, array $args ) use ( $error ) {
				$this->requests[] = array( $url, $args );
				$path             = (string) parse_url( $url, PHP_URL_PATH );
				if ( '/api/sn' === $path ) {
					return array(
						'response' => array( 'code' => 200 ),
						'body'     => json_encode(
							array(
								array(
									'id'   => 's1',
									'name' => 'sample site',
								),
							)
						),
					);
				}
				if ( 'GET' === $args['method'] && in_array( $path, array( '/api/sn/s1/synonym', '/api/sn/s1/spotlight' ), true ) ) {
					return array(
						'response' => array( 'code' => 200 ),
						'body'     => '[]',
					);
				}
				return array(
					'response' => array( 'code' => 403 ),
					'body'     => json_encode( array( 'error' => $error ) ),
				);
			}
		);
	}

	public function test_boosts_are_off_and_say_why_when_the_sites_key_is_bound_to_its_partition(): void {
		$this->refuse_with( 'This API key is bound to a partition of a shared site, and this endpoint does not enforce partitions yet' );

		Functions\when( 'get_post_type_object' )->justReturn( null );

		$all = ( new Viglet_Turing_Tuning( $this->settings() ) )->all();

		$this->assertNull( $all['boosts'] );
		$this->assertStringContainsString( 'bound to a partition of a shared site', $all['boosts_off'] );
	}

	public function test_a_refused_synonym_names_turings_reason(): void {
		$this->refuse_with( 'This API key is bound to a partition of a shared site, and the site\'s synonyms are one set shared by every partition; change them with an unpartitioned key' );

		$result = ( new Viglet_Turing_Tuning( $this->settings() ) )->add_synonym( array( 'lecture', 'talk' ) );

		$this->assertInstanceOf( WP_Error::class, $result );
		$this->assertStringContainsString( 'shared by every partition', $result->get_error_message() );
		$this->assertNotContains( 'POST /api/sn/s1/synonym/apply', $this->calls(), 'nothing is applied after a refusal' );
	}

	public function test_boosts_turing_could_not_read_for_another_reason_are_not_off(): void {
		Functions\when( 'wp_remote_request' )->alias(
			function ( string $url ) {
				$path = (string) parse_url( $url, PHP_URL_PATH );
				if ( '/api/sn/s1/ranking-expression' === $path ) {
					return array(
						'response' => array( 'code' => 500 ),
						'body'     => '',
					);
				}
				return array(
					'response' => array( 'code' => 200 ),
					'body'     => json_encode(
						'/api/sn' === $path ? array(
							array(
								'id'   => 's1',
								'name' => 'sample site',
							),
						) : array()
					),
				);
			}
		);

		Functions\when( 'get_post_type_object' )->justReturn( null );

		$all = ( new Viglet_Turing_Tuning( $this->settings() ) )->all();

		$this->assertNull( $all['boosts'] );
		$this->assertSame( '', $all['boosts_off'] );
	}
}
