/**
 * The Search insights page (D178): what visitors searched for in a period, what found nothing
 * and what found results nobody opened, read through `viglet-turing/v1/insights` from the SN
 * site's metrics in Turing with the stored key. Nothing here changes the site; "Write about
 * this" opens a new draft titled with the search.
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
} from '@wordpress/components';
import { createRoot, useEffect, useState } from '@wordpress/element';
import { __, _n, sprintf } from '@wordpress/i18n';

const PERIODS = [
	{ value: 'today', label: __( 'Last 24 hours', 'viglet-turing-search' ) },
	{ value: 'this-week', label: __( 'Last 7 days', 'viglet-turing-search' ) },
	{
		value: 'this-month',
		label: __( 'Last 30 days', 'viglet-turing-search' ),
	},
	{ value: 'all-time', label: __( 'All time', 'viglet-turing-search' ) },
];

const percent = new Intl.NumberFormat(
	document.documentElement.lang || undefined,
	{
		style: 'percent',
		maximumFractionDigits: 1,
	}
);
const count = new Intl.NumberFormat(
	document.documentElement.lang || undefined
);
const when = new Intl.DateTimeFormat(
	document.documentElement.lang || undefined,
	{
		dateStyle: 'medium',
		timeStyle: 'short',
	}
);

/**
 * A new draft titled with a search nobody found an answer to.
 *
 * @param {string} term The search.
 */
function draftUrl( term ) {
	return `post-new.php?post_title=${ encodeURIComponent( term ) }`;
}

/**
 * Search tuning (D172) with a search that found nothing typed into its synonym field, so a
 * word the site does use can be added beside it.
 *
 * @param {string} term The search.
 */
function synonymUrl( term ) {
	return `admin.php?page=viglet-turing-tuning&synonym=${ encodeURIComponent(
		term
	) }`;
}

/**
 * The period in a few sentences by Turing's language model, asked for only on a click: each
 * one is an LLM call. Mounted with a key of the period, so another period starts empty.
 *
 * @param {Object} props        The props.
 * @param {string} props.period The period shown.
 */
function Summary( { period } ) {
	const [ answer, setAnswer ] = useState( null );
	const [ busy, setBusy ] = useState( false );

	const ask = ( again ) => {
		setBusy( true );
		apiFetch( {
			path: `/viglet-turing/v1/insights/summary?period=${ period }${
				again ? '&again=1' : ''
			}`,
		} )
			.then( setAnswer )
			.catch( ( e ) =>
				setAnswer( { summary: '', error: e.message || String( e ) } )
			)
			.finally( () => setBusy( false ) );
	};

	return (
		<Card>
			<CardHeader>
				<h2>{ __( 'Summary', 'viglet-turing-search' ) }</h2>
			</CardHeader>
			<CardBody>
				{ answer?.error && (
					<Notice status="error" isDismissible={ false }>
						{ answer.error }
					</Notice>
				) }
				{ answer?.summary && (
					<p
						className="viglet-turing-insights__summary"
						style={ { whiteSpace: 'pre-line' } }
					>
						{ answer.summary }
					</p>
				) }
				{ ! answer?.summary && (
					<p className="description">
						{ __(
							'Viglet Turing’s language model reads this period’s searches and says what visitors looked for and what is worth writing. Each summary is an LLM call.',
							'viglet-turing-search'
						) }
					</p>
				) }
				<Button
					variant="secondary"
					isBusy={ busy }
					disabled={ busy }
					onClick={ () => ask( !! answer?.summary ) }
				>
					{ answer?.summary
						? __( 'Write another', 'viglet-turing-search' )
						: __(
								'Summarize this period',
								'viglet-turing-search'
							) }
				</Button>
			</CardBody>
		</Card>
	);
}

/**
 * One table of terms, or the sentence that says there are none.
 *
 * @param {Object}   props         The props.
 * @param {string}   props.title   The card's heading.
 * @param {string}   props.empty   What an empty period says.
 * @param {Object[]} props.terms   The rows.
 * @param {Object[]} props.columns `{label, cell(term)}` per column after the term.
 * @param {boolean}  props.write   Whether each row offers "Write about this".
 * @param {boolean}  props.synonym Whether each row offers "Add a synonym" too.
 */
