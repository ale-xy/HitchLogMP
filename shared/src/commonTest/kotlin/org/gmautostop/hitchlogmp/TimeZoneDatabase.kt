package org.gmautostop.hitchlogmp

/**
 * Makes named zones (TimeZone.of("Europe/Moscow")) available to tests.
 * On JS kotlinx-datetime needs the js-joda time zone database, which the library doesn't bundle
 * (the app and the console load it themselves); on other platforms the OS provides the zones.
 * Call it first in the test class body (an `init` block above the properties), before any TimeZone.of.
 */
expect fun loadTimeZoneDatabase()
