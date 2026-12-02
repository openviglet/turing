// The directory's icon and banners (T1399), drawn from assets/directory/*.svg at the sizes the
// plugin directory asks for: icon-128x128 and icon-256x256, banner-772x250 and banner-1544x500.
import { mkdirSync, readFileSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { test } from '@playwright/test';

const source = resolve( 'assets', 'directory' );
const out = resolve( '.wordpress-org' );

const art = [
	[ 'icon.svg', 'icon-128x128.png', 128, 128 ],
	[ 'icon.svg', 'icon-256x256.png', 256, 256 ],
	[ 'banner.svg', 'banner-772x250.png', 772, 250 ],
	[ 'banner.svg', 'banner-1544x500.png', 1544, 500 ],
];

for ( const [ svg, png, width, height ] of art ) {
	test( png, async ( { page } ) => {
		mkdirSync( out, { recursive: true } );
		await page.setViewportSize( { width, height } );
		// The drawing scaled to the page, edge to edge, so each size is the same picture.
		await page.setContent(
			`<style>html,body{margin:0;background:#080b18}img{display:block;width:${ width }px;height:${ height }px}</style>` +
				`<img src="data:image/svg+xml;base64,${ readFileSync(
					join( source, svg )
				).toString( 'base64' ) }">`
		);
		await page.locator( 'img' ).evaluate( ( img ) => img.decode() );
		await page.screenshot( { path: join( out, png ) } );
	} );
}
