/**
 * The Search tuning page (D172): synonyms and promoted results on the SN site, written through
 * `viglet-turing/v1/tuning` to Turing's console APIs with the stored key. What an operator
 * made in Turing's console is listed but never edited here.
 */
import apiFetch from '@wordpress/api-fetch';
import {
	Button,
	Card,
	CardBody,
	CardHeader,
	Flex,
	Notice,
	SelectControl,
	Spinner,
	TextControl,
	ToggleControl,
} from '@wordpress/components';
import {
	createRoot,
	useCallback,
	useEffect,
	useRef,
	useState,
} from '@wordpress/element';
import { __, sprintf } from '@wordpress/i18n';

/**
 * A row's action: Remove for what the plugin made, its origin for what it did not.
 *
 * @param {Object}                 props          The props.
 * @param {Object}                 props.item     A synonym or promoted result.
 * @param {(item: Object) => void} props.onRemove Removes one of the plugin's own.
 * @param {string}                 props.label    What the remove button names.
 */
function RowAction( { item, onRemove, label } ) {
	if ( ! item.ours ) {
		return (
			<span className="description">
				{ __(
					'Set in Viglet Turing’s console',
					'viglet-turing-search'
				) }
			</span>
		);
	}
	return (
		<Button
			variant="link"
			isDestructive
			onClick={ () => onRemove( item ) }
			aria-label={ label }
		>
			{ __( 'Remove', 'viglet-turing-search' ) }
		</Button>
	);
}

/**
 * Synonyms Turing mined from the search log, offered one by one: nothing is applied until
 * the owner accepts it.
 *
 * @param {Object}                                props     The props.
 * @param {(request: Object) => Promise<boolean>} props.act Sends a change.
 */
function Suggestions( { act } ) {
	const [ suggestions, setSuggestions ] = useState( null );
	const [ busy, setBusy ] = useState( false );

	const suggest = () => {
		setBusy( true );
		apiFetch( { path: '/viglet-turing/v1/tuning/suggestions' } )
			.then( setSuggestions )
			.catch( () => setSuggestions( [] ) )
			.finally( () => setBusy( false ) );
	};

	return (
		<div>
			{ suggestions && suggestions.length === 0 && (
				<p>
					{ __(
						'No suggestions from recent searches.',
						'viglet-turing-search'
					) }
				</p>
			) }
			{ suggestions && suggestions.length > 0 && (
				<ul
					aria-label={ __(
						'Suggested synonyms',
						'viglet-turing-search'
					) }
				>
					{ suggestions.map( ( suggestion ) => (
						<li key={ suggestion.terms.join( '|' ) }>
							{ suggestion.terms.join( ' = ' ) }{ ' ' }
							<Button
								variant="link"
								onClick={ () =>
									act( {
										path: '/viglet-turing/v1/tuning/synonym',
										method: 'POST',
										data: { terms: suggestion.terms },
									} ).then(
										( ok ) =>
											ok &&
											setSuggestions(
												suggestions.filter(
													( s ) => s !== suggestion
												)
											)
									)
								}
								aria-label={ sprintf(
									/* translators: %s: the suggested words. */
									__( 'Accept %s', 'viglet-turing-search' ),
									suggestion.terms.join( ', ' )
								) }
							>
								{ __( 'Accept', 'viglet-turing-search' ) }
							</Button>
						</li>
					) ) }
				</ul>
			) }
			<Button variant="tertiary" isBusy={ busy } onClick={ suggest }>
				{ __( 'Suggest from recent searches', 'viglet-turing-search' ) }
			</Button>
		</div>
	);
}

/**
 * "Try it": one query's results, and the ones it had before the last change beside them.
 *
 * @param {Object} props         The props.
 * @param {number} props.version Bumped by every change, so the answer is asked again.
 */
