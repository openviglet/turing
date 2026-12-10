<?php
/**
 * The Site assistant block (D175), server side: a button that opens a chat with Turing over
 * this site's content, driven by src/public/assistant.js. Hidden until Turing says chat is on.
 * Viglet_Turing_Assistant renders it in a corner of every page too, with `floating`.
 *
 * @package Viglet_Turing
 *
 * @var array $attributes The block's attributes.
 */

if ( ! defined( 'ABSPATH' ) ) {
	exit;
}

$viglet_turing_id          = wp_unique_id( 'viglet-turing-assistant-' );
$viglet_turing_heading     = '' !== (string) ( $attributes['heading'] ?? '' ) ? (string) $attributes['heading'] : __( 'Ask this site', 'viglet-turing-search' );
$viglet_turing_assistant   = new Viglet_Turing_Assistant();
$viglet_turing_suggestions = $viglet_turing_assistant->suggestions( (string) ( $attributes['suggestions'] ?? '' ) );
// On a product's page (or any indexed post's), the question is about it (D242): Turing reads
// its document first. The conversation lasts across pages, so each turn names its own page.
$viglet_turing_indexer = new Viglet_Turing_Indexer();
$viglet_turing_subject = $viglet_turing_indexer->subject();
// Where an answer that cites many posts sends the visitor for all of them (T1258).
$viglet_turing_results = ( new Viglet_Turing_Native_Search() )->search_page();

wp_interactivity_state(
	'viglet-turing/assistant',
	array(
		'available'   => false,
		'question'    => '',
		'messages'    => array(),
		'streaming'   => false,
		'status'      => '',
		'thinking'    => __( 'Reading this site’s content…', 'viglet-turing-search' ),
		'failed'      => __( 'The assistant could not answer right now. Try again in a moment.', 'viglet-turing-search' ),
		// A spent AI budget, with its reset when the site knows it (D336).
		'paused'      => Viglet_Turing_AI_Quota::visitor_line(),
		// Asking too often in a short time: try again shortly (Turing T1424).
		'rateLimited' => Viglet_Turing_AI_Quota::visitor_rate_limited(),
		'documentId'  => $viglet_turing_subject ? $viglet_turing_indexer->build_doc_id( $viglet_turing_subject->ID ) : '',
		// A chat flow's form (T1259): its select's empty choice and its submit button.
		'chooseOne'   => __( 'Choose one', 'viglet-turing-search' ),
		'sendLabel'   => __( 'Send', 'viglet-turing-search' ),
		'searchPage'  => $viglet_turing_results['searchPage'],
		'queryParam'  => $viglet_turing_results['queryParam'],
		// The search page in AI mode (T1375): the conversation can go on there, with room for
		// its sources and an address of its own. Empty when that page has no AI mode.
		'aiModePage'  => $viglet_turing_results['aiMode'] ? $viglet_turing_results['searchPage'] : '',
		// The search page whose answer opens a research (Turing T1404b): Go deeper goes there.
		// Empty when that page's search block shows no answer.
		'deeperPage'  => $viglet_turing_results['research'] ? $viglet_turing_results['searchPage'] : '',
	)
);
$viglet_turing_context = (string) wp_json_encode(
	array(
		'suggestions' => array_map(
			static fn ( string $text ) => array(
				'key'  => $text,
				'text' => $text,
			),
			$viglet_turing_suggestions
		),
	)
);
?>
<div
	<?php echo wp_kses_data( get_block_wrapper_attributes( array( 'class' => 'viglet-turing-assistant' . ( empty( $attributes['floating'] ) ? '' : ' is-floating' ) ) ) ); ?>
	data-wp-interactive="viglet-turing/assistant"
	data-wp-context="<?php echo esc_attr( $viglet_turing_context ); ?>"
	data-wp-init="callbacks.init"
	hidden
	data-wp-bind--hidden="!state.available"
