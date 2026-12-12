<?php
/**
 * A piece of the Turing search block (D185). AI mode (T1375): a tab beside "All" that turns the
 * results page into a conversation over the same query, each answer with the sources it cites
 * beside it, and follow-ups at its foot. Hidden until Turing says chat is on for the site.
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
<?php if ( ! empty( $attributes['aiMode'] ) ) : ?>
	<div class="viglet-turing-search__modes" role="tablist" aria-label="<?php esc_attr_e( 'Search mode', 'viglet-turing-search' ); ?>" hidden data-wp-bind--hidden="!state.aiAvailable">
		<button type="button" role="tab" class="viglet-turing-search__mode" id="<?php echo esc_attr( $viglet_turing_id ); ?>-all" aria-selected="true" data-wp-bind--aria-selected="!state.aiActive" data-wp-on--click="actions.showAll"><?php esc_html_e( 'All', 'viglet-turing-search' ); ?></button>
		<button type="button" role="tab" class="viglet-turing-search__mode" id="<?php echo esc_attr( $viglet_turing_id ); ?>-ai-tab" aria-controls="<?php echo esc_attr( $viglet_turing_id ); ?>-ai" aria-selected="false" data-wp-bind--aria-selected="state.aiActive" data-wp-on--click="actions.showAi"><?php esc_html_e( 'AI mode', 'viglet-turing-search' ); ?></button>
	</div>
	<section class="viglet-turing-search__ai" id="<?php echo esc_attr( $viglet_turing_id ); ?>-ai" role="tabpanel" aria-labelledby="<?php echo esc_attr( $viglet_turing_id ); ?>-ai-tab" hidden data-wp-bind--hidden="!state.aiActive">
		<?php
		// Turing T1472: past conversations, kept in this browser only, when the block keeps them.
		?>
		<div class="viglet-turing-search__ai-history" hidden data-wp-bind--hidden="!state.aiHistory.length">
			<button type="button" class="viglet-turing-search__ai-history-toggle" aria-expanded="false" aria-controls="<?php echo esc_attr( $viglet_turing_id ); ?>-ai-history" data-wp-bind--aria-expanded="state.aiHistoryOpen" data-wp-bind--disabled="state.aiStreaming" data-wp-on--click="actions.aiHistoryToggle"><?php esc_html_e( 'History', 'viglet-turing-search' ); ?></button>
			<div class="viglet-turing-search__ai-history-panel" id="<?php echo esc_attr( $viglet_turing_id ); ?>-ai-history" hidden data-wp-bind--hidden="!state.aiHistoryOpen">
				<p class="viglet-turing-search__ai-history-note"><?php esc_html_e( 'Kept in this browser, on this device only. Nothing is stored on the server.', 'viglet-turing-search' ); ?></p>
				<ul class="viglet-turing-search__ai-history-list" aria-label="<?php esc_attr_e( 'Past conversations', 'viglet-turing-search' ); ?>">
					<template data-wp-each--entry="state.aiHistory" data-wp-each-key="context.entry.id">
						<li class="viglet-turing-search__ai-history-entry">
							<button type="button" class="viglet-turing-search__ai-history-open" data-wp-on--click="actions.aiHistoryOpenEntry">
								<span class="viglet-turing-search__ai-history-title" data-wp-text="context.entry.title"></span>
								<span class="viglet-turing-search__ai-history-when" data-wp-text="context.entry.when"></span>
							</button>
							<button type="button" class="viglet-turing-search__ai-history-delete" data-wp-bind--aria-label="context.entry.deleteLabel" data-wp-on--click="actions.aiHistoryDelete"><span aria-hidden="true">×</span></button>
						</li>
					</template>
				</ul>
				<button type="button" class="viglet-turing-search__ai-history-clear" data-wp-on--click="actions.aiHistoryClear"><?php esc_html_e( 'Clear history', 'viglet-turing-search' ); ?></button>
			</div>
		</div>
		<ol class="viglet-turing-search__ai-thread" role="log" aria-label="<?php esc_attr_e( 'Conversation', 'viglet-turing-search' ); ?>" data-wp-bind--aria-busy="state.aiStreaming">
			<template data-wp-each--turn="state.aiTurns" data-wp-each-key="context.turn.id">
				<li class="viglet-turing-search__ai-turn">
					<p class="viglet-turing-search__ai-question" data-wp-text="context.turn.question"></p>
					<div class="viglet-turing-search__ai-filters" hidden data-wp-bind--hidden="!context.turn.chips.length">
						<span class="screen-reader-text"><?php esc_html_e( 'Filters read from the question:', 'viglet-turing-search' ); ?></span>
						<ul class="viglet-turing-search__ai-chips">
							<template data-wp-each--chip="context.turn.chips" data-wp-each-key="context.chip.key">
								<li>
									<button type="button" class="viglet-turing-search__chip viglet-turing-search__ai-chip" data-wp-on--click="actions.aiDropFilter" data-wp-bind--disabled="state.aiStreaming">
										<span data-wp-text="context.chip.label"></span>
										<span aria-hidden="true">×</span>
										<span class="screen-reader-text"><?php esc_html_e( 'Ask again without this filter', 'viglet-turing-search' ); ?></span>
									</button>
								</li>
							</template>
						</ul>
						<a class="viglet-turing-search__ai-results" data-wp-bind--href="context.turn.resultsHref"><?php esc_html_e( 'See these results', 'viglet-turing-search' ); ?></a>
					</div>
					<div class="viglet-turing-search__ai-body">
						<div class="viglet-turing-search__ai-answer" data-wp-watch="callbacks.renderAiAnswer"></div>
						<ol class="viglet-turing-search__ai-sources" aria-label="<?php esc_attr_e( 'Sources', 'viglet-turing-search' ); ?>" hidden data-wp-bind--hidden="!context.turn.sources.length">
							<template data-wp-each--source="context.turn.sources" data-wp-each-key="context.source.key">
								<li class="viglet-turing-search__ai-source" data-wp-bind--value="context.source.number">
									<a data-wp-bind--href="context.source.url">
										<span class="viglet-turing-search__ai-source-title" data-wp-text="context.source.title"></span>
										<span class="viglet-turing-search__ai-source-host" data-wp-text="context.source.host"></span>
									</a>
								</li>
							</template>
						</ol>
					</div>
				</li>
			</template>
		</ol>
		<ul class="viglet-turing-search__ai-followups" aria-label="<?php esc_attr_e( 'Suggested follow-ups', 'viglet-turing-search' ); ?>" hidden data-wp-bind--hidden="!state.aiFollowups.length">
			<template data-wp-each--followup="state.aiFollowups" data-wp-each-key="context.followup">
				<li><button type="button" class="viglet-turing-search__ai-followup" data-wp-on--click="actions.aiFollowup" data-wp-bind--disabled="state.aiStreaming" data-wp-text="context.followup"></button></li>
			</template>
		</ul>
		<?php
		// Turing T1460: AI mode opened with no question offers the first ones the Site assistant would.
		?>
		<ul class="viglet-turing-search__ai-followups viglet-turing-search__ai-starters" aria-label="<?php esc_attr_e( 'Questions to start with', 'viglet-turing-search' ); ?>" hidden data-wp-bind--hidden="!state.aiStarting">
			<template data-wp-each--starter="state.aiStarters" data-wp-each-key="context.starter">
				<li><button type="button" class="viglet-turing-search__ai-followup" data-wp-on--click="actions.aiStart" data-wp-bind--disabled="state.aiStreaming" data-wp-text="context.starter"></button></li>
			</template>
		</ul>
		<?php
		// Turing T1476: the composer stays at the foot of the screen while the thread scrolls
		// above it, as in a chat: the AI note and New conversation on one small line, then one
		// field with its Send button inside.
		?>
		<div class="viglet-turing-search__ai-composer">
			<div class="viglet-turing-search__ai-meta">
				<?php
				// Turing T1460: before any question there is no answer yet to say anything about.
				// Turing T1466: the Site assistant's note, so the viglet_turing_assistant_disclaimer
				// filter reaches it too.
				?>
				<p class="viglet-turing-search__ai-generated" hidden data-wp-bind--hidden="!state.aiAsked"><?php echo esc_html( ( new Viglet_Turing_Assistant() )->disclaimer( '', 'ai_mode' ) ); ?></p>
				<?php
				// Turing T1471: start over, as the Site assistant's panel does, once there is a turn.
				?>
				<button type="button" class="viglet-turing-search__ai-restart" hidden data-wp-bind--hidden="!state.aiAsked" data-wp-bind--disabled="state.aiStreaming" data-wp-on--click="actions.aiRestart"><?php esc_html_e( 'New conversation', 'viglet-turing-search' ); ?></button>
			</div>
			<form class="viglet-turing-search__ai-form" data-wp-on--submit="actions.aiAsk">
				<label class="screen-reader-text" for="<?php echo esc_attr( $viglet_turing_id ); ?>-ai-question">
					<span hidden data-wp-bind--hidden="!state.aiAsked"><?php esc_html_e( 'Ask a follow-up', 'viglet-turing-search' ); ?></span>
					<span data-wp-bind--hidden="state.aiAsked"><?php esc_html_e( 'Ask a question', 'viglet-turing-search' ); ?></span>
				</label>
				<input
					type="text"
					id="<?php echo esc_attr( $viglet_turing_id ); ?>-ai-question"
					autocomplete="off"
					placeholder="<?php esc_attr_e( 'Ask a question', 'viglet-turing-search' ); ?>"
					data-wp-bind--placeholder="state.aiPlaceholder"
					data-wp-bind--value="state.aiQuestion"
					data-wp-on--input="actions.aiType"
				/>
				<button type="submit" class="viglet-turing-search__ai-send" aria-label="<?php esc_attr_e( 'Send', 'viglet-turing-search' ); ?>" data-wp-bind--disabled="state.aiStreaming"></button>
			</form>
			<p class="viglet-turing-search__ai-status" role="status" data-wp-text="state.aiStatus"></p>
		</div>
	</section>
<?php endif; ?>
