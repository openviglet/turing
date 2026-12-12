<?php
/**
 * The data the browser tests expect, made idempotent: run through WP-CLI by global-setup
 * (`wp eval-file /e2e/seed.php`) on the run-docker.cmd stack, never on a real site.
 *
 * - twelve posts dated 1 to 12 January 2026, with a `seats` meta (20 or 40), four of them
 *   titled "Workshop on ..."
 *   (one post, "Only on the second site", with the argument `second`);
 * - a page "Busca" holding the Turing search block, and "Header search" holding core's;
 * - the `seats` field mapped as an INT facet and `topic` (the title's last word, twelve
 *   values) as a STRING facet, the seats again as `capacity` ranges (up to 30, 30 or
 *   more), and search answered by Turing.
 *
 * Prints JSON: { searchPageId, corePageId, postId } for the specs.
 *
 * @package Viglet_Turing
 */

// phpcs:disable -- a test fixture run by WP-CLI, not plugin code.

// Core's "Please update WordPress now" nag (D236): it shows on every admin page once core has a
// release newer than the stack's image, and its link fails axe's label-content-name-mismatch,
// so the admin specs went red on a date. An mu-plugin on this test stack only hides core's own
// nag and update check; every plugin notice stays on the page, and stays checked. The themes and
// plugins update checks go too (D301): the variants pin older theme versions on purpose, and the
// admin bar's update count then moved every admin screenshot on the day a check ran.
$nag_off  = WPMU_PLUGIN_DIR . '/viglet-turing-e2e-no-core-nag.php';
$no_check = "static fn () => (object) array( 'response' => array(), 'checked' => array(), 'last_checked' => time() )";
$nag_code = "<?php\n// Written by the Viglet Turing browser tests' seed (tests/e2e/fixtures/seed.php, D236, D301).\n" .
	"add_filter( 'pre_site_transient_update_core', static fn () => (object) array( 'updates' => array(), 'version_checked' => get_bloginfo( 'version' ), 'last_checked' => time() ) );\n" .
	"add_filter( 'pre_site_transient_update_plugins', {$no_check} );\n" .
	"add_filter( 'pre_site_transient_update_themes', {$no_check} );\n" .
	"add_action( 'admin_init', static function () { remove_action( 'admin_notices', 'update_nag', 3 ); remove_action( 'network_admin_notices', 'update_nag', 3 ); } );\n";
if ( ! file_exists( $nag_off ) || file_get_contents( $nag_off ) !== $nag_code ) {
	wp_mkdir_p( WPMU_PLUGIN_DIR );
	file_put_contents( $nag_off, $nag_code );
}

// A theme that gives the search block its query (T1368), as a 404 gives the failed address's
// words: on this stack only, and only for a page opened with `e2e_initial`, never `q`.
$initial_file = WPMU_PLUGIN_DIR . '/viglet-turing-e2e-initial-query.php';
$initial_code = "<?php\n// Written by the Viglet Turing browser tests' seed (tests/e2e/fixtures/seed.php, T1368).\n" .
	"add_filter( 'viglet_turing_search_initial_query', static fn ( \$query ) => '' === \$query && isset( \$_GET['e2e_initial'] ) ? sanitize_text_field( wp_unslash( \$_GET['e2e_initial'] ) ) : \$query );\n";
if ( ! file_exists( $initial_file ) || file_get_contents( $initial_file ) !== $initial_code ) {
	wp_mkdir_p( WPMU_PLUGIN_DIR );
	file_put_contents( $initial_file, $initial_code );
}

// `wp eval-file seed.php second` seeds the multisite network's second site instead: one post
// no other site has, so a search that crosses sites shows (multisite.spec.mjs).
$titles = 'second' === ( $args[0] ?? '' ) ? array( 'Only on the second site' ) : array(
	'Workshop on search', 'Workshop on facets', 'Seminar on indexing', 'Course on WordPress',
	'Lecture on Turing', 'Workshop on blocks', 'Seminar on design', 'Course on PHP',
	'Lecture on React', 'Workshop on testing', 'Seminar on CORS', 'Course on Docker',
);