function TryIt( { version } ) {
	const [ query, setQuery ] = useState( '' );
	const [ asked, setAsked ] = useState( '' );
	const [ before, setBefore ] = useState( null );
	const [ after, setAfter ] = useState( null );

	const run = useCallback(
		( q ) =>
			apiFetch( {
				path: `/viglet-turing/v1/tuning/try?q=${ encodeURIComponent( q ) }`,
			} ).catch( () => [] ),
		[]
	);

	// What is on screen now, read by the effect below without making it a dependency.
	const shown = useRef( null );
	shown.current = after;

	// A change after a try: what was shown becomes "before", and the query is asked again.
	useEffect( () => {
		if ( ! asked || 0 === version ) {
			return;
		}
		setBefore( shown.current );
		setAfter( null );
		void ( async () => setAfter( await run( asked ) ) )();
	}, [ version, asked, run ] );

	const list = ( rows, label ) => (
		<div style={ { flex: 1 } }>
			<h3>{ label }</h3>
			{ rows === null && <Spinner /> }
			{ rows && rows.length === 0 && (
				<p>{ __( 'No results.', 'viglet-turing-search' ) }</p>
			) }
			{ rows && rows.length > 0 && (
				<ol>
					{ rows.map( ( row ) => (
						<li key={ row.url }>
							{ row.featured && (
								<strong>
									{ __(
										'Featured:',
										'viglet-turing-search'
									) }{ ' ' }
								</strong>
							) }
							{ row.title }
						</li>
					) ) }
				</ol>
			) }
		</div>
	);

	return (
		<Card>
			<CardHeader>
				<h2>{ __( 'Try it', 'viglet-turing-search' ) }</h2>
			</CardHeader>
			<CardBody>
				<form
					onSubmit={ async ( event ) => {
						event.preventDefault();
						setAsked( query );
						setBefore( null );
						setAfter( null );
						setAfter( await run( query ) );
					} }
				>
					<TextControl
						__nextHasNoMarginBottom
						__next40pxDefaultSize
						label={ __(
							'A search to watch',
							'viglet-turing-search'
						) }
						help={ __(
							'Its first results, now and before your last change here.',
							'viglet-turing-search'
						) }
						value={ query }
						onChange={ setQuery }
					/>
					<p>
						<Button variant="secondary" type="submit">
							{ __( 'Try', 'viglet-turing-search' ) }
						</Button>
					</p>
				</form>
				{ asked && (
					<Flex align="flex-start" gap={ 6 }>
						{ before &&
							list(
								before,
								__( 'Before', 'viglet-turing-search' )
							) }
						{ list( after, __( 'Now', 'viglet-turing-search' ) ) }
					</Flex>
				) }
			</CardBody>
		</Card>
	);
}

function Synonyms( { rows, act } ) {
	// Search insights' "Add a synonym" opens this screen with ?synonym=<a search that found
	// nothing>, so the owner only types what it should also mean.
	const [ terms, setTerms ] = useState( () => {
		const asked = new URL( window.location.href ).searchParams.get(
			'synonym'
		);
		return asked ? `${ asked }, ` : '';
	} );

	return (
		<Card>
			<CardHeader>
				<h2>{ __( 'Synonyms', 'viglet-turing-search' ) }</h2>
			</CardHeader>
			<CardBody>
				<p>
					{ __(
						'Words a visitor may type for the same thing. A search for any of them finds posts with the others.',
						'viglet-turing-search'
					) }
				</p>
				{ rows.length > 0 && (
					<table className="widefat striped">
						<thead>
							<tr>
								<th scope="col">
									{ __( 'Words', 'viglet-turing-search' ) }
								</th>
								<th scope="col">
									<span className="screen-reader-text">
										{ __(
											'Actions',
											'viglet-turing-search'
										) }
									</span>
								</th>
							</tr>
						</thead>
						<tbody>
							{ rows.map( ( row ) => (
								<tr key={ row.id }>
									<td>{ row.terms.join( ' = ' ) }</td>
									<td>
										<RowAction
											item={ row }
											label={ sprintf(
												/* translators: %s: the synonym's words. */
												__(
													'Remove %s',
													'viglet-turing-search'
												),
												row.terms.join( ', ' )
											) }
											onRemove={ () =>
												act( {
													path: `/viglet-turing/v1/tuning/synonym/${ row.id }`,
													method: 'DELETE',
												} )
											}
										/>
									</td>
								</tr>
							) ) }
						</tbody>
					</table>
				) }
				<form
					onSubmit={ ( event ) => {
						event.preventDefault();
						act( {
							path: '/viglet-turing/v1/tuning/synonym',
							method: 'POST',
							data: { terms: terms.split( ',' ) },
						} ).then( ( ok ) => ok && setTerms( '' ) );
					} }
				>
					<TextControl
						__nextHasNoMarginBottom
						__next40pxDefaultSize
						label={ __(
							'Words that mean the same, separated by commas',
							'viglet-turing-search'
						) }
						value={ terms }
						onChange={ setTerms }
					/>
					<p>
						<Button variant="secondary" type="submit">
							{ __( 'Add synonym', 'viglet-turing-search' ) }
						</Button>
					</p>
				</form>
				<Suggestions act={ act } />
			</CardBody>
		</Card>
	);
}

