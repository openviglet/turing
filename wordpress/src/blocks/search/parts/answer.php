<?php
/**
 * A piece of the Turing search block (D185). Turing's grounded answer, when the block asks for one (D166).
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
<?php if ( ! empty( $attributes['showAnswer'] ) ) : ?>
	<p class="viglet-turing-search__answer-paused" role="status" hidden data-wp-bind--hidden="!state.showAnswerPaused" data-wp-text="state.answerRefusedLabel"></p>
	<section class="viglet-turing-search__answer" aria-labelledby="<?php echo esc_attr( $viglet_turing_id ); ?>-answer" hidden data-wp-bind--hidden="!state.showAnswer" data-wp-bind--aria-busy="state.answerStreaming">
		<h2 class="viglet-turing-search__answer-label" id="<?php echo esc_attr( $viglet_turing_id ); ?>-answer"><?php esc_html_e( 'Answer generated from this site', 'viglet-turing-search' ); ?></h2>
		<div class="viglet-turing-search__answer-body">
			<div class="viglet-turing-search__answer-text" data-wp-watch="callbacks.renderAnswer" data-wp-on--click="actions.answerCitationClicked"></div>
			<ol class="viglet-turing-search__sources" aria-label="<?php esc_attr_e( 'Sources', 'viglet-turing-search' ); ?>" hidden data-wp-bind--hidden="!state.answerSources.length">
				<template data-wp-each--source="state.answerSources" data-wp-each-key="context.source.key">
					<li class="viglet-turing-search__source" data-wp-bind--value="context.source.number">
						<a data-wp-bind--href="context.source.url" data-wp-on--click="actions.citationClicked">
							<span class="viglet-turing-search__source-title" data-wp-text="context.source.title"></span>
							<span class="viglet-turing-search__source-host" data-wp-text="context.source.host"></span>
						</a>
					</li>
				</template>
			</ol>
		</div>
		<p class="viglet-turing-search__answer-feedback" data-wp-bind--hidden="state.answerRated">
			<?php esc_html_e( 'Was this helpful?', 'viglet-turing-search' ); ?>
			<button type="button" class="viglet-turing-search__link" data-wp-on--click="actions.answerHelpful"><?php esc_html_e( 'Yes', 'viglet-turing-search' ); ?></button>
			<button type="button" class="viglet-turing-search__link" data-wp-on--click="actions.answerNotHelpful"><?php esc_html_e( 'No', 'viglet-turing-search' ); ?></button>
		</p>
		<p class="viglet-turing-search__answer-feedback" role="status" hidden data-wp-bind--hidden="!state.answerRated"><?php esc_html_e( 'Thank you.', 'viglet-turing-search' ); ?></p>
		<p class="viglet-turing-search__answer-continue" hidden data-wp-bind--hidden="!state.canContinue">
			<button type="button" class="viglet-turing-search__link" data-wp-on--click="actions.continueInAssistant"><?php esc_html_e( 'Ask a follow-up in the assistant', 'viglet-turing-search' ); ?></button>
		</p>
		<p class="viglet-turing-search__answer-deeper" hidden data-wp-bind--hidden="!state.canGoDeeper">
			<button type="button" class="viglet-turing-search__link" data-wp-on--click="actions.goDeeper"><?php esc_html_e( 'Go deeper', 'viglet-turing-search' ); ?></button>
		</p>
	</section>
	<section class="viglet-turing-search__research" aria-labelledby="<?php echo esc_attr( $viglet_turing_id ); ?>-research" hidden data-wp-bind--hidden="!state.researchOpen" data-wp-bind--aria-busy="state.researchStreaming">
		<h2 class="viglet-turing-search__answer-label" id="<?php echo esc_attr( $viglet_turing_id ); ?>-research"><?php esc_html_e( 'Research generated from this site', 'viglet-turing-search' ); ?></h2>
		<p class="viglet-turing-search__research-question" data-wp-text="state.researchAsked"></p>
		<p class="viglet-turing-search__research-summary" data-wp-text="state.research.summary"></p>
		<p class="viglet-turing-search__research-planning" role="status" hidden data-wp-bind--hidden="!state.researchPlanning"><?php esc_html_e( 'Planning the research…', 'viglet-turing-search' ); ?></p>
		<ol class="viglet-turing-search__research-steps" aria-label="<?php esc_attr_e( 'Research steps', 'viglet-turing-search' ); ?>">
			<template data-wp-each--step="state.research.steps" data-wp-each-key="context.step.key">
				<li data-wp-class--is-done="context.step.done" data-wp-class--is-empty="context.step.empty" data-wp-text="context.step.question"></li>
			</template>
		</ol>
		<template data-wp-each--section="state.research.sections" data-wp-each-key="context.section.key">
			<section class="viglet-turing-search__research-section">
				<h3 data-wp-text="context.section.title"></h3>
				<div class="viglet-turing-search__answer-text" data-wp-watch="callbacks.renderResearchSection" data-wp-on--click="actions.researchCitationClicked"></div>
			</section>
		</template>
		<div class="viglet-turing-search__research-timeline" hidden data-wp-bind--hidden="!state.hasResearchTimeline">
			<h3><?php esc_html_e( 'Timeline', 'viglet-turing-search' ); ?></h3>
			<ol>
				<template data-wp-each--entry="state.research.timeline" data-wp-each-key="context.entry.key">
					<li><time data-wp-bind--datetime="context.entry.date" data-wp-text="context.entry.label"></time> <a data-wp-bind--href="context.entry.url" data-wp-text="context.entry.title"></a></li>
				</template>
			</ol>
		</div>
		<div class="viglet-turing-search__research-uncovered" hidden data-wp-bind--hidden="!state.hasResearchUncovered">
			<h3><?php esc_html_e( 'What the sources don’t cover', 'viglet-turing-search' ); ?></h3>
			<ul>
				<template data-wp-each--gap="state.research.uncovered">
					<li data-wp-text="context.gap"></li>
				</template>
			</ul>
		</div>
		<ol class="viglet-turing-search__sources viglet-turing-search__sources--grid" aria-label="<?php esc_attr_e( 'Sources', 'viglet-turing-search' ); ?>">
			<template data-wp-each--source="state.research.sources" data-wp-each-key="context.source.key">
				<li class="viglet-turing-search__source" data-wp-bind--value="context.source.number">
					<a data-wp-bind--href="context.source.url">
						<span class="viglet-turing-search__source-title" data-wp-text="context.source.title"></span>
						<span class="viglet-turing-search__source-host" data-wp-text="context.source.host"></span>
					</a>
				</li>
			</template>
		</ol>
		<p class="viglet-turing-search__answer-feedback" hidden data-wp-bind--hidden="!state.canRateResearch">
			<?php esc_html_e( 'Was this helpful?', 'viglet-turing-search' ); ?>
			<button type="button" class="viglet-turing-search__link" data-wp-on--click="actions.researchHelpful"><?php esc_html_e( 'Yes', 'viglet-turing-search' ); ?></button>
			<button type="button" class="viglet-turing-search__link" data-wp-on--click="actions.researchNotHelpful"><?php esc_html_e( 'No', 'viglet-turing-search' ); ?></button>
		</p>
		<p class="viglet-turing-search__answer-feedback" role="status" hidden data-wp-bind--hidden="!state.researchRated"><?php esc_html_e( 'Thank you.', 'viglet-turing-search' ); ?></p>
		<div class="viglet-turing-search__research-declined" hidden data-wp-bind--hidden="!state.researchRefusalShown" data-wp-watch="callbacks.renderResearchDecline"></div>
		<p class="viglet-turing-search__research-failed" role="status" hidden data-wp-bind--hidden="!state.researchFailed"><?php esc_html_e( 'The research could not be finished right now. Try again in a moment.', 'viglet-turing-search' ); ?></p>
		<p>
			<button type="button" class="viglet-turing-search__link" data-wp-on--click="actions.closeResearch"><?php esc_html_e( 'Close the research', 'viglet-turing-search' ); ?></button>
		</p>
	</section>
<?php endif; ?>
