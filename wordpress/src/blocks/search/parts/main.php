<?php
/**
 * A piece of the Turing search block (D185). The results: promoted ones, the list, and the loading, empty and error states.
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

// Where an empty search can send the visitor: the latest posts, from WordPress itself.
$viglet_turing_recent = array_map(
	static fn ( WP_Post $post ) => array(
		'title' => get_the_title( $post ),
		'url'   => get_permalink( $post ),
	),
	get_posts(
		array(
			'numberposts' => 3,
			'post_status' => 'publish',
		)
	)
);
?>
<div class="viglet-turing-search__main">
	<ol class="viglet-turing-search__spotlights" aria-label="<?php esc_attr_e( 'Featured', 'viglet-turing-search' ); ?>" hidden data-wp-bind--hidden="!state.hasSpotlights">
		<template data-wp-each--spot="state.spotlights" data-wp-each-key="context.spot.url">
			<li class="viglet-turing-search__result viglet-turing-search__result--featured">
				<div class="viglet-turing-search__body">
					<p class="viglet-turing-search__meta"><span class="viglet-turing-search__featured"><?php esc_html_e( 'Featured', 'viglet-turing-search' ); ?></span></p>
					<h2 class="viglet-turing-search__title"><a data-wp-bind--href="context.spot.url" data-wp-text="context.spot.title"></a></h2>
					<p class="viglet-turing-search__snippet" data-wp-text="context.spot.content"></p>
				</div>
			</li>
		</template>
	</ol>
	<ol class="viglet-turing-search__results" data-wp-bind--aria-busy="state.isLoading" data-wp-class--is-loading="state.isLoading">
		<template data-wp-each--result="state.results">
			<li class="viglet-turing-search__result" data-wp-bind--data-type="context.result.typeKey">
				<?php if ( $viglet_turing_show( 'showImage' ) ) : ?>
					<span class="viglet-turing-search__frame" hidden data-wp-bind--hidden="!context.result.image" data-wp-style--background-image="state.resultBackdrop">
						<img class="viglet-turing-search__image" alt="" loading="lazy" data-wp-bind--src="context.result.image" />
					</span>
				<?php endif; ?>
				<div class="viglet-turing-search__body">
					<?php if ( $viglet_turing_show( 'showType' ) || $viglet_turing_show( 'showDate' ) ) : ?>
						<p class="viglet-turing-search__meta">
							<?php if ( $viglet_turing_show( 'showType' ) ) : ?>
								<span class="viglet-turing-search__type" data-wp-text="context.result.type"></span>
							<?php endif; ?>
							<?php if ( $viglet_turing_show( 'showDate' ) ) : ?>
								<time data-wp-bind--hidden="!context.result.date" data-wp-bind--datetime="context.result.iso" data-wp-text="context.result.date"></time>
							<?php endif; ?>
						</p>
					<?php endif; ?>
					<?php
					// The sibling site a result comes from (D303).
					?>
					<p class="viglet-turing-search__origin" hidden data-wp-bind--hidden="!context.result.origin" data-wp-text="context.result.origin"></p>
					<h2 class="viglet-turing-search__title"><a data-wp-bind--href="context.result.url" data-wp-text="context.result.title" data-wp-on--click="actions.resultClicked" data-wp-on--auxclick="actions.resultClicked"></a></h2>
					<p class="viglet-turing-search__crumb" data-wp-text="context.result.crumb"></p>
					<?php
					// The other copies of one work, where the SN site folds by key (Turing T1479).
					?>
					<p class="viglet-turing-search__also" hidden data-wp-bind--hidden="!context.result.hasAlsoIn">
						<?php esc_html_e( 'Also on', 'viglet-turing-search' ); ?>
						<template data-wp-each--copy="context.result.alsoIn" data-wp-each-key="context.copy.key">
							<a class="viglet-turing-search__also-link" data-wp-bind--href="context.copy.url" data-wp-text="context.copy.label"></a>
						</template>
					</p>
					<?php if ( $viglet_turing_show( 'showSnippet' ) ) : ?>
						<p class="viglet-turing-search__snippet" data-wp-text="context.result.snippetText" data-wp-watch="callbacks.snippet"></p>
					<?php endif; ?>
					<?php
					// The mapped fields marked "Show on result cards" in Fields (D305).
					?>
					<dl class="viglet-turing-search__card-fields" hidden data-wp-bind--hidden="!context.result.hasFields">
						<template data-wp-each--line="context.result.fields" data-wp-each-key="context.line.field">
							<div class="viglet-turing-search__card-field">
								<dt data-wp-text="context.line.label"></dt>
								<dd data-wp-text="context.line.value"></dd>
							</div>
						</template>
					</dl>
					<?php if ( Viglet_Turing_WooCommerce::active() ) : ?>
						<?php
						// A WooCommerce product's price and "Add to cart" (D173).
						?>
						<div class="viglet-turing-search__shop" hidden data-wp-bind--hidden="!context.result.price">
							<p class="viglet-turing-search__price">
								<del hidden data-wp-bind--hidden="!context.result.regular"><span class="screen-reader-text"><?php esc_html_e( 'Was', 'viglet-turing-search' ); ?></span> <span data-wp-text="context.result.regular"></span></del>
								<span data-wp-text="context.result.price"></span>
							</p>
							<button type="button" class="wp-element-button viglet-turing-search__cart" data-wp-on--click="actions.addToCart" data-wp-bind--disabled="state.resultAdding" data-wp-bind--aria-label="context.result.cartLabel"><?php esc_html_e( 'Add to cart', 'viglet-turing-search' ); ?></button>
							<span class="viglet-turing-search__cart-status" role="status" data-wp-text="state.resultCartStatus"></span>
							<label class="viglet-turing-search__compare" hidden data-wp-bind--hidden="!state.canCompare">
								<input type="checkbox" data-wp-bind--aria-label="context.result.compareFor" data-wp-bind--checked="state.compared" data-wp-bind--disabled="state.compareFull" data-wp-on--change="actions.toggleCompare" />
								<?php esc_html_e( 'Compare', 'viglet-turing-search' ); ?>
							</label>
						</div>
					<?php endif; ?>
				</div>
			</li>
		</template>
	</ol>
	<?php if ( Viglet_Turing_WooCommerce::active() ) : ?>
		<p class="viglet-turing-search__compare-bar" hidden data-wp-bind--hidden="!state.compareReady">
			<a class="wp-element-button" data-wp-bind--href="state.compareUrl" data-wp-text="state.compareText"></a>
		</p>
	<?php endif; ?>

	<ol class="viglet-turing-search__skeleton" aria-hidden="true" hidden data-wp-bind--hidden="!state.showSkeleton">
		<li></li>
		<li></li>
		<li></li>
	</ol>

	<div class="viglet-turing-search__empty" hidden data-wp-bind--hidden="!state.isEmpty">
		<?php if ( $viglet_turing_recent ) : ?>
			<p><?php esc_html_e( 'Or start from the latest posts:', 'viglet-turing-search' ); ?></p>
			<ul>
				<?php foreach ( $viglet_turing_recent as $viglet_turing_post ) : ?>
					<li><a href="<?php echo esc_url( $viglet_turing_post['url'] ); ?>"><?php echo esc_html( $viglet_turing_post['title'] ); ?></a></li>
				<?php endforeach; ?>
			</ul>
		<?php endif; ?>
	</div>

	<div class="viglet-turing-search__error" hidden data-wp-bind--hidden="!state.isError">
		<button type="button" class="wp-element-button" data-wp-on--click="actions.retry"><?php esc_html_e( 'Try again', 'viglet-turing-search' ); ?></button>
		<a data-wp-bind--href="state.wordpressSearchUrl"><?php esc_html_e( 'Search with WordPress instead', 'viglet-turing-search' ); ?></a>
	</div>
</div>
