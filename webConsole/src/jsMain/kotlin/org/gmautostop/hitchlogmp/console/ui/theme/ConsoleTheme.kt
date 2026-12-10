package org.gmautostop.hitchlogmp.console.ui.theme

import mui.material.styles.Theme

/** Brand colour of HitchLog (theme-color of the web app). */
private const val PRIMARY_COLOR = "#2400B9"

/** System fonts: no request to Google Fonts for Roboto. */
private const val FONT_FAMILY =
    "-apple-system, BlinkMacSystemFont, \"Segoe UI\", Roboto, \"Helvetica Neue\", Arial, sans-serif"

val consoleTheme: Theme = createTheme(themeOptions())

private fun themeOptions(): dynamic {
    val primary: dynamic = js("{}")
    primary.main = PRIMARY_COLOR
    val palette: dynamic = js("{}")
    palette.primary = primary
    val typography: dynamic = js("{}")
    typography.fontFamily = FONT_FAMILY
    val options: dynamic = js("{}")
    options.palette = palette
    options.typography = typography
    return options
}
