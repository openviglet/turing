<?php
/**
 * The Site assistant (D175): a conversation with Turing's chat over this site's content, as a
 * block or, with the setting on, as a launcher in a corner of every page.
 *
 * @package Viglet_Turing
 */

if ( ! defined( 'ABSPATH' ) ) {
	exit;
}

/**
 * Puts the assistant in every page's footer when the site asks for it, and picks the first
 * questions it suggests.
 */
class Viglet_Turing_Assistant {

	/** The block, which the launcher renders too. */
	public const BLOCK = 'viglet-turing/assistant';

	/** The most first questions suggested. */
	public const MAX_SUGGESTIONS = 4;

	/**
	 * The plugin settings.
	 *
	 * @var array
	 */
	private array $settings;

	/**
	 * The search page, once looked up.
	 *
	 * @var array{searchPage: string, queryParam: string, aiMode: bool, research: bool}|null
	 */
	private ?array $results = null;

	/**
	 * Whether this page gets the launcher, once worked out (Turing T1477).
	 *
	 * @var bool|null
	 */
	private ?bool $wanted = null;

	/**
	 * Build over the given settings, or over the stored ones.
	 *
	 * @param array|null $settings The plugin settings; null reads them from the options table.
	 */
	public function __construct( ?array $settings = null ) {
		$this->settings = $settings ?? viglet_turing_get_settings();
	}

	/**
	 * With "Site assistant on every page" on, load the block's module and style on the site
	 * and draw the launcher at the end of the page.
	 */
	public function register(): void {
		if ( empty( $this->settings['assistant_launcher'] ) ) {
			return;
		}
		add_action( 'wp_enqueue_scripts', array( $this, 'enqueue' ) );
		// Before the footer prints the interactivity state the block's render adds to.
		add_action( 'wp_footer', array( $this, 'launcher' ), 5 );
	}

	/**
	 * The module and style, asked for at enqueue time: a block theme prints its modules in the
	 * head, before the footer draws the launcher.
	 */
	public function enqueue(): void {
		if ( ! $this->wanted() ) {
			return;
		}
		// A link to AI mode (Turing T1460) runs only the check that chat is on (T1462).
		wp_enqueue_script_module( '' === $this->ai_mode_link() ? 'viglet-turing/assistant-block' : 'viglet-turing/assistant-link' );
		wp_enqueue_style( 'viglet-turing-assistant-block' );
	}

	/**
	 * The launcher: the block, floating in a corner, or, when the site has it open the search
	 * page's AI mode (Turing T1460), a link there in the same corner, hidden until Turing says
	 * its chat is on (T1462), as the panel is.
	 */
	public function launcher(): void {
		if ( ! $this->wanted() ) {
			return;
		}
		$link = $this->ai_mode_link();
		if ( '' !== $link ) {
			printf(
				'<div class="viglet-turing-assistant is-floating is-link" hidden><a class="wp-element-button viglet-turing-assistant__open" href="%1$s">%2$s</a></div>',
				esc_url( $link ),
				esc_html__( 'Ask this site', 'viglet-turing-search' )
			);
			return;
		}
		// Escaped late, with the allowlist that keeps the block's dialog, form and directives.
		$html = render_block(
			array(
				'blockName'    => self::BLOCK,
				'attrs'        => array( 'floating' => true ),
				'innerBlocks'  => array(),
				'innerHTML'    => '',
				'innerContent' => array(),
			)
		);
		echo wp_kses( $html, Viglet_Turing_Kses::block_html() );
	}

	/**
	 * Whether this page gets the launcher, then the `viglet_turing_assistant_launcher` filter
	 * (Turing T1477), so a site decides per page: keep it where a page has its own questions,
	 * drop it where the header search already answers. Asked by `enqueue()` and `launcher()`,
	 * so it is worked out, and filtered, once per request.
	 */
	private function wanted(): bool {
		if ( null !== $this->wanted ) {
			return $this->wanted;
		}
		if ( ! WP_Block_Type_Registry::get_instance()->is_registered( self::BLOCK ) ) {
			$this->wanted = false;
			return false;
		}
		$post = is_singular() ? get_queried_object() : null;
		$post = $post instanceof WP_Post ? $post : null;

		/**
		 * Filters whether the floating assistant launcher shows on this page (Turing T1477).
		 *
		 * @param bool         $wanted Whether it shows: false on a page that holds the assistant
		 *                             block, and on the search page the launcher opens in AI mode.
		 * @param WP_Post|null $post   The post being viewed, or null on an archive, the home
		 *                             page of posts or a search.
		 */
		$this->wanted = (bool) apply_filters( 'viglet_turing_assistant_launcher', $this->placed( $post ), $post );

		return $this->wanted;
	}

