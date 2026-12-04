// `@wordpress/interactivity`, reduced to what a module reads while it loads: getConfig()
// answers the configuration a test puts on globalThis.vigletTuringConfig before importing.
export const getConfig = () => globalThis.vigletTuringConfig || {};
export const store = ( name, definition = {} ) => ( {
	state: {},
	...definition,
} );
export const getContext = () => ( {} );
export const getElement = () => ( {} );
