<?php
/**
 * A piece of the Turing search block (D185). The filters a sentence names (D170): Turing's
 * reading of the query, offered as chips that apply with one click and never on their own.
 * With applyFilters on (D199) they are applied instead, and a line says what was read, with
 * one click to undo it. When the filters read find nothing, the search runs without them and a
 * second line says so, with one click to apply them anyway (Turing T1439).
 *
 * Drawn by Viglet_Turing_Search_Block::pieces(), for the block or one of its inner blocks.
 *
 * @package Viglet_Turing
 *
 * @var array    $attributes         The search block's attributes.
 * @var string   $viglet_turing_id   The id the block's pieces share.
 * @var callable $viglet_turing_show Whether a part of a result shows.
 */

if ( ! defined( 'ABSPATH' ) ) {
	exit;
}
?>
<?php if ( ! empty( $attributes['suggestFilters'] ) ) : ?>
	<div class="viglet-turing-search__suggested" hidden data-wp-bind--hidden="!state.hasSuggested">
		<span class="viglet-turing-search__suggested-label" id="<?php echo esc_attr( $viglet_turing_id ); ?>-suggested"><?php esc_html_e( 'Filter by what you asked for:', 'viglet-turing-search' ); ?></span>
		<ul aria-labelledby="<?php echo esc_attr( $viglet_turing_id ); ?>-suggested">
			<template data-wp-each--suggestion="state.suggested" data-wp-each-key="context.suggestion.fq">
				<li>
					<button type="button" class="viglet-turing-search__chip viglet-turing-search__chip--suggested" data-wp-on--click="actions.applySuggestion">
						<span aria-hidden="true">+</span>
						<span data-wp-text="context.suggestion.label"></span>
						<span class="screen-reader-text"><?php esc_html_e( 'Apply this filter', 'viglet-turing-search' ); ?></span>
					</button>
				</li>
			</template>
		</ul>
	</div>
	<?php if ( ! empty( $attributes['applyFilters'] ) ) : ?>
		<p class="viglet-turing-search__understood" role="status" hidden data-wp-bind--hidden="!state.understood">
			<span data-wp-text="state.understood"></span>
			<button type="button" class="viglet-turing-search__undo" data-wp-on--click="actions.undoUnderstood"><?php esc_html_e( 'Undo', 'viglet-turing-search' ); ?></button>
		</p>
		<p class="viglet-turing-search__understood viglet-turing-search__understood--without" role="status" hidden data-wp-bind--hidden="!state.withoutReading">
			<span data-wp-text="state.withoutReading"></span>
			<button type="button" class="viglet-turing-search__undo" data-wp-on--click="actions.reapplyReading"><?php esc_html_e( 'Apply them anyway', 'viglet-turing-search' ); ?></button>
		</p>
	<?php endif; ?>
<?php endif; ?>
