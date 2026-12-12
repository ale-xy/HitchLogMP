package org.gmautostop.hitchlogmp

/**
 * Makes named zones (TimeZone.of("Europe/Moscow"), TimeZone.availableZoneIds) available to tests.
 * On JS kotlinx-datetime needs the js-joda time zone database, which the library doesn't bundle
 * (the web app loads it in main(), tests don't run main()); on other platforms the OS provides the zones.
 * Call it first in the test class body (an `init` block above the properties), before any TimeZone.of.
 * Same helper as in :shared's tests — test source sets are not shared between modules.
 */
expect fun loadTimeZoneDatabase()