$post_id = 0;
foreach ( $titles as $i => $title ) {
	$found = get_posts( array( 'title' => $title, 'post_type' => 'post', 'post_status' => 'any', 'numberposts' => 1, 'fields' => 'ids' ) );
	$id    = $found ? (int) $found[0] : (int) wp_insert_post(
		array(
			'post_title'   => $title,
			'post_content' => "About $title.",
			'post_status'  => 'publish',
		)
	);
	// One day apart from 1 January 2026, so "newest" has an order to show; fixed rather
	// than relative, so the dates in the stored screenshots do not move with the calendar.
	$date = sprintf( '2026-01-%02d 10:00:00', $i + 1 );
	if ( get_post_field( 'post_date', $id ) !== $date ) {
		wp_update_post(
			array(
				'ID'            => $id,
				'post_date'     => $date,
				'post_date_gmt' => get_gmt_from_date( $date ),
			)
		);
	}
	update_post_meta( $id, 'seats', 0 === $i % 2 ? '20' : '40' );
	// A facet with more values than a group shows before "Show more": the title's last word.
	update_post_meta( $id, 'topic', substr( strrchr( ' ' . $title, ' ' ), 1 ) );
	delete_post_meta( $id, '_viglet_turing_exclude' );
	if ( 0 === $i ) {
		$post_id = $id;
	}
	// A workshop whose title shares no word with the seeded pages (related.spec.mjs).
	if ( 'Workshop on facets' === $title ) {
		$related_id = $id;
	}
	if ( 'Workshop on blocks' === $title ) {
		$templated_id = $id;
	}
}

// A block template of its own for one workshop that places the Related block itself, as
// Tarnfell's single.html does, while "Related after posts" stays on (related.spec.mjs, D210).
if ( isset( $templated_id ) ) {
	$template_slug    = 'single-post-' . get_post_field( 'post_name', $templated_id );
	$template_content = implode(
		"\n\n",
		array(
			'<!-- wp:template-part {"slug":"header"} /-->',
			'<!-- wp:post-title {"level":1} /-->',
			'<!-- wp:post-content /-->',
			'<!-- wp:group --><div class="wp-block-group"><!-- wp:viglet-turing/related /--></div><!-- /wp:group -->',
			'<!-- wp:template-part {"slug":"footer"} /-->',
		)
	);
	$template    = get_page_by_path( $template_slug, OBJECT, 'wp_template' );
	$template_id = $template ? $template->ID : (int) wp_insert_post(
		array(
			'post_type'    => 'wp_template',
			'post_name'    => $template_slug,
			'post_title'   => 'Related in the template',
			'post_status'  => 'publish',
			'post_content' => $template_content,
		)
	);
	if ( $template && $template->post_content !== $template_content ) {
		wp_update_post( array( 'ID' => $template_id, 'post_content' => $template_content ) );
	}
	wp_set_object_terms( $template_id, 'twentytwentyfive', 'wp_theme' );
}

$page = get_page_by_path( 'busca' );
$page_id = $page ? $page->ID : (int) wp_insert_post(
	array(
		'post_type'    => 'page',
		'post_name'    => 'busca',
		'post_title'   => 'Busca',
		'post_status'  => 'publish',
		'post_content' => '<!-- wp:viglet-turing/search /-->',
	)
);
// The block with its defaults again: an editor spec changes its settings and saves.
if ( '<!-- wp:viglet-turing/search /-->' !== get_post_field( 'post_content', $page_id ) ) {
	wp_update_post(
		array(
			'ID'           => $page_id,
			'post_content' => '<!-- wp:viglet-turing/search /-->',
		)
	);
}

// The search block with Turing's grounded answer and the filters a sentence names turned on
// (answer.spec.mjs, refine.spec.mjs). Rewritten every run, so a stack seeded before a setting
// existed gets it.
$ask_content = '<!-- wp:viglet-turing/search {"showAnswer":true,"suggestFilters":true} /-->';
$ask         = get_page_by_path( 'ask' );
$ask_id      = $ask ? $ask->ID : (int) wp_insert_post(
	array(
		'post_type'    => 'page',
		'post_name'    => 'ask',
		'post_title'   => 'Ask',
		'post_status'  => 'publish',
		'post_content' => $ask_content,
	)
);
if ( $ask && $ask->post_content !== $ask_content ) {
	wp_update_post(
		array(
			'ID'           => $ask_id,
			'post_content' => $ask_content,
		)
	);
}

// The search block with AI mode on (ai/ai-mode.spec.mjs, T1375): its tab shows only while
// Turing says chat is on, so the free suite sees the plain results page.
// It keeps a history too (Turing T1472), which shows only once a conversation is saved.
$ai_mode_content = '<!-- wp:viglet-turing/search {"aiMode":true,"aiHistory":true} /-->';
// One word: a page's title shows in Settings' page lists, where pt-br.spec reads any phrase
// the .po translates ("AI mode") as an English leak.
$ai_mode_title = 'Conversing';
$ai_mode       = get_page_by_path( 'ai-mode' );
$ai_mode_id      = $ai_mode ? $ai_mode->ID : (int) wp_insert_post(
	array(
		'post_type'    => 'page',
		'post_name'    => 'ai-mode',
		'post_title'   => $ai_mode_title,
		'post_status'  => 'publish',
		'post_content' => $ai_mode_content,
	)
);
if ( $ai_mode && ( $ai_mode->post_content !== $ai_mode_content || $ai_mode->post_title !== $ai_mode_title ) ) {
	wp_update_post(
		array(
			'ID'           => $ai_mode_id,
			'post_title'   => $ai_mode_title,
			'post_content' => $ai_mode_content,
		)
	);
}

