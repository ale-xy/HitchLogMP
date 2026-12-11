package org.gmautostop.hitchlogmp.console.ui.theme

import mui.material.styles.Theme

// Colours of the design (Claude Design «HitchLog — консоль арбитра и публичная страница гонки»):
// MUI theme with primary #1A3A8F, secondary #FFCC00, background #F8F9FF, buttons without upper case.
const val PRIMARY_COLOR = "#1A3A8F"
const val SECONDARY_COLOR = "#FFCC00"
const val ON_SECONDARY_COLOR = "#1A1400"
const val BACKGROUND_COLOR = "#F8F9FF"
const val ERROR_COLOR = "#C62828"

/** System fonts (Roboto where installed): no request to Google Fonts. */
private const val FONT_FAMILY =
    "-apple-system, BlinkMacSystemFont, \"Segoe UI\", Roboto, \"Helvetica Neue\", Arial, sans-serif"

val consoleTheme: Theme = createTheme(themeOptions())

private fun themeOptions(): dynamic {
    val primary: dynamic = js("{}")
    primary.main = PRIMARY_COLOR
    val secondary: dynamic = js("{}")
    secondary.main = SECONDARY_COLOR
    secondary.contrastText = ON_SECONDARY_COLOR
    val error: dynamic = js("{}")
    error.main = ERROR_COLOR
    val background: dynamic = js("{}")
    background.default = BACKGROUND_COLOR
    val palette: dynamic = js("{}")
    palette.primary = primary
    palette.secondary = secondary
    palette.error = error
    palette.background = background

    val button: dynamic = js("{}")
    button.textTransform = "none"
    val typography: dynamic = js("{}")
    typography.fontFamily = FONT_FAMILY
    typography.button = button

    val options: dynamic = js("{}")
    options.palette = palette
    options.typography = typography
    return options
}
