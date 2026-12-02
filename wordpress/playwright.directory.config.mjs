// The plugin directory's page (T1399): the icon, the banners and the screenshots
// wordpress.org/plugins/viglet-turing-search shows, written to .wordpress-org/, the folder the
// release sends to the SVN repository's assets/ (T1260). Never part of the package.
//
//   run-docker.cmd demo en          the demo storefront the screenshots are taken on, once
//   npm run directory:assets        draw the icon and banners, then take the screenshots
//
// The icon and banners are drawn from assets/directory/*.svg; the screenshots are the demo store
// and its wp-admin at a fixed 1280 x 900, numbered as readme.txt's == Screenshots == captions
// them, so a rerun replaces each one in place.
import { defineConfig } from '@playwright/test';
import base, { demoProjects, demoURL } from './playwright.config.mjs';

export default defineConfig( {
	...base,
	globalSetup: undefined,
	outputDir: 'tests/e2e/artifacts/directory-results',
	timeout: 120_000,
	reporter: [ [ 'list' ] ],
	projects: [
		{ name: 'directory-art', testMatch: 'directory/art.directory.mjs' },
		demoProjects[ 0 ],
		{
			name: 'directory-screenshots',
			testMatch: 'directory/screenshots.directory.mjs',
			dependencies: [ 'demo-setup' ],
			use: {
				baseURL: demoURL,
				viewport: { width: 1280, height: 900 },
			},
		},
	],
} );
