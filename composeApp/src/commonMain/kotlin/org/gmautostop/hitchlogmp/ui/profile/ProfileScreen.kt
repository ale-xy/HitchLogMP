package org.gmautostop.hitchlogmp.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmk.kmpauth.google.GoogleButtonUiContainer
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.auth_google_icon_desc
import hitchlogmp.composeapp.generated.resources.cancel
import hitchlogmp.composeapp.generated.resources.ic_google
import hitchlogmp.composeapp.generated.resources.logout_confirm
import hitchlogmp.composeapp.generated.resources.logout_message_anonymous
import hitchlogmp.composeapp.generated.resources.logout_message_regular
import hitchlogmp.composeapp.generated.resources.logout_message_unsaved
import hitchlogmp.composeapp.generated.resources.logout_title
import hitchlogmp.composeapp.generated.resources.profile_anonymous_code_hint
import hitchlogmp.composeapp.generated.resources.profile_anonymous_name
import hitchlogmp.composeapp.generated.resources.profile_anonymous_subtitle
import hitchlogmp.composeapp.generated.resources.profile_code_copied
import hitchlogmp.composeapp.generated.resources.profile_link_email
import hitchlogmp.composeapp.generated.resources.profile_link_google
import hitchlogmp.composeapp.generated.resources.profile_logout
import hitchlogmp.composeapp.generated.resources.profile_provider_google
import hitchlogmp.composeapp.generated.resources.profile_race_code_error
import hitchlogmp.composeapp.generated.resources.profile_race_code_hint
import hitchlogmp.composeapp.generated.resources.profile_race_code_retry
import hitchlogmp.composeapp.generated.resources.profile_race_code_title
import hitchlogmp.composeapp.generated.resources.profile_reissue
import hitchlogmp.composeapp.generated.resources.profile_reissue_message
import hitchlogmp.composeapp.generated.resources.profile_reissue_title
import hitchlogmp.composeapp.generated.resources.profile_share
import hitchlogmp.composeapp.generated.resources.profile_title
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.isGoogleAuthUiSupported
import org.gmautostop.hitchlogmp.shareText
import org.gmautostop.hitchlogmp.ui.ObserveAsEvents
import org.gmautostop.hitchlogmp.ui.ViewState
import org.gmautostop.hitchlogmp.ui.components.asStringSuspend
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLConfirmationDialog
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLNavigationBar
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLSection
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Profile — designs RcProfile (regular account), RcProfileAnon (anonymous), RcProfileReissue
 * (reissue dialog). Root composable: holds the ViewModel and handles events.
 */
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onSelectSection: (HLSection) -> Unit,
    signOut: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ProfileEvent.ShareCode -> if (!shareText(event.code)) {
                scope.launch { snackbarHostState.showSnackbar(getString(Res.string.profile_code_copied)) }
            }
            is ProfileEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(event.message.asStringSuspend())
            }
            ProfileEvent.SignOut -> signOut()
        }
    }

    ProfileScreen(
        state = state,
        onAction = viewModel::onAction,
        onSelectSection = onSelectSection,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
fun ProfileScreen(
    state: ProfileState,
    onAction: (ProfileAction) -> Unit,
    onSelectSection: (HLSection) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { ProfileHeader() },
        bottomBar = { HLNavigationBar(current = HLSection.Profile, onSelect = onSelectSection) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val account = state.account
            if (account != null) {
                AccountRow(account)
                if (account.isAnonymous) {
                    AnonymousCodeCard(isGoogleLinking = state.isGoogleLinking, onAction = onAction)
                } else {
                    RaceCodeCard(code = state.raceCode, isReissuing = state.isReissuing, onAction = onAction)
                }
            }
            TextButton(
                onClick = { onAction(ProfileAction.OnLogoutClick) },
                modifier = Modifier.height(44.dp),
                contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    text = stringResource(Res.string.profile_logout),
                    modifier = Modifier.padding(start = 8.dp),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    HLConfirmationDialog(
        visible = state.showReissueDialog,
        onDismiss = { onAction(ProfileAction.OnReissueDismiss) },
        title = stringResource(Res.string.profile_reissue_title),
        message = stringResource(Res.string.profile_reissue_message),
        confirmLabel = stringResource(Res.string.profile_reissue),
        cancelLabel = stringResource(Res.string.cancel),
        onConfirm = { onAction(ProfileAction.OnReissueConfirm) },
    )

    HLConfirmationDialog(
        visible = state.showLogoutDialog,
        onDismiss = { onAction(ProfileAction.OnLogoutDismiss) },
        title = stringResource(Res.string.logout_title),
        message = stringResource(
            when {
                state.account?.isAnonymous == true -> Res.string.logout_message_anonymous
                state.hasPendingWrites -> Res.string.logout_message_unsaved
                else -> Res.string.logout_message_regular
            }
        ),
        confirmLabel = stringResource(Res.string.logout_confirm),
        cancelLabel = stringResource(Res.string.cancel),
        onConfirm = { onAction(ProfileAction.OnLogoutConfirm) },
        icon = Icons.AutoMirrored.Filled.Logout,
        isDestructive = true,
    )
}

@Composable
private fun ProfileHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.profile_title),
            modifier = Modifier.semantics { heading() },
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun AccountRow(account: ProfileAccount) {
    Row(
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    if (account.isAnonymous) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (account.isAnonymous) {
                Icon(
                    Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            } else {
                Text(
                    text = avatarInitials(account.name, account.email),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val title: String
            val subtitle: String
            if (account.isAnonymous) {
                title = stringResource(Res.string.profile_anonymous_name)
                subtitle = stringResource(Res.string.profile_anonymous_subtitle)
            } else {
                val google = if (account.isGoogle) stringResource(Res.string.profile_provider_google) else null
                // Design: name, then «email · Google». Without a name the email is the title.
                title = account.name ?: account.email.orEmpty()
                subtitle = listOfNotNull(account.email.takeIf { account.name != null }, google).joinToString(" · ")
            }
            Text(
                text = title,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ProfileCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
    }
}

@Composable
private fun CardTitle() {
    Text(
        text = stringResource(Res.string.profile_race_code_title),
        modifier = Modifier.semantics { heading() },
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun CardText(text: String) {
    Text(
        text = text,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** RcProfile: the code in monospace 32 sp, «Поделиться» and «Перевыпустить». */
@Composable
private fun RaceCodeCard(code: ViewState<String>, isReissuing: Boolean, onAction: (ProfileAction) -> Unit) {
    ProfileCard {
        CardTitle()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(16.dp)
                .height(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                code is ViewState.Show && !isReissuing -> Text(
                    text = code.value,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 32.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 3.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                // Not in the design: loading and error states of the code.
                code is ViewState.Error -> CardText(stringResource(Res.string.profile_race_code_error))
                else -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
            }
        }
        CardText(stringResource(Res.string.profile_race_code_hint))
        if (code is ViewState.Error) {
            ProfileOutlinedButton(onClick = { onAction(ProfileAction.OnRetryCode) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.profile_race_code_retry), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        } else {
            val ready = code is ViewState.Show && !isReissuing
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onAction(ProfileAction.OnShareClick) },
                    enabled = ready,
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    ButtonLabel(Icons.Default.Share, stringResource(Res.string.profile_share))
                }
                ProfileOutlinedButton(
                    onClick = { onAction(ProfileAction.OnReissueClick) },
                    enabled = ready,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                ) {
                    ButtonLabel(Icons.Default.Autorenew, stringResource(Res.string.profile_reissue))
                }
            }
        }
    }
}

/** RcProfileAnon: no code; «Привязать Google» / «Привязать email» — chronicles are kept. */
@Composable
private fun AnonymousCodeCard(isGoogleLinking: Boolean, onAction: (ProfileAction) -> Unit) {
    ProfileCard {
        CardTitle()
        CardText(stringResource(Res.string.profile_anonymous_code_hint))
        // Google Sign-In UI exists on Android and iOS only (KMPAuth); the web app has no Google sign-in.
        if (isGoogleAuthUiSupported()) {
            GoogleButtonUiContainer(
                modifier = Modifier.fillMaxWidth(),
                onGoogleSignInResult = { googleUser ->
                    onAction(ProfileAction.OnGoogleLinkResult(googleUser?.idToken, googleUser?.accessToken))
                },
            ) {
                ProfileOutlinedButton(
                    onClick = {
                        onAction(ProfileAction.OnGoogleLinkStarted)
                        this.onClick()
                    },
                    enabled = !isGoogleLinking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isGoogleLinking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Image(
                            painter = painterResource(Res.drawable.ic_google),
                            contentDescription = stringResource(Res.string.auth_google_icon_desc),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = stringResource(Res.string.profile_link_google),
                        modifier = Modifier.padding(start = 10.dp),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        // TODO(2.6): linking email needs the «Перевести в обычный аккаунт» screen (email + password,
        //  «account already exists» warning), which is not in the design yet. Disabled until then;
        //  the data part is ready: AccountSession.linkAnonymousAccount(AccountCredential.EmailPassword).
        ProfileOutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Mail, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(Res.string.profile_link_email),
                modifier = Modifier.padding(start = 10.dp),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun ProfileOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
        content = content,
    )
}

@Composable
private fun ButtonLabel(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Text(text = text, modifier = Modifier.padding(start = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.Medium)
}

// ── Previews ─────────────────────────────────────────────────────────────────

private class ProfileStatePreviewProvider : PreviewParameterProvider<ProfileState> {
    private val regular = ProfileAccount(
        isAnonymous = false,
        name = "Иван Петров",
        email = "ivan.petrov@gmail.com",
        isGoogle = true,
    )
    override val values: Sequence<ProfileState> = sequenceOf(
        ProfileState(account = regular, raceCode = ViewState.Show("K7QF-2MXA")),
        ProfileState(account = ProfileAccount(isAnonymous = true)),
        ProfileState(account = regular, raceCode = ViewState.Show("K7QF-2MXA"), showReissueDialog = true),
    )
}

@Preview
@Composable
private fun ProfileScreenPreview(@PreviewParameter(ProfileStatePreviewProvider::class) state: ProfileState) {
    HLTheme {
        ProfileScreen(state = state, onAction = {}, onSelectSection = {})
    }
}
