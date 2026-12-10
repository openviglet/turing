/**
 * The Site assistant's corner link to the search page's AI mode (Turing T1460). The server
 * draws it hidden, since it cannot tell whether Turing's chat is on, and this shows it once
 * the chat probe the panel waits for says it is (Turing T1462). Off, or unreachable, the link
 * stays hidden, as the panel does: AI mode would have nothing to answer with.
 */
/* eslint-disable import/no-unresolved -- a script module id, resolved by WordPress's import map at runtime. */
import { config, createClient, fetchChatEnabled } from 'viglet-turing/search';
/* eslint-enable import/no-unresolved */

const link = document.querySelector( '.viglet-turing-assistant.is-link' );
if ( link ) {
	// Turing exempts /api/sn/** from CSRF, so the token round trip would be wasted.
	fetchChatEnabled(
		createClient( { getCsrfToken: () => null } ),
		config.site
	)
		.then( ( probe ) => true === probe?.enabled )
		.catch( () => false )
		.then( ( on ) => {
			link.hidden = ! on;
		} );
}