	/**
	 * Where the launcher goes by itself: not into a page that already holds the block and, when
	 * the launcher leads to AI mode (Turing T1460), not that page itself.
	 *
	 * @param WP_Post|null $post The post being viewed, if any.
	 */
	private function placed( ?WP_Post $post ): bool {
		if ( null !== $post && has_block( self::BLOCK, $post ) ) {
			return false;
		}
		if ( '' === $this->ai_mode_link() || null === $post ) {
			return true;
		}

		return (int) url_to_postid( $this->results()['searchPage'] ) !== $post->ID;
	}

	/**
	 * Where the launcher leads when the site has it open AI mode (Turing T1460): the search page
	 * in AI mode, with the post the visitor is on as `from`, so the questions it offers are that
	 * post's. Empty, and the launcher is the panel, while the setting says so or no search page
	 * has AI mode on.
	 */
	public function ai_mode_link(): string {
		if ( 'ai_mode' !== ( $this->settings['launcher_opens'] ?? 'panel' ) ) {
			return '';
		}
		$results = $this->results();
		if ( ! $results['aiMode'] ) {
			return '';
		}
		$args = array( 'mode' => 'ai' );
		$here = is_singular() ? get_queried_object() : null;
		if ( $here instanceof WP_Post ) {
			$args['from'] = $here->ID;
		}

		return add_query_arg( $args, $results['searchPage'] );
	}

	/**
	 * The search page, looked up once per request.
	 *
	 * @return array{searchPage: string, queryParam: string, aiMode: bool, research: bool}
	 */
	private function results(): array {
		$this->results ??= ( new Viglet_Turing_Native_Search( $this->settings ) )->search_page();

		return $this->results;
	}

	/**
	 * The first questions offered: the block's own, one per line, else the week's popular
	 * searches (D202), which are checked to find something on the site, for the post being
	 * viewed. See pick() for the filter that has the last word.
	 *
	 * @param string $lines The block's suggestions, one per line.
	 * @return string[]
	 */
	public function suggestions( string $lines ): array {
		$here = is_singular() ? get_queried_object() : null;

		return $this->pick( $lines, $here instanceof WP_Post ? $here : null );
	}

	/**
	 * The first questions the search page's AI mode offers before any is asked (Turing T1460):
	 * the ones the launcher's panel would have offered on the post the visitor came from
	 * (`from`), else on no post in particular. A post the visitor could not read counts as none.
	 *
	 * @param int $from The id of the post the visitor came from; 0 for none.
	 * @return string[]
	 */
	public function ai_mode_suggestions( int $from ): array {
		$post = $from > 0 ? get_post( $from ) : null;

		return $this->pick( '', $post instanceof WP_Post && is_post_publicly_viewable( $post ) ? $post : null );
	}

	/**
	 * The questions for a post: the block's own lines, else the popular searches, then the
	 * `viglet_turing_assistant_suggestions` filter (Turing T1460) given that post (null for none),
	 * so a site that asks per page writes its questions once, for the panel and for AI mode. What
	 * the filter returns is cleaned as the block's lines are; anything but a list keeps the
	 * questions it was given.
	 *
	 * @param string       $lines The block's suggestions, one per line.
	 * @param WP_Post|null $post  The post the questions are for.
	 * @return string[]
	 */
	private function pick( string $lines, ?WP_Post $post ): array {
		$own      = Viglet_Turing_Trending::lines( $lines );
		$top      = $own ? $own : ( new Viglet_Turing_Trending( $this->settings ) )->chips();
		$filtered = apply_filters( 'viglet_turing_assistant_suggestions', $top, $post );
		if ( is_array( $filtered ) ) {
			$top = Viglet_Turing_Trending::lines( implode( "\n", array_filter( $filtered, 'is_string' ) ) );
		}

		return array_slice( $top, 0, self::MAX_SUGGESTIONS );
	}

	/**
	 * The note under the heading saying the answers are generated (T1369): the block's own,
	 * else the plugin's, which names the site's content rather than one kind of it. The
	 * `viglet_turing_assistant_disclaimer` filter has the last word; an empty answer from either
	 * keeps the plugin's, since the note is never left out. The search page's AI mode shows the
	 * same note (Turing T1466), so a site writes it once; the filter's second argument says
	 * where it shows, `panel` or `ai_mode`, for a site that words them apart.
	 *
	 * @param string $own   The block's disclaimer attribute; AI mode has none.
	 * @param string $where Where the note shows: `panel` (the Site assistant) or `ai_mode`.
	 */
	public function disclaimer( string $own, string $where = 'panel' ): string {
		$fallback = __( 'Answers are generated by AI from this site’s content and may be wrong. Check the sources they cite.', 'viglet-turing-search' );
		$own      = trim( $own );
		$text     = trim( (string) apply_filters( 'viglet_turing_assistant_disclaimer', '' !== $own ? $own : $fallback, $where ) );

		return '' !== $text ? $text : $fallback;
	}
}
