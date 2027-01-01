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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withLink
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.auth_google_icon_desc
import hitchlogmp.composeapp.generated.resources.profile_banner_dismiss
import hitchlogmp.composeapp.generated.resources.profile_edit_name
import hitchlogmp.composeapp.generated.resources.profile_linked
import hitchlogmp.composeapp.generated.resources.profile_linked_email_text
import hitchlogmp.composeapp.generated.resources.profile_provider_email
import hitchlogmp.composeapp.generated.resources.profile_race_code_error_hint
import hitchlogmp.composeapp.generated.resources.profile_race_code_loading
import hitchlogmp.composeapp.generated.resources.profile_set_name
import hitchlogmp.composeapp.generated.resources.profile_name_add
import hitchlogmp.composeapp.generated.resources.profile_name_label
import hitchlogmp.composeapp.generated.resources.profile_name_message
import hitchlogmp.composeapp.generated.resources.profile_name_missing
import hitchlogmp.composeapp.generated.resources.profile_name_prompt_hint
import hitchlogmp.composeapp.generated.resources.profile_name_prompt_later
import hitchlogmp.composeapp.generated.resources.profile_name_prompt_title
import hitchlogmp.composeapp.generated.resources.profile_name_save
import hitchlogmp.composeapp.generated.resources.profile_sign_in_by_email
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
import hitchlogmp.composeapp.generated.resources.profile_copy_code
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
    linkedEmail: String? = null,
    onLinkedEmailConsumed: () -> Unit = {},
    onLinkEmail: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(linkedEmail) {
        if (linkedEmail != null) {
            viewModel.onAction(ProfileAction.OnEmailLinked(linkedEmail))
            onLinkedEmailConsumed()
        }
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ProfileEvent.ShareCode -> if (!shareText(event.code)) {
                scope.launch { snackbarHostState.showSnackbar(getString(Res.string.profile_code_copied)) }
            }
            is ProfileEvent.CopyCode -> scope.launch {
                clipboard.setText(AnnotatedString(event.code))
                snackbarHostState.showSnackbar(getString(Res.string.profile_code_copied))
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
        onLinkEmail = onLinkEmail,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
fun ProfileScreen(
    state: ProfileState,
    onAction: (ProfileAction) -> Unit,
    onSelectSection: (HLSection) -> Unit,
    onLinkEmail: () -> Unit = {},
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
            state.linkedEmailBanner?.let { email ->
                LinkedEmailBanner(email = email, onDismiss = { onAction(ProfileAction.OnBannerDismiss) })
            }
            if (account != null) {
                AccountRow(
                    account = account,
                    showSetName = !state.showNamePrompt && !state.showAddNameBanner,
                    onAction = onAction,
                )
                when {
                    account.isAnonymous ->
                        AnonymousCodeCard(state = state, onLinkEmail = onLinkEmail, onAction = onAction)
                    state.showNamePrompt -> NamePromptCard(
                        name = state.nameDraft,
                        isSaving = state.isSavingName,
                        onAction = onAction,
                    )
                    else -> {
                        RaceCodeCard(code = state.raceCode, isReissuing = state.isReissuing, onAction = onAction)
                        if (state.showAddNameBanner) AddNameBanner(onAddName = { onAction(ProfileAction.OnNameClick) })
                    }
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

    LinkDialogHost(
        dialog = state.linkDialog,
        onCancel = { onAction(ProfileAction.OnLinkDialogCancel) },
        onRetry = { onAction(ProfileAction.OnLinkRetry) },
        onSignInExisting = { onAction(ProfileAction.OnLinkSignInExisting) },
    )

    if (state.showNameDialog) {
        NameDialog(
            name = state.nameDraft,
            onNameChange = { onAction(ProfileAction.OnNameChange(it)) },
            onDismiss = { onAction(ProfileAction.OnNameDismiss) },
            onSave = { onAction(ProfileAction.OnNameSave) },
        )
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
private fun AccountRow(account: ProfileAccount, showSetName: Boolean, onAction: (ProfileAction) -> Unit) {
  val hasInitials = !account.isAnonymous && account.name != null
  Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    if (hasInitials) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (!hasInitials) {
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
            val providerLabel = if (account.isGoogle) {
                stringResource(Res.string.profile_provider_google)
            } else {
                stringResource(Res.string.profile_provider_email)
            }
            val signInByEmail = stringResource(Res.string.profile_sign_in_by_email)
            if (account.isAnonymous) {
                title = stringResource(Res.string.profile_anonymous_name)
                subtitle = stringResource(Res.string.profile_anonymous_subtitle)
            } else {
                // Design: name, then «email · Google / Email». Without a name: the email and «Вход по email».
                title = account.name ?: account.email.orEmpty()
                subtitle = if (account.name != null) {
                    listOfNotNull(account.email, providerLabel).joinToString(" · ")
                } else {
                    signInByEmail
                }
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
        if (account.canRename) {
            IconButton(onClick = { onAction(ProfileAction.OnNameClick) }) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = stringResource(Res.string.profile_edit_name),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
    if (account.needsName && showSetName) {
        OutlinedButton(
            onClick = { onAction(ProfileAction.OnNameClick) },
            modifier = Modifier.padding(start = 64.dp).height(40.dp),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
        ) {
            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(Res.string.profile_set_name),
                modifier = Modifier.padding(start = 8.dp),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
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

/** RcProfile: the participant code, copy, share and reissue actions; code-loading and code-error. */
@Composable
private fun RaceCodeCard(code: ViewState<String>, isReissuing: Boolean, onAction: (ProfileAction) -> Unit) {
    ProfileCard {
        CardTitle()
        when (code) {
            is ViewState.Show -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = code.value,
                    modifier = Modifier.weight(1f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(
                    onClick = { onAction(ProfileAction.OnCopyCodeClick) },
                    enabled = !isReissuing,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = stringResource(Res.string.profile_copy_code),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            is ViewState.Error -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    Icons.Default.Error,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(22.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(Res.string.profile_race_code_error),
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = stringResource(Res.string.profile_race_code_error_hint),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            else -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                CardText(stringResource(Res.string.profile_race_code_loading))
            }
        }
        CardText(stringResource(Res.string.profile_race_code_hint))
        if (code is ViewState.Error) {
            Button(
                onClick = { onAction(ProfileAction.OnRetryCode) },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(22.dp),
            ) {
                ButtonLabel(Icons.Default.Refresh, stringResource(Res.string.profile_race_code_retry))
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

/** «Как тебя называть?» before the first code (designs m-AppNamePrompt, m-AppNameInput). */
@Composable
private fun NamePromptCard(name: String, isSaving: Boolean, onAction: (ProfileAction) -> Unit) {
    ProfileCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(Res.string.profile_name_prompt_title),
                modifier = Modifier.semantics { heading() },
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            CardText(stringResource(Res.string.profile_name_message))
        }
        OutlinedTextField(
            value = name,
            onValueChange = { onAction(ProfileAction.OnNameChange(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(Res.string.profile_name_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAction(ProfileAction.OnNamePromptSave) }),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            TextButton(onClick = { onAction(ProfileAction.OnNamePromptLater) }, enabled = !isSaving) {
                Text(stringResource(Res.string.profile_name_prompt_later))
            }
            Button(
                onClick = { onAction(ProfileAction.OnNamePromptSave) },
                enabled = name.isNotBlank() && !isSaving,
            ) {
                Text(stringResource(Res.string.profile_name_save))
            }
        }
    }
    Text(
        text = stringResource(Res.string.profile_name_prompt_hint),
        modifier = Modifier.fillMaxWidth(),
        fontSize = 14.sp,
        lineHeight = 20.sp,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** «Арбитр не увидит твоё имя. Добавить имя» under the code after «Позже» (design m-AppNameLater). */
@Composable
private fun AddNameBanner(onAddName: () -> Unit) {
    val missing = stringResource(Res.string.profile_name_missing)
    val add = stringResource(Res.string.profile_name_add)
    val linkColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Default.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = buildAnnotatedString {
                append(missing)
                append(" ")
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "add_name",
                        styles = TextLinkStyles(SpanStyle(color = linkColor, fontWeight = FontWeight.Medium)),
                        linkInteractionListener = { onAddName() },
                    )
                ) { append(add) }
            },
            modifier = Modifier.weight(1f),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/** «Аккаунт привязан, хроники сохранены» + the verification email notice, closed with the cross. */
@Composable
private fun LinkedEmailBanner(email: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Default.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(Res.string.profile_linked),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = stringResource(Res.string.profile_linked_email_text, email),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
            Icon(
                Icons.Default.Close,
                contentDescription = stringResource(Res.string.profile_banner_dismiss),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Anonymous profile actions keep its chronicles when a provider is linked. */
@Composable
private fun AnonymousCodeCard(state: ProfileState, onLinkEmail: () -> Unit, onAction: (ProfileAction) -> Unit) {
    ProfileCard {
        CardTitle()
        CardText(stringResource(Res.string.profile_anonymous_code_hint))
        PlatformGoogleLink(onAction) { onClick ->
            ProfileOutlinedButton(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                enabled = state.linkDialog != LinkDialog.Progress,
            ) {
                Image(
                    painter = painterResource(Res.drawable.ic_google),
                    contentDescription = stringResource(Res.string.auth_google_icon_desc),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(Res.string.profile_link_google),
                    modifier = Modifier.padding(start = 10.dp),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        ProfileOutlinedButton(onClick = onLinkEmail, modifier = Modifier.fillMaxWidth()) {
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
    Text(
        text = text,
        modifier = Modifier.padding(start = 8.dp),
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
    )
}

// ── Previews ─────────────────────────────────────────────────────────────────

private class ProfileStatePreviewProvider : PreviewParameterProvider<ProfileState> {
    private val regular = ProfileAccount(
        isAnonymous = false,
        name = "Иван Петров",
        email = "ivan.petrov@gmail.com",
        isGoogle = true,
    )
    private val noName = ProfileAccount(isAnonymous = false, email = "ivan.petrov@example.com")
    override val values: Sequence<ProfileState> = sequenceOf(
        ProfileState(account = regular, raceCode = ViewState.Show("K7QF-2MXA")),
        ProfileState(account = ProfileAccount(isAnonymous = true)),
        ProfileState(account = regular, raceCode = ViewState.Show("K7QF-2MXA"), showReissueDialog = true),
        ProfileState(account = noName, showNamePrompt = true),
        ProfileState(account = noName, showNamePrompt = true, nameDraft = "Иван"),
        ProfileState(account = noName, raceCode = ViewState.Show("K7QF-2MXA")),
    )
}

@Preview
@Composable
private fun ProfileScreenPreview(@PreviewParameter(ProfileStatePreviewProvider::class) state: ProfileState) {
    HLTheme {
        ProfileScreen(state = state, onAction = {}, onSelectSection = {})
    }
}
