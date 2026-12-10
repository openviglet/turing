<?php
/**
 * The settings page, included by Viglet_Turing_Admin::render_settings_page().
 *
 * Variables available: $settings (array), $post_types (WP_Post_Type[]).
 *
 * @package Viglet_Turing
 */

if ( ! defined( 'ABSPATH' ) ) {
	exit;
}

/**
 * Set by the method that includes this view.
 *
 * @var array          $settings
 * @var WP_Post_Type[] $post_types
 */
?>
<div class="wrap viglet-turing-wrap">
	<div class="viglet-turing-header">
		<div class="viglet-turing-header__inner">
			<h1>
				<span class="dashicons dashicons-search"></span>
				<?php esc_html_e( 'Viglet Turing Search', 'viglet-turing-search' ); ?>
			</h1>
			<span class="viglet-turing-version">v<?php echo esc_html( VIGLET_TURING_VERSION ); ?></span>
		</div>
		<p class="viglet-turing-header__desc">
			<?php esc_html_e( 'Integrate WordPress with Viglet Turing search engine for powerful content indexing and search.', 'viglet-turing-search' ); ?>
		</p>
	</div>

	<div class="viglet-turing-content">
		<div class="viglet-turing-tabs">
			<nav class="viglet-turing-tabs__nav">
				<a href="#connection" class="viglet-turing-tab active" data-tab="connection">
					<span class="dashicons dashicons-admin-site-alt3"></span>
					<?php esc_html_e( 'Connection', 'viglet-turing-search' ); ?>
				</a>
				<a href="#indexing" class="viglet-turing-tab" data-tab="indexing">
					<span class="dashicons dashicons-database-add"></span>
					<?php esc_html_e( 'Indexing', 'viglet-turing-search' ); ?>
				</a>
				<a href="#search" class="viglet-turing-tab" data-tab="search">
					<span class="dashicons dashicons-search"></span>
					<?php esc_html_e( 'Search', 'viglet-turing-search' ); ?>
				</a>
				<a href="#actions" class="viglet-turing-tab" data-tab="actions">
					<span class="dashicons dashicons-controls-play"></span>
					<?php esc_html_e( 'Actions', 'viglet-turing-search' ); ?>
				</a>
			</nav>
		</div>

		<form method="post" action="options.php" id="viglet-turing-settings-form">
			<?php
			settings_fields( 'viglet_turing_settings_group' );

			// A value set by wp-config.php or the environment is shown read-only, naming what sets it.
			$viglet_turing_sources  = Viglet_Turing_Settings::sources();
			$viglet_turing_locked   = static fn ( string $key ) => Viglet_Turing_Settings::is_overridden( $key ) ? 'readonly' : '';
			$viglet_turing_env_note = static function ( string $key ) use ( $viglet_turing_sources ) {
				if ( Viglet_Turing_Settings::is_overridden( $key ) ) {
					printf(
						'<p class="description"><strong>%s</strong></p>',
						esc_html(
							sprintf(
								/* translators: %s: the constant or environment variable's name. */
								__( 'Set by %s outside WordPress; change it there.', 'viglet-turing-search' ),
								$viglet_turing_sources[ $key ]['name']
							)
						)
					);
				}
			};
			?>

			<!-- Connection Tab -->
			<div class="viglet-turing-panel" id="panel-connection">
				<div class="viglet-turing-card">
					<div class="viglet-turing-card__header">
						<h2><?php esc_html_e( 'Server Connection', 'viglet-turing-search' ); ?></h2>
						<p><?php esc_html_e( 'Configure the connection to your Viglet Turing server.', 'viglet-turing-search' ); ?></p>
					</div>
					<div class="viglet-turing-card__body">
						<div class="viglet-turing-field">
							<label for="server_url"><?php esc_html_e( 'Server URL', 'viglet-turing-search' ); ?></label>
							<input type="url" id="server_url"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[server_url]"
									value="<?php echo esc_attr( $settings['server_url'] ); ?>"
									class="regular-text" <?php echo esc_attr( $viglet_turing_locked( 'server_url' ) ); ?>
									placeholder="http://localhost:2700" />
							<p class="description"><?php esc_html_e( 'The full URL of your Viglet Turing server (e.g., http://localhost:2700).', 'viglet-turing-search' ); ?></p>
							<?php $viglet_turing_env_note( 'server_url' ); ?>
						</div>

						<div class="viglet-turing-field">
							<label for="site_name"><?php esc_html_e( 'Site Name', 'viglet-turing-search' ); ?></label>
							<input type="text" id="site_name"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[site_name]"
									value="<?php echo esc_attr( $settings['site_name'] ); ?>"
									class="regular-text" <?php echo esc_attr( $viglet_turing_locked( 'site_name' ) ); ?>
									placeholder="default" />
							<p class="description"><?php esc_html_e( 'The Viglet Turing Semantic Navigation site name to use for indexing and search.', 'viglet-turing-search' ); ?></p>
							<?php $viglet_turing_env_note( 'site_name' ); ?>
						</div>

						<div class="viglet-turing-field">
							<label for="site_key"><?php esc_html_e( 'Site Key', 'viglet-turing-search' ); ?></label>
							<input type="text" id="site_key"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[site_key]"
									value="<?php echo esc_attr( $settings['site_key'] ); ?>"
									class="regular-text" <?php echo esc_attr( $viglet_turing_locked( 'site_key' ) ); ?>
									placeholder="<?php echo esc_attr( ( new Viglet_Turing_Indexer( array_merge( $settings, array( 'site_key' => '' ) ) ) )->site_key() ); ?>" />
							<p class="description"><?php esc_html_e( 'Starts every document id and fills the site_key field, so several WordPress sites can share one SN site. Empty uses this site\'s address. Changing it needs an Index All.', 'viglet-turing-search' ); ?></p>
							<?php $viglet_turing_env_note( 'site_key' ); ?>
						</div>

						<div class="viglet-turing-field">
							<label for="search_site_keys"><?php esc_html_e( 'Also search these sites', 'viglet-turing-search' ); ?></label>
							<textarea id="search_site_keys" rows="3"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[search_site_keys]"
									class="large-text code" <?php echo esc_attr( $viglet_turing_locked( 'search_site_keys' ) ); ?>
									placeholder="<?php echo esc_attr( 'other-site | Other site | https://other.example.org' ); ?>"><?php echo esc_textarea( Viglet_Turing_Settings::search_sites_text( $settings['search_site_keys'] ?? array() ) ); ?></textarea>
							<p class="description"><?php esc_html_e( 'Other sites that publish into this SN site, one per line: its site key, then optionally a label and its address, separated by |. Searches here find their documents too, linked to their own site and marked with the label; indexing and deleting never touch them. Empty searches this site alone.', 'viglet-turing-search' ); ?></p>
							<?php $viglet_turing_env_note( 'search_site_keys' ); ?>
						</div>

						<div class="viglet-turing-field">
							<label for="api_key"><?php esc_html_e( 'API Key', 'viglet-turing-search' ); ?></label>
							<?php
							// The key is never printed back: the field stays empty and keeps the stored key unless one is typed.
							?>
							<input type="password" id="api_key"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[api_key]"
									value=""
									class="regular-text" <?php echo esc_attr( $viglet_turing_locked( 'api_key' ) ); ?>
									placeholder="<?php echo '' !== (string) $settings['api_key'] ? esc_attr__( 'A key is stored', 'viglet-turing-search' ) : ''; ?>"
									autocomplete="new-password" />
							<p class="description"><?php esc_html_e( 'Optional. API key for authentication with the Viglet Turing server.', 'viglet-turing-search' ); ?></p>
							<?php $viglet_turing_env_note( 'api_key' ); ?>
						</div>

						<div class="viglet-turing-field">
							<label for="public_url"><?php esc_html_e( 'Public Viglet Turing URL', 'viglet-turing-search' ); ?></label>
							<input type="url" id="public_url"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[public_url]"
									value="<?php echo esc_attr( $settings['public_url'] ); ?>"
									class="regular-text" <?php echo esc_attr( $viglet_turing_locked( 'public_url' ) ); ?> />
							<p class="description"><?php esc_html_e( 'Where visitors\' browsers reach Viglet Turing, when it differs from the Server URL this server uses. Empty uses the Server URL.', 'viglet-turing-search' ); ?></p>
							<?php $viglet_turing_env_note( 'public_url' ); ?>
						</div>

						<div class="viglet-turing-field-row">
							<div class="viglet-turing-field">
								<label for="locale"><?php esc_html_e( 'Locale', 'viglet-turing-search' ); ?></label>
								<?php $viglet_turing_env_note( 'locale' ); ?>
								<select id="locale" name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[locale]" <?php disabled( Viglet_Turing_Settings::is_overridden( 'locale' ) ); ?>>
									<?php
									$viglet_turing_locales = array(
										'en_US' => 'English (US)',
										'en_GB' => 'English (UK)',
										'pt_BR' => 'Portugu&ecirc;s (Brasil)',
										'pt_PT' => 'Portugu&ecirc;s (Portugal)',
										'es_ES' => 'Espa&ntilde;ol',
										'fr_FR' => 'Fran&ccedil;ais',
										'de_DE' => 'Deutsch',
										'it_IT' => 'Italiano',
										'ja_JP' => '&#26085;&#26412;&#35486;',
										'zh_CN' => '&#20013;&#25991;',
									);
									foreach ( $viglet_turing_locales as $viglet_turing_code => $viglet_turing_label ) :
										?>
										<option value="<?php echo esc_attr( $viglet_turing_code ); ?>" <?php selected( $settings['locale'], $viglet_turing_code ); ?>>
											<?php echo esc_html( $viglet_turing_label ); ?>
										</option>
									<?php endforeach; ?>
								</select>
							</div>

							<div class="viglet-turing-field">
								<label for="source_app"><?php esc_html_e( 'Source App Identifier', 'viglet-turing-search' ); ?></label>
								<input type="text" id="source_app"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[source_app]"
										value="<?php echo esc_attr( $settings['source_app'] ); ?>"
										class="regular-text"
										placeholder="wordpress" />
							</div>
						</div>
					</div>

					<div class="viglet-turing-card__footer">
						<button type="button" id="viglet-turing-ping" class="button button-secondary">
							<span class="dashicons dashicons-migrate"></span>
							<?php esc_html_e( 'Test Connection', 'viglet-turing-search' ); ?>
						</button>
						<span id="viglet-turing-ping-result" class="viglet-turing-status"></span>
					</div>
				</div>
			</div>

			<!-- Indexing Tab -->
			<div class="viglet-turing-panel" id="panel-indexing" style="display:none;">
				<div class="viglet-turing-card">
					<div class="viglet-turing-card__header">
						<h2><?php esc_html_e( 'Content Indexing', 'viglet-turing-search' ); ?></h2>
						<p><?php esc_html_e( 'Choose which content types and metadata to index in Viglet Turing.', 'viglet-turing-search' ); ?></p>
					</div>
					<div class="viglet-turing-card__body">
						<h3><?php esc_html_e( 'Post Types', 'viglet-turing-search' ); ?></h3>
						<div class="viglet-turing-toggles">
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[index_posts]"
										value="1" <?php checked( $settings['index_posts'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label"><?php esc_html_e( 'Posts', 'viglet-turing-search' ); ?></span>
							</label>

							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[index_pages]"
										value="1" <?php checked( $settings['index_pages'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label"><?php esc_html_e( 'Pages', 'viglet-turing-search' ); ?></span>
							</label>

							<?php foreach ( $post_types as $type ) : ?>
								<label class="viglet-turing-toggle">
									<input type="checkbox"
											name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[index_custom_types][]"
											value="<?php echo esc_attr( $type->name ); ?>"
											<?php checked( in_array( $type->name, $settings['index_custom_types'] ?? array(), true ) ); ?> />
									<span class="viglet-turing-toggle__slider"></span>
									<span class="viglet-turing-toggle__label"><?php echo esc_html( $type->labels->name ); ?></span>
								</label>
							<?php endforeach; ?>
						</div>

						<hr class="viglet-turing-separator" />

						<h3><?php esc_html_e( 'Metadata', 'viglet-turing-search' ); ?></h3>
						<div class="viglet-turing-toggles">
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[index_categories]"
										value="1" <?php checked( $settings['index_categories'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label"><?php esc_html_e( 'Categories', 'viglet-turing-search' ); ?></span>
							</label>

							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[index_tags]"
										value="1" <?php checked( $settings['index_tags'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label"><?php esc_html_e( 'Tags', 'viglet-turing-search' ); ?></span>
							</label>

							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[index_comments]"
										value="1" <?php checked( $settings['index_comments'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label"><?php esc_html_e( 'Comments', 'viglet-turing-search' ); ?></span>
							</label>

							<?php
							// D309: the PDFs attached to the posts in search, their text read by Turing.
							?>
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[index_pdfs]"
										value="1" <?php checked( $settings['index_pdfs'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label"><?php esc_html_e( 'PDF files attached to them', 'viglet-turing-search' ); ?></span>
							</label>
						</div>

						<hr class="viglet-turing-separator" />

						<h3><?php esc_html_e( 'Advanced', 'viglet-turing-search' ); ?></h3>

						<div class="viglet-turing-field">
							<label for="index_custom_fields"><?php esc_html_e( 'Custom Fields', 'viglet-turing-search' ); ?></label>
							<input type="text" id="index_custom_fields"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[index_custom_fields]"
									value="<?php echo esc_attr( $settings['index_custom_fields'] ); ?>"
									class="regular-text"
									placeholder="field1, field2, field3" />
							<p class="description"><?php esc_html_e( 'Comma-separated list of custom field names to include in the index.', 'viglet-turing-search' ); ?></p>
						</div>

						<div class="viglet-turing-field">
							<label for="exclude_ids"><?php esc_html_e( 'Exclude Posts/Pages', 'viglet-turing-search' ); ?></label>
							<input type="text" id="exclude_ids"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[exclude_ids]"
									value="<?php echo esc_attr( $settings['exclude_ids'] ); ?>"
									class="regular-text"
									placeholder="1, 5, 23" />
							<p class="description"><?php esc_html_e( 'Comma-separated list of post/page IDs to exclude from indexing.', 'viglet-turing-search' ); ?></p>
						</div>

						<div class="viglet-turing-field-row">
							<div class="viglet-turing-field">
								<label for="batch_size"><?php esc_html_e( 'Batch Size', 'viglet-turing-search' ); ?></label>
								<input type="number" id="batch_size"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[batch_size]"
										value="<?php echo esc_attr( $settings['batch_size'] ); ?>"
										min="10" max="200" step="10" />
								<p class="description"><?php esc_html_e( 'Number of documents to send per batch (10-200).', 'viglet-turing-search' ); ?></p>
							</div>
						</div>

						<hr class="viglet-turing-separator" />

						<h3><?php esc_html_e( 'Automation', 'viglet-turing-search' ); ?></h3>
						<div class="viglet-turing-toggles">
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[auto_index]"
										value="1" <?php checked( $settings['auto_index'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label">
									<?php esc_html_e( 'Auto-index on publish', 'viglet-turing-search' ); ?>
									<small><?php esc_html_e( 'Automatically index content when published or updated.', 'viglet-turing-search' ); ?></small>
								</span>
							</label>

							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[auto_deindex]"
										value="1" <?php checked( $settings['auto_deindex'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label">
									<?php esc_html_e( 'Auto-remove on delete/unpublish', 'viglet-turing-search' ); ?>
									<small><?php esc_html_e( 'Automatically remove content from the index when trashed or unpublished.', 'viglet-turing-search' ); ?></small>
								</span>
							</label>
						</div>
					</div>
				</div>
			</div>

			<!-- Search Tab -->
			<div class="viglet-turing-panel" id="panel-search" style="display:none;">
				<div class="viglet-turing-card">
					<div class="viglet-turing-card__header">
						<h2><?php esc_html_e( 'Search Settings', 'viglet-turing-search' ); ?></h2>
						<p><?php esc_html_e( 'Configure how Viglet Turing search replaces the default WordPress search.', 'viglet-turing-search' ); ?></p>
					</div>
					<div class="viglet-turing-card__body">
						<div class="viglet-turing-toggles">
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[search_enabled]"
										value="1" <?php checked( $settings['search_enabled'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label">
									<?php esc_html_e( 'Replace WordPress search with Viglet Turing', 'viglet-turing-search' ); ?>
									<small><?php esc_html_e( 'When enabled, all search queries will be handled by the Viglet Turing search engine.', 'viglet-turing-search' ); ?></small>
								</span>
							</label>
						</div>

						<div class="viglet-turing-field">
							<label for="search_mode"><?php esc_html_e( 'Results page', 'viglet-turing-search' ); ?></label>
							<select id="search_mode" name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[search_mode]">
								<option value="theme" <?php selected( $settings['search_mode'], 'theme' ); ?>><?php esc_html_e( 'The theme\'s own search page (block and classic themes)', 'viglet-turing-search' ); ?></option>
								<option value="template" <?php selected( $settings['search_mode'], 'template' ); ?>><?php esc_html_e( 'The plugin\'s results page, with facets (classic themes)', 'viglet-turing-search' ); ?></option>
							</select>
							<p class="description"><?php esc_html_e( 'With the theme\'s page, Viglet Turing ranks the results and the theme shows them with its own header, footer and styles. If Viglet Turing does not answer, WordPress search answers instead.', 'viglet-turing-search' ); ?></p>
						</div>

						<hr class="viglet-turing-separator" />

						<div class="viglet-turing-field">
							<label for="results_per_page"><?php esc_html_e( 'Results Per Page', 'viglet-turing-search' ); ?></label>
							<input type="number" id="results_per_page"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[results_per_page]"
									value="<?php echo esc_attr( $settings['results_per_page'] ); ?>"
									min="1" max="100" />
						</div>

						<hr class="viglet-turing-separator" />

						<div class="viglet-turing-toggles">
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[instant_overlay]"
										value="1" <?php checked( $settings['instant_overlay'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label">
									<?php esc_html_e( 'Instant search from anywhere', 'viglet-turing-search' ); ?>
									<small><?php esc_html_e( 'Ctrl+K (⌘K on a Mac) and the theme\'s own search box open a search that answers as the visitor types.', 'viglet-turing-search' ); ?></small>
								</span>
							</label>
						</div>

						<div class="viglet-turing-field">
							<label for="overlay_layout"><?php esc_html_e( 'Instant search layout', 'viglet-turing-search' ); ?></label>
							<select id="overlay_layout" name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[overlay_layout]">
								<option value="list" <?php selected( $settings['overlay_layout'], 'list' ); ?>><?php esc_html_e( 'A list of titles', 'viglet-turing-search' ); ?></option>
								<option value="immersive" <?php selected( $settings['overlay_layout'], 'immersive' ); ?>><?php esc_html_e( 'Immersive: results by type, with images', 'viglet-turing-search' ); ?></option>
							</select>
							<p class="description"><?php esc_html_e( 'Immersive groups the results by type, each with its image, date and a link to all of that type, shows recent searches before anything is typed, and fills a phone\'s screen.', 'viglet-turing-search' ); ?></p>
							<label>
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[overlay_answers]"
										value="1" <?php checked( $settings['overlay_answers'], 1 ); ?> />
								<?php esc_html_e( 'Answer questions on top of the immersive layout (each answer is an LLM call)', 'viglet-turing-search' ); ?>
							</label>
						</div>

						<div class="viglet-turing-field">
							<label for="overlay_explore"><?php esc_html_e( 'Explore links', 'viglet-turing-search' ); ?></label>
							<textarea id="overlay_explore" rows="4" class="large-text code"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[overlay_explore]"
									aria-describedby="overlay_explore_help"
									placeholder="<?php echo esc_attr( "Events | /events/\nContact | /contact/" ); ?>"><?php echo esc_textarea( implode( "\n", array_map( static fn ( $viglet_turing_link ) => $viglet_turing_link['label'] . ' | ' . $viglet_turing_link['url'], Viglet_Turing_Native_Search::sanitize_explore( (array) $settings['overlay_explore'] ) ) ) ); ?></textarea>
							<p class="description" id="overlay_explore_help"><?php esc_html_e( 'Shown in the immersive layout before anything is typed, beside the recent and popular searches. One "Label | URL" per line, at most 8; the URL is a full http(s) address or a path on this site, such as /events/.', 'viglet-turing-search' ); ?></p>
						</div>

						<div class="viglet-turing-field">
							<label for="search_page"><?php esc_html_e( 'Full search page', 'viglet-turing-search' ); ?></label>
							<?php
							wp_dropdown_pages(
								array(
									'id'                => 'search_page',
									'name'              => esc_attr( VIGLET_TURING_OPTION ) . '[search_page]',
									'selected'          => (int) $settings['search_page'],
									'show_option_none'  => esc_html__( 'Automatic: the page with the Viglet Turing search block', 'viglet-turing-search' ),
									'option_none_value' => '0',
								)
							);
							?>
							<p class="description"><?php esc_html_e( 'Where Enter in the instant search goes, with the query. Without a page holding the Viglet Turing search block, the theme\'s search page answers.', 'viglet-turing-search' ); ?></p>
						</div>

						<div class="viglet-turing-field">
							<label for="search_url"><?php esc_html_e( 'Results page on another site', 'viglet-turing-search' ); ?></label>
							<input type="url" id="search_url"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[search_url]"
									value="<?php echo esc_attr( $settings['search_url'] ); ?>"
									class="regular-text" <?php echo esc_attr( $viglet_turing_locked( 'search_url' ) ); ?>
									placeholder="https://www.example.org/search/" />
							<p class="description"><?php esc_html_e( 'For a site that indexes into a search another site shows: the instant search, a search block without results and the theme\'s search box all send the query there. This site\'s own search results are then no longer replaced. Empty keeps searches here.', 'viglet-turing-search' ); ?></p>
							<?php $viglet_turing_env_note( 'search_url' ); ?>
						</div>
					</div>
				</div>

				<div class="viglet-turing-card">
					<div class="viglet-turing-card__header">
						<h2><?php esc_html_e( 'Search Analytics', 'viglet-turing-search' ); ?></h2>
						<p><?php esc_html_e( 'What the search block and the instant search report about the searches visitors make. Events carry the query, the result and its rank, never who the visitor is. Nothing is sent until the visitor allows statistics through a consent plugin that supports the WP Consent API.', 'viglet-turing-search' ); ?></p>
					</div>
					<div class="viglet-turing-card__body">
						<div class="viglet-turing-toggles">
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[track_clicks]"
										value="1" <?php checked( $settings['track_clicks'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label">
									<?php esc_html_e( 'Report result clicks to Viglet Turing', 'viglet-turing-search' ); ?>
									<small><?php esc_html_e( 'Viglet Turing counts which result was opened for each search, for its click-through rates. Viglet Turing records them only with search metrics turned on.', 'viglet-turing-search' ); ?></small>
								</span>
							</label>
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[analytics_ga]"
										value="1" <?php checked( $settings['analytics_ga'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label">
									<?php esc_html_e( 'Send search events to Google Analytics', 'viglet-turing-search' ); ?>
									<small><?php esc_html_e( 'Searches, searches with no results, refined searches and result clicks, through the Google tag or Tag Manager the site already loads.', 'viglet-turing-search' ); ?></small>
								</span>
							</label>
						</div>

						<div class="viglet-turing-field">
							<label for="ga_measurement_id"><?php esc_html_e( 'Measurement ID', 'viglet-turing-search' ); ?></label>
							<input type="text" id="ga_measurement_id"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[ga_measurement_id]"
									value="<?php echo esc_attr( $settings['ga_measurement_id'] ); ?>"
									placeholder="G-XXXXXXXXXX" spellcheck="false" autocomplete="off" />
							<p class="description"><?php esc_html_e( 'Optional. Leave it empty to send to whatever the Google tag is set up for.', 'viglet-turing-search' ); ?></p>
						</div>
					</div>
				</div>

				<div class="viglet-turing-card">
					<div class="viglet-turing-card__header">
						<h2><?php esc_html_e( 'Related Content', 'viglet-turing-search' ); ?></h2>
						<p><?php esc_html_e( 'The posts Viglet Turing finds most like the one being read. Add the Related content block anywhere, or have it follow the content of these post types:', 'viglet-turing-search' ); ?></p>
					</div>
					<div class="viglet-turing-card__body">
						<div class="viglet-turing-toggles">
							<?php foreach ( get_post_types( array( 'public' => true ), 'objects' ) as $viglet_turing_type ) : ?>
								<?php
								if ( 'attachment' === $viglet_turing_type->name ) {
									continue;
								}
								?>
								<label class="viglet-turing-toggle">
									<input type="checkbox"
											name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[related_after][]"
											value="<?php echo esc_attr( $viglet_turing_type->name ); ?>"
											<?php checked( in_array( $viglet_turing_type->name, (array) $settings['related_after'], true ) ); ?> />
									<span class="viglet-turing-toggle__slider"></span>
									<span class="viglet-turing-toggle__label"><?php echo esc_html( $viglet_turing_type->labels->name ); ?></span>
								</label>
							<?php endforeach; ?>
						</div>
					</div>
				</div>

				<div class="viglet-turing-card">
					<div class="viglet-turing-card__header">
						<h2><?php esc_html_e( 'Popular Searches', 'viglet-turing-search' ); ?></h2>
						<p><?php esc_html_e( 'The chips a search block shows under its box when "Show popular searches" is on: this week\'s most searched words, each checked to find something.', 'viglet-turing-search' ); ?></p>
					</div>
					<div class="viglet-turing-card__body">
						<div class="viglet-turing-field">
							<label for="trending_block"><?php esc_html_e( 'Never show', 'viglet-turing-search' ); ?></label>
							<textarea id="trending_block" rows="3"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[trending_block]"
									aria-describedby="trending_block_help"><?php echo esc_textarea( implode( "\n", (array) $settings['trending_block'] ) ); ?></textarea>
							<p class="description" id="trending_block_help"><?php esc_html_e( 'One word or phrase per line. A search holding any of them never becomes a chip.', 'viglet-turing-search' ); ?></p>
						</div>
						<div class="viglet-turing-field">
							<label for="trending_fallback"><?php esc_html_e( 'When there are none yet', 'viglet-turing-search' ); ?></label>
							<textarea id="trending_fallback" rows="3"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[trending_fallback]"
									aria-describedby="trending_fallback_help"><?php echo esc_textarea( implode( "\n", (array) $settings['trending_fallback'] ) ); ?></textarea>
							<p class="description" id="trending_fallback_help"><?php esc_html_e( 'One search per line, shown while the site has no popular searches of its own. Each is still checked to find something.', 'viglet-turing-search' ); ?></p>
						</div>
					</div>
				</div>

				<div class="viglet-turing-card">
					<div class="viglet-turing-card__header">
						<h2><?php esc_html_e( 'Generative AI', 'viglet-turing-search' ); ?></h2>
						<p><?php esc_html_e( 'Answers with sources and chat over this site\'s content, through Viglet Turing\'s Default AI Agent. Each answer is an LLM call billed to whoever runs Viglet Turing\'s AI provider.', 'viglet-turing-search' ); ?></p>
					</div>
					<div class="viglet-turing-card__body">
						<div class="viglet-turing-toggles">
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[generative_ai]"
										value="1" <?php checked( $settings['generative_ai'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label">
									<?php esc_html_e( 'Turn on generative AI for this site in Viglet Turing', 'viglet-turing-search' ); ?>
									<small><?php esc_html_e( 'Sent with the fields: on the next indexing run, or when the Fields screen is saved. An agent chosen for this site in Viglet Turing\'s console is kept; a site with none answers through the Default AI Agent. Turning it off here later leaves Viglet Turing\'s setting as it is.', 'viglet-turing-search' ); ?></small>
								</span>
							</label>
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[assistant_launcher]"
										value="1" <?php checked( $settings['assistant_launcher'], 1 ); ?> />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label">
									<?php esc_html_e( 'Site assistant on every page', 'viglet-turing-search' ); ?>
									<small><?php esc_html_e( 'A button in the corner of every page opens a chat that answers from this site\'s content and lists the sources it used. It shows only while Viglet Turing\'s chat is on for this site. Without it, place the Site assistant block where you want it.', 'viglet-turing-search' ); ?></small>
								</span>
							</label>
							<div class="viglet-turing-field">
								<label for="launcher_opens"><?php esc_html_e( 'The button opens', 'viglet-turing-search' ); ?></label>
								<select id="launcher_opens" name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[launcher_opens]" aria-describedby="launcher_opens_help">
									<option value="panel" <?php selected( $settings['launcher_opens'], 'panel' ); ?>><?php esc_html_e( 'The chat panel, over the page', 'viglet-turing-search' ); ?></option>
									<option value="ai_mode" <?php selected( $settings['launcher_opens'], 'ai_mode' ); ?>><?php esc_html_e( 'The search page in AI mode', 'viglet-turing-search' ); ?></option>
								</select>
								<p class="description" id="launcher_opens_help"><?php esc_html_e( 'AI mode needs a search page whose Turing search block has AI mode on; without one, the button opens the panel. The search page offers the same first questions the panel would.', 'viglet-turing-search' ); ?></p>
							</div>
							<label class="viglet-turing-toggle">
								<input type="checkbox"
										name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[entity_extraction]"
										value="1" <?php checked( $settings['entity_extraction'], 1 ); ?>
										aria-describedby="entity_extraction_help" />
								<span class="viglet-turing-toggle__slider"></span>
								<span class="viglet-turing-toggle__label">
									<?php esc_html_e( 'Find people, organisations and places in posts', 'viglet-turing-search' ); ?>
									<small id="entity_extraction_help"><?php esc_html_e( 'Viglet Turing\'s language model reads each post as it is indexed and lists the people, organisations and places it names, which the search block then offers as facets (label them on the Fields screen). Each post indexed is an LLM call. Needs generative AI, above: with it off, nothing is asked. Sent with the fields; posts indexed before get their names when they are reindexed.', 'viglet-turing-search' ); ?></small>
									<?php if ( ! empty( $settings['entity_extraction'] ) && ! Viglet_Turing_Mapping::declares_generative_ai( $settings ) ) : ?>
										<small class="viglet-turing-warning"><?php esc_html_e( 'Off until generative AI is turned on.', 'viglet-turing-search' ); ?></small>
									<?php endif; ?>
								</span>
							</label>
						</div>
						<div class="viglet-turing-field">
							<label for="name_variants"><?php esc_html_e( 'Name variants', 'viglet-turing-search' ); ?></label>
							<textarea id="name_variants" rows="4"
									name="<?php echo esc_attr( VIGLET_TURING_OPTION ); ?>[name_variants]"
									class="large-text"
									placeholder="<?php echo esc_attr( 'Marta Vilar | Vilar, Marta; M. Vilar' ); ?>"
									aria-describedby="name_variants_help"><?php echo esc_textarea( Viglet_Turing_Entities::variants_text( $settings['name_variants'] ?? array() ) ); ?></textarea>
							<p class="description" id="name_variants_help"><?php esc_html_e( 'One name per line: the name to show, a |, then the other ways posts write it, separated by ;. A post that writes a variant is listed under the name. Saved to Viglet Turing\'s Thesaurus for this site; posts already indexed follow once reindexed.', 'viglet-turing-search' ); ?></p>
							<?php
							$viglet_turing_sync = get_option( Viglet_Turing_Entities::SYNC_OPTION, array() );
							if ( is_array( $viglet_turing_sync ) && ! empty( $viglet_turing_sync['at'] ) ) :
								?>
								<p class="description" role="status">
									<?php
									if ( '' !== (string) ( $viglet_turing_sync['error'] ?? '' ) ) {
										/* translators: %s: why Turing did not take the name variants. */
										echo esc_html( sprintf( __( 'Not saved to Viglet Turing: %s', 'viglet-turing-search' ), $viglet_turing_sync['error'] ) );
									} else {
										/* translators: 1: how many names, 2: when they were saved. */
										echo esc_html( sprintf( _n( '%1$d name saved to Viglet Turing %2$s ago.', '%1$d names saved to Viglet Turing %2$s ago.', (int) $viglet_turing_sync['names'], 'viglet-turing-search' ), (int) $viglet_turing_sync['names'], human_time_diff( (int) $viglet_turing_sync['at'] ) ) );
									}
									?>
								</p>
							<?php endif; ?>
						</div>
					</div>
				</div>
			</div>

			<!-- Save Button (visible on settings tabs) -->
			<div class="viglet-turing-save" id="viglet-turing-save">
				<?php submit_button( __( 'Save Settings', 'viglet-turing-search' ), 'primary large', 'submit', false ); ?>
			</div>
		</form>

		<!-- Actions Tab (outside form) -->
		<div class="viglet-turing-panel" id="panel-actions" style="display:none;">
			<div class="viglet-turing-card">
				<div class="viglet-turing-card__header">
					<h2><?php esc_html_e( 'Indexing Actions', 'viglet-turing-search' ); ?></h2>
					<p><?php esc_html_e( 'Manage your Viglet Turing search index.', 'viglet-turing-search' ); ?></p>
				</div>
				<div class="viglet-turing-card__body">

					<!-- Connection Status -->
					<div class="viglet-turing-action-section">
						<div class="viglet-turing-action-row">
							<div>
								<h3><?php esc_html_e( 'Connection Status', 'viglet-turing-search' ); ?></h3>
								<p><?php esc_html_e( 'Test the connection to your Viglet Turing server.', 'viglet-turing-search' ); ?></p>
							</div>
							<button type="button" id="viglet-turing-action-ping" class="button button-secondary">
								<span class="dashicons dashicons-migrate"></span>
								<?php esc_html_e( 'Test Connection', 'viglet-turing-search' ); ?>
							</button>
						</div>
						<div id="viglet-turing-action-ping-result" class="viglet-turing-action-result"></div>
					</div>

					<hr class="viglet-turing-separator" />

					<!-- Index All Content -->
					<div class="viglet-turing-action-section">
						<div class="viglet-turing-action-row">
							<div>
								<h3><?php esc_html_e( 'Index All Content', 'viglet-turing-search' ); ?></h3>
								<p><?php esc_html_e( 'Send all published content to the Viglet Turing index. This may take a while for large sites.', 'viglet-turing-search' ); ?></p>
							</div>
							<div class="viglet-turing-action-buttons">
								<label class="screen-reader-text" for="viglet-turing-index-type"><?php esc_html_e( 'Content to index', 'viglet-turing-search' ); ?></label>
								<select id="viglet-turing-index-type">
									<option value="all"><?php esc_html_e( 'All Content', 'viglet-turing-search' ); ?></option>
									<option value="post"><?php esc_html_e( 'Posts Only', 'viglet-turing-search' ); ?></option>
									<option value="page"><?php esc_html_e( 'Pages Only', 'viglet-turing-search' ); ?></option>
								</select>
								<button type="button" id="viglet-turing-index-all" class="button button-primary">
									<span class="dashicons dashicons-database-add"></span>
									<?php esc_html_e( 'Start Indexing', 'viglet-turing-search' ); ?>
								</button>
							</div>
						</div>
						<div id="viglet-turing-index-progress" class="viglet-turing-progress" style="display:none;">
							<div class="viglet-turing-progress__bar">
								<div class="viglet-turing-progress__fill" style="width: 0%"></div>
							</div>
							<span class="viglet-turing-progress__text">0%</span>
							<span class="viglet-turing-progress__message"></span>
						</div>
					</div>

					<hr class="viglet-turing-separator" />

					<!-- Delete All -->
					<div class="viglet-turing-action-section">
						<div class="viglet-turing-action-row">
							<div>
								<h3><?php esc_html_e( 'Delete All Indexed Content', 'viglet-turing-search' ); ?></h3>
								<p><?php esc_html_e( 'Remove all WordPress content from the Viglet Turing index. This does not affect your WordPress content.', 'viglet-turing-search' ); ?></p>
							</div>
							<button type="button" id="viglet-turing-delete-all" class="button button-link-delete">
								<span class="dashicons dashicons-trash"></span>
								<?php esc_html_e( 'Delete All', 'viglet-turing-search' ); ?>
							</button>
						</div>
						<div id="viglet-turing-delete-result" class="viglet-turing-action-result"></div>
					</div>
				</div>
			</div>

			<!-- Content Stats -->
			<div class="viglet-turing-card viglet-turing-card--stats" id="viglet-turing-stats">
				<div class="viglet-turing-card__header">
					<h2><?php esc_html_e( 'Content Overview', 'viglet-turing-search' ); ?></h2>
				</div>
				<div class="viglet-turing-card__body">
					<div class="viglet-turing-stats-grid" id="viglet-turing-stats-grid">
						<p class="viglet-turing-loading"><?php esc_html_e( 'Loading stats...', 'viglet-turing-search' ); ?></p>
					</div>
				</div>
			</div>
		</div>

	</div>
</div>
