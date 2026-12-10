package org.gmautostop.hitchlogmp

actual fun loadTimeZoneDatabase() {
    js("require('@js-joda/timezone')")
}
