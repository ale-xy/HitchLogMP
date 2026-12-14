package org.gmautostop.hitchlogmp.ui.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mmk.kmpauth.firebase.google.GoogleButtonUiContainerFirebase
import kotlinx.coroutines.CancellationException

@Composable
internal actual fun PlatformGoogleLogin(
    onAction: (AuthAction) -> Unit,
    content: @Composable (onClick: () -> Unit) -> Unit,
) {
    GoogleButtonUiContainerFirebase(
        modifier = Modifier.fillMaxWidth(),
        linkAccount = true,
        onResult = { result ->
            val failure = result.exceptionOrNull()
            val action = when {
                result.getOrNull() != null -> AuthAction.OnGoogleLoginSuccess
                failure is Exception && failure !is CancellationException ->
                    AuthAction.OnGoogleLoginError(failure.toAuthErrorUiText())
                else -> AuthAction.OnGoogleLoginCancelled
            }
            onAction(action)
        },
    ) {
        content {
            onAction(AuthAction.OnGoogleLoginClick)
            this.onClick()
        }
    }
}
