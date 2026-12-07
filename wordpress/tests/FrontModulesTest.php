<?php
/**
 * Front-end modules checked against the built SDK (Turing T1430).
 *
 * @package Viglet_Turing
 */

namespace Viglet\Turing\Tests;

use Viglet_Turing_Front_Modules;

final class FrontModulesTest extends PluginTestCase {

	/** A plugin folder laid out as a checkout serves it: admin/build/ and public/. */
	private string $dir;

	protected function setUp(): void {
		parent::setUp();
		$this->dir = sys_get_temp_dir() . '/viglet-front-' . uniqid() . '/';
		mkdir( $this->dir . 'admin/build', 0777, true );
		mkdir( $this->dir . 'public', 0777, true );
		$this->write(
			'public/search.js',
			"import { createTuringClient } from '@viglet/turing-sdk';\n"
			. "export * from '@viglet/turing-sdk';\n"
			. "export function siteUrl( id ) { return id; }\n"
			. "export const config = {};\n"
		);
		$this->write(
			'public/search-block.js',
			"import { store } from '@wordpress/interactivity';\n"
			. "import {\n\tsiteUrl,\n\tcitationParts, // the research's [n] links\n\tcreateSearch as search,\n} from 'viglet-turing/search';\n"
		);
	}

	protected function tearDown(): void {
		foreach ( array( 'admin/build', 'public' ) as $folder ) {
			array_map( 'unlink', (array) glob( $this->dir . $folder . '/*' ) );
		}
		rmdir( $this->dir . 'admin/build' );
		rmdir( $this->dir . 'admin' );
		rmdir( $this->dir . 'public' );
		rmdir( $this->dir );
		parent::tearDown();
	}

	private function write( string $relative, string $text ): void {
		file_put_contents( $this->dir . $relative, $text );
	}

	/** A built SDK, minified as vite writes it, exporting `$names`. */
	private function sdk( array $names ): void {
		$items = array_map( static fn ( $name, $i ) => "a$i as $name", $names, array_keys( $names ) );
		$this->write( Viglet_Turing_Front_Modules::SDK, "const a0=1;\nexport {\n  " . implode( ",\n  ", $items ) . "\n};\n" );
	}

	public function test_a_build_older_than_the_modules_names_what_they_miss(): void {
		$this->sdk( array( 'createTuringClient', 'createSearch' ) );

		$this->assertSame(
			array(
				array(
					'module' => 'public/search-block.js',
					'names'  => array( 'citationParts' ),
				),
			),
			Viglet_Turing_Front_Modules::missing( $this->dir )
		);
	}

	public function test_a_build_that_exports_everything_reports_nothing(): void {
		$this->sdk( array( 'createTuringClient', 'createSearch', 'citationParts' ) );

		$this->assertSame( array(), Viglet_Turing_Front_Modules::missing( $this->dir ) );
	}

	public function test_a_name_search_js_itself_lacks_is_reported_against_it(): void {
		$this->sdk( array( 'citationParts', 'createSearch' ) );

		$this->assertSame(
			array(
				array(
					'module' => 'public/search.js',
					'names'  => array( 'createTuringClient' ),
				),
			),
			Viglet_Turing_Front_Modules::missing( $this->dir )
		);
	}

	public function test_no_build_at_all_is_left_to_the_build_notice(): void {
		$this->assertSame( array(), Viglet_Turing_Front_Modules::missing( $this->dir ) );
	}

	public function test_the_plugins_own_modules_link_against_the_build_they_ship_with(): void {
		if ( ! is_readable( VIGLET_TURING_DIR . Viglet_Turing_Front_Modules::SDK ) ) {
			$this->markTestSkipped( 'No SDK build in this checkout: npm run build copies it.' );
		}
		$this->assertSame( array(), Viglet_Turing_Front_Modules::missing() );
	}

	public function test_a_served_file_is_versioned_by_its_modification_time(): void {
		$version = Viglet_Turing_Front_Modules::version( 'public/search.js' );

		$this->assertSame( VIGLET_TURING_VERSION . '.' . filemtime( VIGLET_TURING_DIR . 'public/search.js' ), $version );
		$this->assertSame( VIGLET_TURING_VERSION, Viglet_Turing_Front_Modules::version( 'public/absent.js' ) );
	}
}
