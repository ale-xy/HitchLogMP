@file:JsModule("@mui/material/styles")
@file:JsNonModule

package org.gmautostop.hitchlogmp.console.ui.theme

import mui.material.styles.Theme

/**
 * `createTheme` of MUI Material: kotlin-wrappers 2026.6.1 have no binding for it (only the
 * `mui.system` one), so it is declared here. Options are a plain JS object, see [consoleTheme].
 */
internal external fun createTheme(options: dynamic): Theme