/**
 * A title WordPress rendered with entities, as text.
 *
 * @param {string} html The rendered title.
 * @return {string} Its text.
 */
function titleText( html ) {
	return (
		new window.DOMParser().parseFromString( html || '', 'text/html' ).body
			.textContent || ''
	);
}

/**
 * Posts and PDFs a spotlight may name (Turing T1438): the site's post search leaves
 * attachments out, so the PDFs in the media library are asked for beside it. The server
 * still refuses a PDF that is not in search, with the reason.
 *
 * @param {string} query The search's query string: `include=` or `search=` with `per_page=`.
 * @return {Promise<Array<{id: number, title: string}>>} The posts first, then the PDFs.
 */
function findPosts( query ) {
	return Promise.all( [
		apiFetch( { path: `/wp/v2/search?type=post&subtype=any&${ query }` } ),
		apiFetch( {
			path: `/wp/v2/media?mime_type=application/pdf&_fields=id,title&${ query }`,
		} ).catch( () => [] ),
	] ).then( ( [ posts, pdfs ] ) => [
		...posts,
		...pdfs.map( ( pdf ) => ( {
			id: pdf.id,
			title: sprintf(
				/* translators: %s: a PDF's title in the media library. */
				__( '%s (PDF)', 'viglet-turing-search' ),
				titleText( pdf.title?.rendered )
			),
		} ) ),
	] );
}

