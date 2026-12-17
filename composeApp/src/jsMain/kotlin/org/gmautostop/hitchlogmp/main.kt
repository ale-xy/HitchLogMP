package org.gmautostop.hitchlogmp

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import androidx.navigation.compose.rememberNavController
import kotlinx.browser.document
import kotlinx.browser.window
import org.gmautostop.hitchlogmp.domain.repository.parseSharedChroniclePath
import org.jetbrains.compose.resources.configureWebResources
import org.gmautostop.hitchlogmp.di.initKoin
import org.gmautostop.hitchlogmp.ui.HitchLogApp

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    try {
        // Load js-joda timezone database for kotlinx-datetime
        js("require('@js-joda/timezone')")
        console.log("js-joda timezone database loaded")
        
        // Compose reads byte ranges from .cvr using offsets compiled into this JS bundle.
        val buildHash = js("__webpack_hash__") as String
        configureWebResources {
            resourcePathMapping { path ->
                if (path.endsWith(".cvr")) "./$path?v=$buildHash" else "./$path"
            }
        }
        initializeFirebaseForWeb()
        initKoin()
        val initialShareToken = parseSharedChroniclePath(window.location.pathname)
        ComposeViewport(document.getElementById("ComposeTarget")!!) {
            val navController = rememberNavController()
            HitchLogApp(navController, initialShareToken)
        }
    } catch (e: Throwable) {
        console.error("HitchLogMP: Initialization failed", e)
        throw e
    }
}