package org.gmautostop.hitchlogmp.ui.auth

import androidx.compose.runtime.Composable

@Composable
internal expect fun PlatformGoogleLogin(
    onAction: (AuthAction) -> Unit,
    content: @Composable (onClick: () -> Unit) -> Unit,
)
