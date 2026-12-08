<?php
/**
 * The search block's facets are named as its chips name them, in the block's order, and a
 * facet with a single value can be left out (Turing T1443).
 *
 * @package Viglet_Turing
 */

namespace Viglet\Turing\Tests;

use PHPUnit\Framework\TestCase;
use ReflectionMethod;
use Viglet_Turing_Indexer;
use Viglet_Turing_Native_Search;
use Viglet_Turing_Search_Block;

final class FacetOrderTest extends TestCase {

	/**
	 * A facet with its values, as the first page's facets() gives it.
	 *
	 * @param string $name     The field.
	 * @param int    $values   How many values it has.
	 * @param int    $selected How many of them are chosen.
	 */
	private function facet( string $name, int $values, int $selected = 0 ): array {
		return array(
			'name'          => $name,
			'items'         => array_fill( 0, $values, array( 'label' => 'x' ) ),
			'selectedCount' => $selected,
		);
	}

	public function test_the_order_names_fields_once_keeping_only_field_characters(): void {
		$this->assertSame(
			array( 'event_type', 'date_range', 'type' ),
			Viglet_Turing_Search_Block::facet_order( array( 'facetOrder' => array( 'event_type', ' date_range ', 'type', '', 'event_type', '<>' ) ) )
		);
		$this->assertSame( array(), Viglet_Turing_Search_Block::facet_order( array() ) );
	}

	public function test_the_named_facets_come_first_and_the_rest_keep_their_order(): void {
		$facets = array( $this->facet( 'author', 3 ), $this->facet( 'site_key', 2 ), $this->facet( 'event_type', 4 ), $this->facet( 'when', 2 ) );

		$this->assertSame(
			array( 'event_type', 'when', 'author', 'site_key' ),
			array_column( Viglet_Turing_Search_Block::arrange_facets( $facets, array( 'event_type', 'when', 'absent' ), true ), 'name' )
		);
	}

	public function test_a_single_value_facet_is_hidden_only_when_asked_and_kept_once_chosen(): void {
		$facets = array( $this->facet( 'site_key', 1 ), $this->facet( 'type', 3 ), $this->facet( 'author', 1, 1 ) );

		$this->assertSame( array( 'site_key', 'type', 'author' ), array_column( Viglet_Turing_Search_Block::arrange_facets( $facets, array(), true ), 'name' ) );
		$this->assertSame( array( 'type', 'author' ), array_column( Viglet_Turing_Search_Block::arrange_facets( $facets, array(), false ), 'name' ) );
	}

	/**
	 * The first page draws the type facet in the site's language: "Tipo", and each type by its
	 * post type's name, put where the block's order says.
	 */
	public function test_the_first_page_names_the_type_facet_and_its_values_as_the_chips_do(): void {
		$indexer = $this->createMock( Viglet_Turing_Indexer::class );
		$indexer->method( 'sibling_sites' )->willReturn( array() );
		$facets = new ReflectionMethod( Viglet_Turing_Native_Search::class, 'facets' );

		$drawn = $facets->invoke(
			null,
			array(
				array(
					'name'   => 'author',
					'label'  => array( 'text' => 'Author' ),
					'facets' => array(
						array(
							'label'       => 'Ana',
							'count'       => 2,
							'filterQuery' => 'author:Ana',
						),
						array(
							'label'       => 'Bia',
							'count'       => 1,
							'filterQuery' => 'author:Bia',
						),
					),
				),
				array(
					'name'   => 'type',
					'label'  => array( 'text' => 'Type' ),
					'facets' => array(
						array(
							'label'       => 'post',
							'count'       => 4,
							'filterQuery' => 'type:post',
						),
						array(
							'label'       => 'pdf',
							'count'       => 2,
							'filterQuery' => 'type:pdf',
						),
					),
				),
				array(
					'name'   => 'event_type',
					'label'  => array( 'text' => 'event_type' ),
					'facets' => array(
						array(
							'label'       => 'Talk',
							'count'       => 2,
							'filterQuery' => 'event_type:Talk',
						),
						array(
							'label'       => 'Course',
							'count'       => 1,
							'filterQuery' => 'event_type:Course',
						),
					),
				),
			),
			array(
				'facets' => array(
					array(
						'field' => 'event_type',
						'label' => 'Event type',
					),
					// An unlabelled mapped facet is listed under its field name: Turing's name wins.
					array(
						'field' => 'author',
						'label' => 'author',
					),
				),
			),
			$indexer,
			array(
				'typeLabels'   => array(
					'post' => 'Notícia',
					'pdf'  => 'PDF',
				),
				'fieldLabels'  => array( 'type' => 'Tipo' ),
				'facetOrder'   => array( 'type' ),
				'singleFacets' => true,
			)
		);

		$this->assertSame( array( 'type', 'author', 'event_type' ), array_column( $drawn, 'name' ) );
		$this->assertSame( array( 'Tipo', 'Author', 'Event type' ), array_column( $drawn, 'label' ) );
		$this->assertSame( array( 'Notícia', 'PDF' ), array_column( $drawn[0]['items'], 'label' ) );
		$this->assertSame( 'type:pdf', $drawn[0]['items'][1]['target']['filterQuery'], 'the value filters by its key' );
	}
}