function Terms( { title, empty, terms, columns, write, synonym } ) {
	return (
		<Card>
			<CardHeader>
				<h2>{ title }</h2>
			</CardHeader>
			<CardBody>
				{ terms.length === 0 ? (
					<p>{ empty }</p>
				) : (
					<table className="widefat striped">
						<thead>
							<tr>
								<th scope="col">
									{ __( 'Search', 'viglet-turing-search' ) }
								</th>
								{ columns.map( ( column ) => (
									<th scope="col" key={ column.label }>
										{ column.label }
									</th>
								) ) }
								{ write && (
									<th scope="col">
										<span className="screen-reader-text">
											{ __(
												'Actions',
												'viglet-turing-search'
											) }
										</span>
									</th>
								) }
							</tr>
						</thead>
						<tbody>
							{ terms.map( ( term ) => (
								<tr key={ term.term }>
									<th scope="row">{ term.term }</th>
									{ columns.map( ( column ) => (
										<td key={ column.label }>
											{ column.cell( term ) }
										</td>
									) ) }
									{ write && (
										<td>
											<a
												href={ draftUrl( term.term ) }
												aria-label={ sprintf(
													/* translators: %s: a search visitors made. */
													__(
														'Write about this: “%s”',
														'viglet-turing-search'
													),
													term.term
												) }
											>
												{ __(
													'Write about this',
													'viglet-turing-search'
												) }
											</a>
											{ synonym && (
												<>
													{ ' · ' }
													<a
														href={ synonymUrl(
															term.term
														) }
														aria-label={ sprintf(
															/* translators: %s: a search that found nothing. */
															__(
																'Add a synonym: “%s”',
																'viglet-turing-search'
															),
															term.term
														) }
													>
														{ __(
															'Add a synonym',
															'viglet-turing-search'
														) }
													</a>
												</>
											) }
										</td>
									) }
								</tr>
							) ) }
						</tbody>
					</table>
				) }
			</CardBody>
		</Card>
	);
}

/**
 * A search against the window just before this one, as long (D207): up or down by how much,
 * new, or steady. The words carry it; the arrow is for the eye and hidden from screen readers.
 *
 * @param {Object} props      The props.
 * @param {Object} props.term A top search, with `previous` from the plugin's report.
 */
function Trend( { term } ) {
	if ( undefined === term.previous ) {
		return null;
	}
	if ( 0 === term.previous ) {
		return __( 'New', 'viglet-turing-search' );
	}
	const change = ( term.searches - term.previous ) / term.previous;
	if ( Math.abs( change ) < 0.1 ) {
		return __( 'Steady', 'viglet-turing-search' );
	}
	const amount = percent.format( Math.abs( change ) );
	const label =
		change > 0
			? /* translators: %s: how much more it was searched than in the period before, e.g. 40%. */
				sprintf( __( 'Up %s', 'viglet-turing-search' ), amount )
			: /* translators: %s: how much less it was searched than in the period before, e.g. 40%. */
				sprintf( __( 'Down %s', 'viglet-turing-search' ), amount );
	return (
		<>
			<span aria-hidden="true">{ change > 0 ? '▲' : '▼' } </span>
			{ label }
		</>
	);
}

const trendColumn = {
	label: __( 'Against the period before', 'viglet-turing-search' ),
	cell: ( term ) => <Trend term={ term } />,
};

const searchesColumn = {
	label: __( 'Searches', 'viglet-turing-search' ),
	cell: ( term ) => count.format( term.searches ),
};

/**
 * The searches a page started itself, by origin (T1388): a 404 page's search for the words of
 * its broken address. The ones that found nothing are the redirects still owed.
 *
 * @param {Object} props
 * @param {string} props.period The period shown.
 */
function OriginSearches( { period } ) {
	const [ origin, setOrigin ] = useState( '404' );
	const [ answer, setAnswer ] = useState( null );

	useEffect( () => {
		let current = true;
		apiFetch( {
			path: `/viglet-turing/v1/insights/origin?period=${ period }&origin=${ encodeURIComponent(
				origin
			) }`,
		} )
			.then( ( report ) => current && setAnswer( { report } ) )
			.catch(
				( error ) =>
					current && setAnswer( { error: error.message || '' } )
			);
		return () => {
			current = false;
		};
	}, [ period, origin ] );

	return (
		<Card>
			<CardHeader>
				<h2>
					{ __( 'Searches a page started', 'viglet-turing-search' ) }
				</h2>
			</CardHeader>
			<CardBody>
				<TextControl
					__nextHasNoMarginBottom
					__next40pxDefaultSize
					label={ __( 'Origin', 'viglet-turing-search' ) }
					help={ __(
						'The origin the search block sent, such as 404 for a 404 page that searches the words of its address. Those that found nothing are the addresses still owed a redirect. Needs Viglet Turing 2026.3.8 or later.',
						'viglet-turing-search'
					) }
					value={ origin }
					onChange={ ( value ) => setOrigin( value.trim() ) }
				/>
				{ answer?.error !== undefined && (
					<Notice status="warning" isDismissible={ false }>
						{ answer.error }
					</Notice>
				) }
				{ answer?.report &&
					( answer.report.terms.length === 0 ? (
						<p>
							{ __(
								'No search with this origin in this period.',
								'viglet-turing-search'
							) }
						</p>
					) : (
						<table className="widefat striped">
							<thead>
								<tr>
									<th scope="col">
										{ __(
											'Search',
											'viglet-turing-search'
										) }
									</th>
									<th scope="col">
										{ searchesColumn.label }
									</th>
									<th scope="col">
										{ __(
											'Results on average',
											'viglet-turing-search'
										) }
									</th>
								</tr>
							</thead>
							<tbody>
								{ answer.report.terms.map( ( term ) => (
									<tr key={ term.term }>
										<td>{ term.term }</td>
										<td>{ searchesColumn.cell( term ) }</td>
										<td>
											{ term.avgResults > 0
												? count.format(
														term.avgResults
													)
												: __(
														'None: owed a redirect',
														'viglet-turing-search'
													) }
										</td>
									</tr>
								) ) }
							</tbody>
						</table>
					) ) }
			</CardBody>
		</Card>
	);
}