function Promoted( { rows, act } ) {
	const [ query, setQuery ] = useState( '' );
	const [ find, setFind ] = useState( '' );
	const [ found, setFound ] = useState( [] );
	const [ chosen, setChosen ] = useState( [] );

	// The editor's "Promote for a search…" opens this screen with ?promote=<post id>.
	useEffect( () => {
		const id = Number(
			new URL( window.location.href ).searchParams.get( 'promote' )
		);
		if ( ! id ) {
			return;
		}
		findPosts( `include=${ id }` )
			.then( ( posts ) => setChosen( posts.slice( 0, 1 ) ) )
			.catch( () => {} );
	}, [] );

	// The site's own post search, as the editor's link picker uses it, and its PDFs.
	useEffect( () => {
		if ( find.trim().length < 2 ) {
			return undefined;
		}
		const timer = window.setTimeout( () => {
			findPosts( `per_page=5&search=${ encodeURIComponent( find ) }` )
				.then( setFound )
				.catch( () => setFound( [] ) );
		}, 250 );
		return () => window.clearTimeout( timer );
	}, [ find ] );

	return (
		<Card>
			<CardHeader>
				<h2>{ __( 'Promoted results', 'viglet-turing-search' ) }</h2>
			</CardHeader>
			<CardBody>
				<p>
					{ __(
						'Up to three posts shown first, as featured, when a visitor searches for these words.',
						'viglet-turing-search'
					) }
				</p>
				{ rows.length > 0 && (
					<table className="widefat striped">
						<thead>
							<tr>
								<th scope="col">
									{ __( 'Search', 'viglet-turing-search' ) }
								</th>
								<th scope="col">
									{ __(
										'Shown first',
										'viglet-turing-search'
									) }
								</th>
								<th scope="col">
									<span className="screen-reader-text">
										{ __(
											'Actions',
											'viglet-turing-search'
										) }
									</span>
								</th>
							</tr>
						</thead>
						<tbody>
							{ rows.map( ( row ) => (
								<tr key={ row.id }>
									<td>{ row.query }</td>
									<td>
										{ row.posts
											.map( ( post ) => post.title )
											.join( ', ' ) }
									</td>
									<td>
										<RowAction
											item={ row }
											label={ sprintf(
												/* translators: %s: the search the posts are promoted for. */
												__(
													'Remove the promotion for %s',
													'viglet-turing-search'
												),
												row.query
											) }
											onRemove={ () =>
												act( {
													path: `/viglet-turing/v1/tuning/spotlight/${ row.id }`,
													method: 'DELETE',
												} )
											}
										/>
									</td>
								</tr>
							) ) }
						</tbody>
					</table>
				) }
				<form
					onSubmit={ ( event ) => {
						event.preventDefault();
						act( {
							path: '/viglet-turing/v1/tuning/spotlight',
							method: 'POST',
							data: {
								query,
								posts: chosen.map( ( post ) => post.id ),
							},
						} ).then( ( ok ) => {
							if ( ok ) {
								setQuery( '' );
								setChosen( [] );
								setFind( '' );
								setFound( [] );
							}
						} );
					} }
				>
					<TextControl
						__nextHasNoMarginBottom
						__next40pxDefaultSize
						label={ __(
							'When visitors search for',
							'viglet-turing-search'
						) }
						value={ query }
						onChange={ setQuery }
					/>
					<TextControl
						__nextHasNoMarginBottom
						__next40pxDefaultSize
						label={ __(
							'Find a post to show first',
							'viglet-turing-search'
						) }
						value={ find }
						onChange={ setFind }
					/>
					{ find.trim().length > 1 && found.length > 0 && (
						<ul
							aria-label={ __(
								'Posts found',
								'viglet-turing-search'
							) }
						>
							{ found.map( ( post ) => (
								<li key={ post.id }>
									{ post.title }{ ' ' }
									<Button
										variant="link"
										disabled={
											chosen.length >= 3 ||
											chosen.some(
												( c ) => c.id === post.id
											)
										}
										onClick={ () =>
											setChosen( [ ...chosen, post ] )
										}
										aria-label={ sprintf(
											/* translators: %s: a post's title. */
											__(
												'Show %s first',
												'viglet-turing-search'
											),
											post.title
										) }
									>
										{ __( 'Add', 'viglet-turing-search' ) }
									</Button>
								</li>
							) ) }
						</ul>
					) }
					{ chosen.length > 0 && (
						<ol
							aria-label={ __(
								'Shown first',
								'viglet-turing-search'
							) }
						>
							{ chosen.map( ( post ) => (
								<li key={ post.id }>
									{ post.title }{ ' ' }
									<Button
										variant="link"
										isDestructive
										onClick={ () =>
											setChosen(
												chosen.filter(
													( c ) => c.id !== post.id
												)
											)
										}
										aria-label={ sprintf(
											/* translators: %s: a post's title. */
											__(
												'Take %s out',
												'viglet-turing-search'
											),
											post.title
										) }
									>
										{ __(
											'Take out',
											'viglet-turing-search'
										) }
									</Button>
								</li>
							) ) }
						</ol>
					) }
					<p>
						<Button
							variant="secondary"
							type="submit"
							disabled={ ! query.trim() || ! chosen.length }
						>
							{ __( 'Promote', 'viglet-turing-search' ) }
						</Button>
					</p>
				</form>
			</CardBody>
		</Card>
	);
}

/**
 * Boosts (D187): newer first, sticky posts first and a post type up or down, saved together
 * as the plugin's own ranking expressions. Mounted with a key of what Turing holds, so a
 * save's answer starts the form again from it.
 *
 * @param {Object}                                props        The props.
 * @param {?Object}                               props.boosts {recency, sticky, types}, null when Turing could not say.
 * @param {string}                                props.off    Why this site's key cannot reach boosts (D190), or empty.
 * @param {Array<{name: string, label: string}>}  props.types  The indexed post types.
 * @param {(request: Object) => Promise<boolean>} props.act    Sends a change.
 */
