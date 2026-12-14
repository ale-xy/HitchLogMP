package org.gmautostop.hitchlogmp.ui.profile

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CancellationException
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.data.linkAnonymousWithGooglePopup
import org.gmautostop.hitchlogmp.data.signInWithGooglePopup
import org.gmautostop.hitchlogmp.ui.auth.isGooglePopupCancellation
import org.koin.compose.koinInject

@Composable
internal actual fun PlatformGoogleLink(
    onAction: (ProfileAction) -> Unit,
    content: @Composable (onClick: () -> Unit) -> Unit,
) {
    val auth = koinInject<AuthService>()
    content {
        onAction(ProfileAction.OnGoogleLink(
            link = { auth.linkAnonymousWithGooglePopup() },
            signIn = {
                try {
                    auth.signInWithGooglePopup()
                } catch (e: CancellationException) {
                    throw e
                } catch (error: Throwable) {
                    if (!error.isGooglePopupCancellation()) throw IllegalStateException(error.message, error)
                }
            },
        ))
    }
}
