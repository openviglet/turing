<?php
/**
 * AI mode and the research show they are at work (Turing T1442).
 *
 * @package Viglet_Turing
 */

namespace Viglet\Turing\Tests;

use PHPUnit\Framework\TestCase;

final class SearchBusyStateTest extends TestCase {

	/**
	 * The research says it is planning, as a status, until its plan's steps replace it.
	 */
	public function test_the_research_says_it_is_planning_until_its_steps_arrive(): void {
		$template = (string) file_get_contents( dirname( __DIR__ ) . '/src/blocks/search/parts/answer.php' );
		$script   = (string) file_get_contents( dirname( __DIR__ ) . '/src/public/search-block.js' );

		$this->assertMatchesRegularExpression( '/class="viglet-turing-search__research-planning" role="status" hidden data-wp-bind--hidden="!state\.researchPlanning"/', $template );
		$this->assertMatchesRegularExpression( '/get researchPlanning\(\) \{\s*return state\.researchStreaming && ! state\.research\.steps\.length;/', $script );
	}

	/**
	 * Every busy animation follows aria-busy, and stops when the visitor asks for less motion.
	 */
	public function test_the_busy_state_follows_aria_busy_and_reduced_motion(): void {
		$css = (string) file_get_contents( dirname( __DIR__ ) . '/src/blocks/search/style.css' );

		$this->assertStringContainsString( '.viglet-turing-search__ai-thread[aria-busy="true"] > li:last-child .viglet-turing-search__ai-answer:empty', $css );
		$this->assertStringContainsString( '.viglet-turing-search__research[aria-busy="true"]::before', $css );
		$this->assertMatchesRegularExpression( '/@media \(prefers-reduced-motion: reduce\) \{\s*\.viglet-turing-search__ai-thread\[aria-busy="true"\][^}]*research-planning[^}]*\{\s*animation: none;/', $css );
	}
}
