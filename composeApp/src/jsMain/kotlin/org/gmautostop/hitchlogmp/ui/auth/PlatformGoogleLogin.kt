package org.gmautostop.hitchlogmp.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.error_unknown
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.data.signInWithGooglePopup
import org.gmautostop.hitchlogmp.ui.components.UiText
import org.koin.compose.koinInject

@Composable
internal actual fun PlatformGoogleLogin(
    onAction: (AuthAction) -> Unit,
    content: @Composable (onClick: () -> Unit) -> Unit,
) {
    val auth = koinInject<AuthService>()
    val scope = rememberCoroutineScope()
    content {
        onAction(AuthAction.OnGoogleLoginClick)
        // Keep the browser's user activation until Firebase opens the window.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                auth.signInWithGooglePopup()
                AuthAction.OnGoogleLoginSuccess
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (e.isGooglePopupCancellation()) AuthAction.OnGoogleLoginCancelled
                else AuthAction.OnGoogleLoginError(
                    (e as? Exception)?.toAuthErrorUiText() ?: UiText.StringResourceRef(Res.string.error_unknown)
                )
            }
            onAction(result)
        }
    }
}

internal fun Throwable.isGooglePopupCancellation(): Boolean =
    listOf("auth/popup-closed-by-user", "auth/cancelled-popup-request", "auth/user-cancelled")
        .any { message?.contains(it) == true }