// The search block with its parts as inner blocks, the pages moved above the results
// (parts.spec.mjs).
$parts_content = implode(
	"\n",
	array(
		'<!-- wp:viglet-turing/search {"perPage":5} -->',
		'<!-- wp:viglet-turing/search-box /-->',
		'<!-- wp:viglet-turing/search-pages /-->',
		'<!-- wp:viglet-turing/search-filters /-->',
		'<!-- wp:viglet-turing/search-results /-->',
		'<!-- /wp:viglet-turing/search -->',
	)
);
$parts    = get_page_by_path( 'search-parts' );
$parts_id = $parts ? $parts->ID : (int) wp_insert_post(
	array(
		'post_type'    => 'page',
		'post_name'    => 'search-parts',
		'post_title'   => 'Search parts',
		'post_status'  => 'publish',
		'post_content' => $parts_content,
	)
);
if ( $parts_content !== get_post_field( 'post_content', $parts_id ) ) {
	wp_update_post( array( 'ID' => $parts_id, 'post_content' => $parts_content ) );
}

// The Related content block on a page no other document resembles (related.spec.mjs).
$lonely    = get_page_by_path( 'related-none' );
$lonely_id = $lonely ? $lonely->ID : (int) wp_insert_post(
	array(
		'post_type'    => 'page',
		'post_name'    => 'related-none',
		'post_title'   => 'Quokkas',
		'post_status'  => 'publish',
		'post_content' => "<!-- wp:paragraph --><p>Marsupials of Rottnest.</p><!-- /wp:paragraph -->\n\n<!-- wp:viglet-turing/related /-->",
	)
);
// An event log this version wrote: older ones stored sentences, in whatever language (D180).
delete_option( 'viglet_turing_events' );

// Each post's neighbours as Turing answers them now, not as a previous run cached them.
global $wpdb;
$wpdb->query( "DELETE FROM {$wpdb->options} WHERE option_name LIKE '\\_transient%viglet\\_turing\\_related\\_%'" );

// A page with the theme's own Search block, which the instant-search overlay takes over.
$core    = get_page_by_path( 'header-search' );
$core_id = $core ? $core->ID : (int) wp_insert_post(
	array(
		'post_type'    => 'page',
		'post_name'    => 'header-search',
		'post_title'   => 'Header search',
		'post_status'  => 'publish',
		'post_content' => '<!-- wp:search {"label":"Search","buttonText":"Search"} /-->',
	)
);

update_option(
	'viglet_turing_mapping',
	array(
		'post' => array(
			'exclude' => false,
			'fields'  => array(
				array(
					'source'      => 'meta:seats',
					'field'       => 'seats',
					'type'        => 'INT',
					'multi'       => false,
					'facet'       => true,
					'facet_label' => 'Seats',
					'weight'      => null,
				),
				array(
					'source'      => 'meta:topic',
					'field'       => 'topic',
					'type'        => 'STRING',
					'multi'       => false,
					'facet'       => true,
					'facet_label' => 'Topic',
					'weight'      => null,
				),
				// The seats again, as ranges only: a range facet (Turing custom facet).
				array(
					'source'      => 'meta:seats',
					'field'       => 'capacity',
					'type'        => 'INT',
					'multi'       => false,
					'facet'       => false,
					'facet_label' => 'Capacity',
					'weight'      => null,
					'range'       => true,
					'ranges'      => array(
						array(
							'label' => '',
							'from'  => null,
							'to'    => 30,
						),
						array(
							'label' => '',
							'from'  => 30,
							'to'    => null,
						),
					),
				),
			),
		),
	),
	false
);

$settings                   = get_option( 'viglet_turing_settings', array() );
$settings['search_enabled'] = 1;
// The woo project indexes products; the default suite indexes posts and pages alone.
$settings['index_custom_types'] = array();
$settings['search_mode']    = 'theme';
// Search analytics (site/analytics.spec.mjs): clicks to Turing, events to a stubbed gtag.
$settings['track_clicks']      = 1;
$settings['analytics_ga']      = 1;
$settings['ga_measurement_id'] = 'G-E2ETEST';
// Related content after every post (related.spec.mjs).
$settings['related_after'] = array( 'post' );
// The default suite needs no LLM; the AI suite's seed turns it on (D186).
$settings['generative_ai'] = 0;
update_option( 'viglet_turing_settings', $settings );

echo wp_json_encode(
	array(
		'searchPageId' => $page_id,
		'corePageId'   => $core_id,
		'askPageId'    => $ask_id,
		'aiModePageId' => $ai_mode_id,
		'lonelyPageId' => $lonely_id,
		'partsPageId'  => $parts_id,
		'relatedPostId' => $related_id ?? 0,
		'templatedPostId' => $templated_id ?? 0,
		'postId'       => $post_id,
	)
);
