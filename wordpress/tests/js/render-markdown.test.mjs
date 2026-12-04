// How an AI answer's Markdown becomes nodes (D247, T1413): numbered items the model writes
// apart, blank lines between them, are one list numbered 1 to n, and a list resumed after a
// paragraph keeps the number written on its first item. Run with `npm run test:js`.
import assert from 'node:assert/strict';
import { register } from 'node:module';
// The plugin has no vitest: Node's own runner needs nothing installed.
// eslint-disable-next-line vitest/no-import-node-test
import { test } from 'node:test';

register( './stubs/loader.mjs', import.meta.url );

/** The few DOM calls renderMarkdown makes, enough to read back the tree it builds. */
class Node {
	constructor( tag, doc ) {
		this.tagName = tag.toUpperCase();
		this.ownerDocument = doc;
		this.children = [];
		this.childNodes = [];
	}
	append( child ) {
		this.childNodes.push( child );
		if ( child instanceof Node ) {
			this.children.push( child );
		}
	}
	replaceChildren() {
		this.children = [];
		this.childNodes = [];
	}
	get lastElementChild() {
		return this.children[ this.children.length - 1 ] ?? null;
	}
	get textContent() {
		return this.childNodes
			.map( ( c ) => ( c instanceof Node ? c.textContent : c.text ) )
			.join( '' );
	}
	set textContent( text ) {
		this.childNodes = [ { text } ];
	}
}

const fakeDocument = {
	documentElement: { lang: 'en' },
	readyState: 'complete',
	querySelectorAll: () => [],
	addEventListener: () => {},
	createElement: ( tag ) => new Node( tag, fakeDocument ),
	createTextNode: ( text ) => ( { text } ),
};
globalThis.document = fakeDocument;
globalThis.window = globalThis;
globalThis.vigletTuringConfig = { url: 'https://turing.example', site: 'x' };

const { renderMarkdown } = await import( '../../src/public/search.js' );

const render = ( text ) => {
	const element = new Node( 'div', fakeDocument );
	renderMarkdown( element, text );
	return element.children.map( ( c ) => [
		c.tagName.toLowerCase(),
		c.start,
		c.tagName === 'P'
			? c.textContent
			: c.children.map( ( li ) => li.textContent ),
	] );
};

test( 'numbered items written apart by blank lines are one list', () => {
	assert.deepEqual(
		render(
			'Palestras em dezembro:\n\n1. Saúde pública\n\n2. Cidades\n\n3. Clima'
		),
		[
			[ 'p', undefined, 'Palestras em dezembro:' ],
			[ 'ol', undefined, [ 'Saúde pública', 'Cidades', 'Clima' ] ],
		]
	);
} );

test( 'a list resumed after a paragraph starts at its written number', () => {
	assert.deepEqual( render( '1. One\n\nAn aside.\n\n2. Two\n3. Three' ), [
		[ 'ol', undefined, [ 'One' ] ],
		[ 'p', undefined, 'An aside.' ],
		[ 'ol', 2, [ 'Two', 'Three' ] ],
	] );
} );

test( 'a bulleted list after a numbered one is a list of its own', () => {
	assert.deepEqual( render( '1. One\n\n- a\n- b' ), [
		[ 'ol', undefined, [ 'One' ] ],
		[ 'ul', undefined, [ 'a', 'b' ] ],
	] );
} );
