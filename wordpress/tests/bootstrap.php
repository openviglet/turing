<?php
/**
 * PHPUnit bootstrap: the plugin's classes against Brain Monkey, with no WordPress install.
 *
 * @package Viglet_Turing
 */

define( 'ABSPATH', __DIR__ . '/' );
define( 'MINUTE_IN_SECONDS', 60 );
define( 'HOUR_IN_SECONDS', 3600 );

require_once __DIR__ . '/../vendor/autoload.php';
require_once __DIR__ . '/phpstan-constants.php';
require_once __DIR__ . '/stubs/class-wp-post.php';
require_once __DIR__ . '/stubs/class-wp-error.php';
require_once __DIR__ . '/stubs/class-wp-query.php';
require_once __DIR__ . '/stubs/class-wp-block-type-registry.php';
