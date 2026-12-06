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
		this.dataset = {};
		this.attributes = {};
	}
	setAttribute( name, value ) {
		this.attributes[ name ] = value;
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

// T1423 — a bare address the model writes is a link, labelled with itself.
const anchors = ( text ) => {
	const element = new Node( 'div', fakeDocument );
	renderMarkdown( element, text );
	const found = [];
	const walk = ( node ) =>
		node.children.forEach( ( child ) => {
			if ( 'A' === child.tagName ) {
				found.push( [ child.textContent, child.href, child.rel ] );
			}
			walk( child );
		} );
	walk( element );
	return { found, text: element.textContent };
};

test( 'a bare address is an anchor, and the sentence mark after it is not', () => {
	const { found, text } = anchors(
		'As vagas estão em Trabalhe conosco: http://localhost:8085/trabalhe-conosco/. Você procura algo?'
	);
	assert.deepEqual( found, [
		[
			'http://localhost:8085/trabalhe-conosco/',
			'http://localhost:8085/trabalhe-conosco/',
			'noopener nofollow',
		],
	] );
	assert.ok( text.includes( 'trabalhe-conosco/. Você procura algo?' ) );
} );

test( 'an address with underscores or asterisks is not read as emphasis', () => {
	const { found } = anchors(
		'Veja https://example.org/a_b_c/d*e*f e _isto_.'
	);
	assert.deepEqual(
		found.map( ( [ label ] ) => label ),
		[ 'https://example.org/a_b_c/d*e*f' ]
	);
} );

test( 'an address inside a markdown link is linked once, by the link', () => {
	const { found } = anchors(
		'[Trabalhe conosco](https://example.org/vagas/) e [https://example.org/](https://example.org/)'
	);
	assert.deepEqual(
		found.map( ( [ label ] ) => label ),
		[ 'Trabalhe conosco', 'https://example.org/' ]
	);
} );

test( 'trailing punctuation and an unopened parenthesis stay text', () => {
	const { found, text } = anchors(
		'(see https://example.org/x), then https://example.org/y; or https://en.example.org/Foo_(bar)!'
	);
	assert.deepEqual(
		found.map( ( [ label ] ) => label ),
		[
			'https://example.org/x',
			'https://example.org/y',
			'https://en.example.org/Foo_(bar)',
		]
	);
	assert.ok( text.includes( 'x), then' ) && text.includes( 'y; or' ) );
	assert.ok( text.endsWith( '(bar)!' ) );
} );

// Turing T1427 — a research section's [n] markers, as the SDK's citationParts splits them.
test( 'each [n] a cite names is an anchor to its source, labelled by its title', () => {
	const sources = {
		1: { title: 'Um', url: 'https://example.org/1' },
		3: { title: 'Três', url: 'https://example.org/3' },
		4: { title: 'Sem endereço', url: '' },
	};
	const cite = ( text ) =>
		text.split( /(\[\d+\])/ ).flatMap( ( piece ) => {
			const rank = Number( ( piece.match( /^\[(\d+)\]$/ ) || [] )[ 1 ] );
			if ( sources[ rank ] ) {
				return [ { type: 'citation', rank, source: sources[ rank ] } ];
			}
			return piece ? [ { type: 'text', text: piece } ] : [];
		} );
	const element = new Node( 'div', fakeDocument );
	renderMarkdown( element, 'Feito em **2024 [1][3]** e [4], não [9].', cite );
	const found = [];
	const walk = ( node ) =>
		node.children.forEach( ( child ) => {
			if ( 'A' === child.tagName ) {
				found.push( [
					child.textContent,
					child.href,
					child.dataset.citation,
					child.attributes[ 'aria-label' ],
				] );
			}
			walk( child );
		} );
	walk( element );
	assert.deepEqual( found, [
		[ '[1]', 'https://example.org/1', '1', 'Um' ],
		[ '[3]', 'https://example.org/3', '3', 'Três' ],
	] );
	assert.equal( element.textContent, 'Feito em 2024 [1][3] e [4], não [9].' );
} );

test( 'only http(s) addresses become anchors', () => {
	assert.deepEqual(
		anchors( 'ftp://example.org and javascript:alert(1)' ).found,
		[]
	);
} );
