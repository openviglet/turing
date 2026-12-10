// Resolves the bare specifiers the public modules import in the browser, where WordPress
// maps them (`@viglet/turing-sdk` to the vendored SDK, `@wordpress/interactivity` to core's
// module), to stand-ins, so a module's pure helpers run under `node --test`.
const stubs = {
	'@viglet/turing-sdk': new URL( './turing-sdk.mjs', import.meta.url ).href,
	'@wordpress/interactivity': new URL(
		'./interactivity.mjs',
		import.meta.url
	).href,
	// The plugin's own module id (WordPress maps it to src/public/search.js), which the block
	// scripts import (Turing T1456: the assistant's helpers are tested through it).
	'viglet-turing/search': new URL(
		'../../../src/public/search.js',
		import.meta.url
	).href,
};

export async function resolve( specifier, context, next ) {
	if ( stubs[ specifier ] ) {
		return { url: stubs[ specifier ], shortCircuit: true };
	}
	return next( specifier, context );
}
