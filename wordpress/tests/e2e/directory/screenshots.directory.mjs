// The directory's screenshots (T1399), on the demo storefront (run-docker.cmd demo en): each one is
// .wordpress-org/screenshot-<n>.png, captioned by the same number under readme.txt's
// == Screenshots ==. Keep the two lists in step: a new screenshot is a new caption.
import { mkdirSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { expect, test } from '@playwright/test';

const out = resolve( '.wordpress-org' );
const shot = ( n ) => join( out, `screenshot-${ n }.png` );

test.describe.configure( { mode: 'serial' } );

test.beforeAll( () => mkdirSync( out, { recursive: true } ) );

test( '1-2: the search page, its results and filters', async ( { page } ) => {
	await page.goto( '/showcase/?q=waterproof%20jacket' );
	const results = page.locator( '.viglet-turing-search__title a' );
	await expect( results.first() ).toBeVisible();
	await page.waitForLoadState( 'networkidle' );
	const block = page.locator( '.viglet-turing-search' ).first();
	await block.scrollIntoViewIfNeeded();
	await page.screenshot( { path: shot( 1 ) } );

	// A filter applied: the results narrow and the filter shows, ready to remove.
	await block.locator( 'input[type="checkbox"]' ).first().check();
	await expect(
		block
			.locator( '.viglet-turing-search__applied, [class*="applied"]' )
			.first()
	).toBeVisible();
	await page.waitForLoadState( 'networkidle' );
	await page.screenshot( { path: shot( 2 ) } );
} );

test( '3-6: the settings screens', async ( { page } ) => {
	await page.goto( '/wp-login.php' );
	await page.fill( '#user_login', 'admin' );
	await page.fill( '#user_pass', 'admin' );
	await page.click( '#wp-submit' );
	await page.waitForURL( /wp-admin/ );
	for ( const [ n, slug ] of [
		[ 3, 'viglet-turing-setup' ],
		[ 4, 'viglet-turing-fields' ],
		[ 5, 'viglet-turing-health' ],
		[ 6, 'viglet-turing-insights' ],
	] ) {
		await page.goto( `/wp-admin/admin.php?page=${ slug }` );
		await page.waitForLoadState( 'networkidle' );
		// The admin screens draw in a moment after their data arrives.
		await expect(
			page.locator( '#wpbody-content h1, #wpbody-content h2' ).first()
		).toBeVisible();
		await page.waitForTimeout( 1500 );
		await page.screenshot( { path: shot( n ) } );
	}
} );