>
	<button type="button" class="wp-element-button viglet-turing-assistant__open" aria-haspopup="dialog" data-wp-on--click="actions.open"><?php echo esc_html( $viglet_turing_heading ); ?></button>
	<dialog class="viglet-turing-assistant__dialog" aria-labelledby="<?php echo esc_attr( $viglet_turing_id ); ?>-heading" data-wp-on--click="actions.backdrop">
		<div class="viglet-turing-assistant__head">
			<h2 id="<?php echo esc_attr( $viglet_turing_id ); ?>-heading"><?php echo esc_html( $viglet_turing_heading ); ?></h2>
			<button type="button" class="viglet-turing-assistant__restart" data-wp-on--click="actions.restart" data-wp-bind--disabled="!state.messages.length"><?php esc_html_e( 'New conversation', 'viglet-turing-search' ); ?></button>
			<button type="button" class="viglet-turing-assistant__close" data-wp-on--click="actions.close" aria-label="<?php esc_attr_e( 'Close', 'viglet-turing-search' ); ?>">&times;</button>
		</div>
		<p class="viglet-turing-assistant__generated"><?php echo esc_html( $viglet_turing_assistant->disclaimer( (string) ( $attributes['disclaimer'] ?? '' ) ) ); ?></p>
		<div class="viglet-turing-assistant__log" role="log" aria-label="<?php esc_attr_e( 'Conversation', 'viglet-turing-search' ); ?>" data-wp-bind--aria-busy="state.streaming"><ol>
			<template data-wp-each--message="state.messages" data-wp-each-key="context.message.id">
				<li class="viglet-turing-assistant__message" data-wp-class--is-visitor="context.message.visitor">
					<div class="viglet-turing-assistant__text" data-wp-watch="callbacks.renderMessage"></div>
					<ol class="viglet-turing-assistant__sources" aria-label="<?php esc_attr_e( 'Sources it used', 'viglet-turing-search' ); ?>" hidden data-wp-bind--hidden="!context.message.sources.length">
						<template data-wp-each--source="context.message.sources" data-wp-each-key="context.source.url">
							<li class="viglet-turing-assistant__source" data-wp-bind--value="context.source.number"><a data-wp-bind--href="context.source.url" data-wp-text="context.source.title"></a></li>
						</template>
					</ol>
					<ul class="viglet-turing-assistant__choices" aria-label="<?php esc_attr_e( 'Choices', 'viglet-turing-search' ); ?>" hidden data-wp-bind--hidden="!context.message.choices.length">
						<template data-wp-each--choice="context.message.choices" data-wp-each-key="context.choice.key">
							<li><button type="button" data-wp-on--click="actions.choose" data-wp-bind--disabled="state.streaming" data-wp-text="context.choice.text"></button></li>
						</template>
					</ul>
					<form class="viglet-turing-assistant__flow-form" data-id="<?php echo esc_attr( $viglet_turing_id ); ?>" hidden data-wp-bind--hidden="!context.message.form" data-wp-watch="callbacks.renderForm" data-wp-on--submit="actions.submitForm"></form>
					<p class="viglet-turing-assistant__more" hidden data-wp-bind--hidden="!context.message.more"><a data-wp-bind--href="context.message.more"><?php esc_html_e( 'See every result for this question', 'viglet-turing-search' ); ?></a></p>
					<p class="viglet-turing-assistant__feedback" hidden data-wp-bind--hidden="!context.message.canRate">
						<?php esc_html_e( 'Was this helpful?', 'viglet-turing-search' ); ?>
						<button type="button" data-wp-on--click="actions.helpful"><?php esc_html_e( 'Yes', 'viglet-turing-search' ); ?></button>
						<button type="button" data-wp-on--click="actions.notHelpful"><?php esc_html_e( 'No', 'viglet-turing-search' ); ?></button>
					</p>
					<p class="viglet-turing-assistant__feedback" role="status" hidden data-wp-bind--hidden="!context.message.rated"><?php esc_html_e( 'Thank you.', 'viglet-turing-search' ); ?></p>
				</li>
			</template>
		</ol></div>
		<div class="viglet-turing-assistant__suggestions" hidden data-wp-bind--hidden="!state.suggesting">
			<p><?php esc_html_e( 'Try asking', 'viglet-turing-search' ); ?></p>
			<ul>
				<template data-wp-each--suggestion="context.suggestions" data-wp-each-key="context.suggestion.key">
					<li><button type="button" data-wp-on--click="actions.suggest" data-wp-text="context.suggestion.text"></button></li>
				</template>
			</ul>
		</div>
		<form class="viglet-turing-assistant__form" data-wp-on--submit="actions.ask">
			<label for="<?php echo esc_attr( $viglet_turing_id ); ?>"><?php esc_html_e( 'Your question', 'viglet-turing-search' ); ?></label>
			<input
				type="text"
				id="<?php echo esc_attr( $viglet_turing_id ); ?>"
				autocomplete="off"
				data-wp-bind--value="state.question"
				data-wp-on--input="actions.type"
			/>
			<button type="submit" class="wp-element-button" data-wp-bind--disabled="state.streaming"><?php esc_html_e( 'Send', 'viglet-turing-search' ); ?></button>
		</form>
		<p class="viglet-turing-assistant__status" role="status" data-wp-text="state.status"></p>
		<p class="viglet-turing-assistant__continue" hidden data-wp-bind--hidden="!state.canContinue">
			<button type="button" class="viglet-turing-assistant__link" data-wp-on--click="actions.continueInAiMode"><?php esc_html_e( 'Continue in AI mode', 'viglet-turing-search' ); ?></button>
		</p>
		<p class="viglet-turing-assistant__continue" hidden data-wp-bind--hidden="!state.canGoDeeper">
			<button type="button" class="viglet-turing-assistant__link" data-wp-on--click="actions.goDeeper"><?php esc_html_e( 'Go deeper', 'viglet-turing-search' ); ?></button>
		</p>
	</dialog>
</div>
