package org.gmautostop.hitchlogmp.ui.profile

import androidx.compose.runtime.Composable

@Composable
internal expect fun PlatformGoogleLink(
    onAction: (ProfileAction) -> Unit,
    content: @Composable (onClick: () -> Unit) -> Unit,
)
