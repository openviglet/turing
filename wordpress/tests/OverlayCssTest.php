<?php
/**
 * The instant-search overlay's supporting text keeps its contrast (T1389).
 *
 * @package Viglet_Turing
 */

namespace Viglet\Turing\Tests;

use PHPUnit\Framework\TestCase;

final class OverlayCssTest extends TestCase {

	/**
	 * The hint, the result count and each result's type, site and date (T1441) use a solid muted colour, never
	 * opacity: opacity lowers the contrast of whatever colour a theme sets, so axe flagged the
	 * open overlay as serious on a theme with grey text.
	 */
	public function test_the_supporting_text_is_dimmed_by_colour_never_by_opacity(): void {
		$css = (string) file_get_contents( dirname( __DIR__ ) . '/src/public/overlay.css' );

		foreach ( array( 'hint', 'status', 'meta' ) as $part ) {
			$this->assertMatchesRegularExpression(
				'/\.viglet-turing-overlay__' . $part . ' \{[^}]*color: var\(--viglet-turing-overlay-muted\);/',
				$css,
				$part
			);
		}
		$this->assertDoesNotMatchRegularExpression( '/^\s*opacity\s*:/m', $css );
		$this->assertStringContainsString( '--viglet-turing-overlay-muted: color-mix(in srgb, currentColor 75%, var(--wp--preset--color--base, #fff));', $css );
	}
}
