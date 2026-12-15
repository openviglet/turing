// How a story moves and is timed, from urdido's recording driver (@alegauss/urdido-record:
// recording/moves and recording/clock), the one the marketing videos' other recordings use. A
// recording needs it, and says so by name when it is missing; a story run as a test uses it
// when it is installed and otherwise plain steps, with no pointer and nothing waited on.
import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { test } from '@playwright/test';

const PACKAGE = '@alegauss/urdido-record';

/**
 * The driver's clock, moves and take reader for one visit.
 *
 * @param {import('@playwright/test').Page} page                The visit, before its first navigation.
 * @param {Object}                          options
 * @param {boolean}                         options.record      Recorded for a video.
 * @param {Object}                          options.narration   The video's narration (marketing.mjs's
 *                                                              narrationFor), when recording.
 * @param {string}                          options.language    The takes' language, e.g. "en".
 * @param {number}                          options.layoutWidth A phone's layout width, if any.
 * @param {boolean}                         options.pointer     Draw and move the pointer; the
 *                                                              developer walkthrough never has.
 */
export async function driver(
	page,
	{ record, narration, language, layoutWidth, pointer = true }
) {
	let clockModule;
	let movesModule;
	try {
		clockModule = await import( `${ PACKAGE }/recording/clock` );
		movesModule = await import( `${ PACKAGE }/recording/moves` );
	} catch ( missing ) {
		if ( record ) {
			throw new Error(
				`A recording is driven by ${ PACKAGE }: npm install it here (${ missing.message }).`
			);
		}
		return plain();
	}
	// How long each line runs: the action is paced to it. A line with no current take runs 0 s.
	const takeLength = ( name ) =>
		narration ? clockModule.takeLength( narration, language, name ) : 0;
	const clock = clockModule.storyClock( page, {
		record,
		takeLength,
		step: test.step,
	} );
	const moves = await movesModule.storyMoves( page, {
		record: record && pointer,
	} );
	if ( layoutWidth ) {
		await movesModule.layoutAt( page, layoutWidth );
	}
	return { clock, moves };
}

/**
 * A story run as a test without the driver: the same chapters and their chapters.json, every
 * pause and move skipped.
 *
 */
function plain() {
	const started = Date.now();
	const now = () => ( Date.now() - started ) / 1000;
	const chapters = [];
	let highlighted = null;
	const none = async () => {};
	const clock = {
		now,
		chapters,
		speak: now,
		tell: now,
		until: none,
		linger: none,
		focus: none,
		release: () => {},
		mark: () => {},
		highlight: async () => {
			highlighted = now() - 2.5;
		},
		skipping: ( waited ) => waited(),
		type: ( field, text ) => field.fill( text ),
		chapter: ( title, body ) =>
			test.step( title, async () => {
				const start = now();
				highlighted = null;
				await body();
				if ( null === highlighted ) {
					highlighted = now() - 2.5;
				}
				chapters.push( {
					title,
					start,
					highlight: highlighted,
					end: now(),
				} );
			} ),
		write: ( out, fields = {} ) => {
			mkdirSync( out, { recursive: true } );
			writeFileSync(
				join( out, 'chapters.json' ),
				JSON.stringify(
					{ record: false, ...fields, chapters },
					null,
					2
				)
			);
		},
	};
	const moves = {
		reach: none,
		glide: none,
		scrollBy: none,
		rest: none,
		click: ( locator ) => locator.click(),
		type: ( locator, text ) => locator.fill( text ),
	};
	return { clock, moves };
}