function Insights() {
	const [ period, setPeriod ] = useState( 'this-week' );
	// The answer, kept with the period it answers, so a slower one for another is not shown.
	const [ answer, setAnswer ] = useState( null );

	useEffect( () => {
		let current = true;
		apiFetch( { path: `/viglet-turing/v1/insights?period=${ period }` } )
			.then( ( report ) => current && setAnswer( { period, report } ) )
			.catch(
				( error ) =>
					current &&
					setAnswer( {
						period,
						error: error.message || String( error ),
					} )
			);
		return () => {
			current = false;
		};
	}, [ period ] );

	const shown = answer && answer.period === period ? answer : null;
	const report = shown?.report;

	return (
		<Flex direction="column" gap={ 4 } style={ { maxWidth: 1000 } }>
			<p>
				{ __(
					'What visitors searched for on this site, what found nothing and what they never opened, from Viglet Turing’s search metrics. Searches made while typing are left out.',
					'viglet-turing-search'
				) }
			</p>
			<SelectControl
				__nextHasNoMarginBottom
				label={ __( 'Period', 'viglet-turing-search' ) }
				value={ period }
				options={ PERIODS }
				onChange={ setPeriod }
			/>
			{ ! shown && <Spinner /> }
			{ shown?.error && (
				<Notice status="error" isDismissible={ false }>
					{ shown.error }
				</Notice>
			) }
			{ report?.metricsOff && (
				<Notice status="warning" isDismissible={ false }>
					{ __(
						'Viglet Turing is not keeping search metrics, so no new searches or clicks are recorded. Its administrator turns them on with turing.search.metrics.enabled (TURING_SEARCH_METRICS_ENABLED).',
						'viglet-turing-search'
					) }
				</Notice>
			) }
			{ report?.personalHidden > 0 && (
				<Notice status="info" isDismissible={ false }>
					{ sprintf(
						/* translators: %d: how many searches were left out. */
						_n(
							'%d search holding personal data (an e-mail, a CPF or a long number) is hidden.',
							'%d searches holding personal data (an e-mail, a CPF or a long number) are hidden.',
							report.personalHidden,
							'viglet-turing-search'
						),
						report.personalHidden
					) }
				</Notice>
			) }
			{ report &&
				! report.metricsOff &&
				0 === report.searches &&
				0 === report.failed.length && (
					<Notice status="info" isDismissible={ false }>
						{ __(
							'No searches in this period yet. They appear here once visitors use the site’s search.',
							'viglet-turing-search'
						) }
					</Notice>
				) }
			{ report && ( report.searches > 0 || report.failed.length > 0 ) && (
				<>
					<p className="viglet-turing-insights__totals">
						{ sprintf(
							/* translators: 1: how many searches, 2: how many clicks, 3: the share of searches that led to a click. */
							__(
								'%1$s searches, %2$s clicks, %3$s click-through.',
								'viglet-turing-search'
							),
							count.format( report.searches ),
							count.format( report.clicks ),
							percent.format( report.ctr )
						) }
					</p>
					<Summary key={ period } period={ period } />
					<Terms
						title={ __( 'Top searches', 'viglet-turing-search' ) }
						empty={ __(
							'No searches in this period.',
							'viglet-turing-search'
						) }
						terms={ report.top }
						columns={ [
							searchesColumn,
							{
								label: __( 'Clicks', 'viglet-turing-search' ),
								cell: ( term ) => count.format( term.clicks ),
							},
							{
								label: __(
									'Click-through',
									'viglet-turing-search'
								),
								cell: ( term ) => percent.format( term.ctr ),
							},
							...( 'all-time' === period ? [] : [ trendColumn ] ),
						] }
					/>
					<Terms
						title={ __(
							'Searches that found nothing',
							'viglet-turing-search'
						) }
						empty={ __(
							'Every search found something.',
							'viglet-turing-search'
						) }
						terms={ report.failed }
						columns={ [
							searchesColumn,
							{
								label: __(
									'Last searched',
									'viglet-turing-search'
								),
								cell: ( term ) =>
									term.lastSeen
										? when.format(
												new Date( term.lastSeen )
											)
										: '',
							},
						] }
						write
						synonym
					/>
					<Terms
						title={ __(
							'Found, but never opened',
							'viglet-turing-search'
						) }
						empty={ __(
							'Every search that found results led to a click.',
							'viglet-turing-search'
						) }
						terms={ report.unopened }
						columns={ [ searchesColumn ] }
						write
					/>
					<OriginSearches period={ period } />
				</>
			) }
		</Flex>
	);
}

const mount = document.getElementById( 'viglet-turing-insights' );
if ( mount ) {
	createRoot( mount ).render( <Insights /> );
}
