package org.gmautostop.hitchlogmp.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import com.mmk.kmpauth.google.GoogleButtonUiContainer
import org.gmautostop.hitchlogmp.domain.AccountCredential
import org.gmautostop.hitchlogmp.domain.AccountSession
import org.koin.compose.koinInject

@Composable
internal actual fun PlatformGoogleLink(
    onAction: (ProfileAction) -> Unit,
    content: @Composable (onClick: () -> Unit) -> Unit,
) {
    val session = koinInject<AccountSession>()
    GoogleButtonUiContainer(
        modifier = Modifier.fillMaxWidth(),
        onGoogleSignInResult = { user ->
            user?.idToken?.let { token ->
                val credential = AccountCredential.Google(token, user.accessToken)
                onAction(ProfileAction.OnGoogleLink(
                    link = { session.linkAnonymousAccount(credential) },
                    signIn = { session.signInWith(credential) },
                ))
            }
        },
    ) {
        content { this.onClick() }
    }
}