function Boosts( { boosts, off, types, act } ) {
	const [ recency, setRecency ] = useState( !! boosts?.recency );
	const [ sticky, setSticky ] = useState( !! boosts?.sticky );
	const [ directions, setDirections ] = useState( boosts?.types || {} );

	if ( off ) {
		return (
			<Card>
				<CardHeader>
					<h2>{ __( 'Boosts', 'viglet-turing-search' ) }</h2>
				</CardHeader>
				<CardBody>
					<Notice status="info" isDismissible={ false }>
						{ off }
					</Notice>
				</CardBody>
			</Card>
		);
	}

	return (
		<Card>
			<CardHeader>
				<h2>{ __( 'Boosts', 'viglet-turing-search' ) }</h2>
			</CardHeader>
			<CardBody>
				<p>
					{ __(
						'Rank some posts higher among the results that match. A boost never adds a result, it only changes the order.',
						'viglet-turing-search'
					) }
				</p>
				{ ! boosts && (
					<Notice status="warning" isDismissible={ false }>
						{ __(
							'Viglet Turing did not say which boosts are set; saving replaces them.',
							'viglet-turing-search'
						) }
					</Notice>
				) }
				<form
					onSubmit={ ( event ) => {
						event.preventDefault();
						act( {
							path: '/viglet-turing/v1/tuning/boosts',
							method: 'POST',
							data: { recency, sticky, types: directions },
						} );
					} }
				>
					<Flex direction="column" gap={ 4 }>
						<ToggleControl
							__nextHasNoMarginBottom
							label={ __(
								'Newer first',
								'viglet-turing-search'
							) }
							help={ __(
								'Recently published posts rank higher.',
								'viglet-turing-search'
							) }
							checked={ recency }
							onChange={ setRecency }
						/>
						<ToggleControl
							__nextHasNoMarginBottom
							label={ __(
								'Sticky posts first',
								'viglet-turing-search'
							) }
							help={ __(
								'Posts marked “Stick to the top of the blog” rank higher.',
								'viglet-turing-search'
							) }
							checked={ sticky }
							onChange={ setSticky }
						/>
						{ types.length > 1 && (
							<h3>
								{ __( 'By post type', 'viglet-turing-search' ) }
							</h3>
						) }
						{ types.length > 1 && (
							<p className="description">
								{ __(
									'Up ranks a type’s posts higher; Down ranks every other type higher.',
									'viglet-turing-search'
								) }
							</p>
						) }
						{ types.length > 1 &&
							types.map( ( type ) => (
								<SelectControl
									key={ type.name }
									__nextHasNoMarginBottom
									__next40pxDefaultSize
									label={ type.label }
									value={ directions[ type.name ] || '' }
									options={ [
										{
											value: 'up',
											label: __(
												'Up',
												'viglet-turing-search'
											),
										},
										{
											value: '',
											label: __(
												'Normal',
												'viglet-turing-search'
											),
										},
										{
											value: 'down',
											label: __(
												'Down',
												'viglet-turing-search'
											),
										},
									] }
									onChange={ ( value ) => {
										const next = { ...directions };
										if ( value ) {
											next[ type.name ] = value;
										} else {
											delete next[ type.name ];
										}
										setDirections( next );
									} }
								/>
							) ) }
					</Flex>
					<p>
						<Button variant="secondary" type="submit">
							{ __( 'Save boosts', 'viglet-turing-search' ) }
						</Button>
					</p>
				</form>
			</CardBody>
		</Card>
	);
}

function Tuning() {
	const [ data, setData ] = useState( null );
	const [ error, setError ] = useState( '' );
	const [ version, setVersion ] = useState( 0 );

	const load = useCallback( () => {
		apiFetch( { path: '/viglet-turing/v1/tuning' } )
			.then( setData )
			.catch( ( e ) => setError( e.message || String( e ) ) );
	}, [] );
	useEffect( load, [ load ] );

	// Every change answers with the whole list again, so the screen shows what Turing holds.
	const act = ( request ) =>
		apiFetch( request )
			.then( ( next ) => {
				setData( next );
				setError( '' );
				setVersion( ( v ) => v + 1 );
				return true;
			} )
			.catch( ( e ) => {
				setError( e.message || String( e ) );
				return false;
			} );

	if ( ! data ) {
		return error ? (
			<Notice status="error" isDismissible={ false }>
				{ error }
			</Notice>
		) : (
			<Spinner />
		);
	}

	return (
		<Flex direction="column" gap={ 4 } style={ { maxWidth: 960 } }>
			{ error && (
				<Notice status="error" onRemove={ () => setError( '' ) }>
					{ error }
				</Notice>
			) }
			<TryIt version={ version } />
			<Synonyms rows={ data.synonyms } act={ act } />
			<Promoted rows={ data.spotlights } act={ act } />
			<Boosts
				key={ JSON.stringify( data.boosts ) }
				boosts={ data.boosts }
				off={ data.boosts_off || '' }
				types={ data.types }
				act={ act }
			/>
		</Flex>
	);
}

const mount = document.getElementById( 'viglet-turing-tuning' );
if ( mount ) {
	createRoot( mount ).render( <Tuning /> );
}
