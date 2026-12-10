package org.gmautostop.hitchlogmp.console

import org.gmautostop.hitchlogmp.console.di.initKoin
import org.gmautostop.hitchlogmp.console.ui.App
import react.create
import react.dom.client.createRoot
import web.dom.document

fun main() {
    // Time zone database for kotlinx-datetime (js-joda)
    js("require('@js-joda/timezone')")

    ConsoleFirebase.initialize()
    initKoin()

    document.title = Strings.appTitle
    val container = requireNotNull(document.getElementById(web.dom.ElementId("root"))) { "#root not found" }
    createRoot(container).render(App.create())
}
