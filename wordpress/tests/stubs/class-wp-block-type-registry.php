<?php
/**
 * Just enough of WP_Block_Type_Registry for the code under test: whether a block is registered,
 * which a test sets through `$registered`.
 *
 * @package Viglet_Turing
 */

final class WP_Block_Type_Registry {
	/** The block names the registry answers as registered. */
	public static array $registered = array();

	public static function get_instance(): self {
		return new self();
	}

	public function is_registered( string $name ): bool {
		return in_array( $name, self::$registered, true );
	}
}
