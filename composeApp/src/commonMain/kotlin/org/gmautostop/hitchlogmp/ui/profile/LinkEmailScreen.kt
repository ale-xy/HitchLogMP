package org.gmautostop.hitchlogmp.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.email_label
import hitchlogmp.composeapp.generated.resources.link_email_confirm_label
import hitchlogmp.composeapp.generated.resources.link_email_intro
import hitchlogmp.composeapp.generated.resources.link_email_submit
import hitchlogmp.composeapp.generated.resources.link_email_submitting
import hitchlogmp.composeapp.generated.resources.link_email_title
import hitchlogmp.composeapp.generated.resources.link_password_hide
import hitchlogmp.composeapp.generated.resources.link_password_show
import hitchlogmp.composeapp.generated.resources.password_label
import org.gmautostop.hitchlogmp.ui.ObserveAsEvents
import org.gmautostop.hitchlogmp.ui.components.UiText
import org.gmautostop.hitchlogmp.ui.components.asString
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLButton
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLTopBar
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.hlFilledTextFieldColors
import org.jetbrains.compose.resources.stringResource

/** «Привязать email» — design RcAccountLinkEmail (link-email*, link-error). Root: ViewModel and events. */
@Composable
fun LinkEmailScreen(
    onNavigateBack: () -> Unit,
    onLinked: (email: String) -> Unit,
    onSignedIn: () -> Unit,
    viewModel: LinkEmailViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is LinkEmailEvent.Linked -> onLinked(event.email)
            LinkEmailEvent.SignedIn -> onSignedIn()
        }
    }
    LinkEmailScreen(state = state, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@Composable
fun LinkEmailScreen(
    state: LinkEmailState,
    onAction: (LinkEmailAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { HLTopBar(title = stringResource(Res.string.link_email_title), onNavigateUp = onNavigateBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(Res.string.link_email_intro),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            LinkField(
                value = state.email,
                label = stringResource(Res.string.email_label),
                error = state.emailError,
                enabled = !state.isSending,
                keyboardType = KeyboardType.Email,
                onChange = { onAction(LinkEmailAction.OnEmailChange(it)) },
            )
            LinkField(
                value = state.password,
                label = stringResource(Res.string.password_label),
                error = state.passwordError,
                enabled = !state.isSending,
                isPassword = true,
                onChange = { onAction(LinkEmailAction.OnPasswordChange(it)) },
            )
            LinkField(
                value = state.confirm,
                label = stringResource(Res.string.link_email_confirm_label),
                error = state.confirmError,
                enabled = !state.isSending,
                isPassword = true,
                onChange = { onAction(LinkEmailAction.OnConfirmChange(it)) },
            )
            Spacer(Modifier.height(8.dp))
            HLButton(
                onClick = { onAction(LinkEmailAction.OnSubmit) },
                enabled = state.isSubmitEnabled,
                leadingIcon = if (state.isSending) {
                    { CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp) }
                } else null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(
                        if (state.isSending) Res.string.link_email_submitting else Res.string.link_email_submit
                    ),
                    style = HLTypography.labelLarge,
                )
            }
        }
    }

    LinkDialogHost(
        dialog = state.dialog,
        onCancel = { onAction(LinkEmailAction.OnDialogCancel) },
        onRetry = { onAction(LinkEmailAction.OnRetry) },
        onSignInExisting = { onAction(LinkEmailAction.OnSignInExisting) },
        onOtherEmail = { onAction(LinkEmailAction.OnOtherEmail) },
        onRetryEmailVerification = { onAction(LinkEmailAction.OnRetryEmailVerification) },
    )
}

@Composable
private fun LinkField(
    value: String,
    label: String,
    error: UiText?,
    enabled: Boolean,
    onChange: (String) -> Unit,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    var visible by remember { mutableStateOf(false) }
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = error?.let { { Text(it.asString()) } },
        isError = error != null,
        enabled = enabled,
        singleLine = true,
        colors = hlFilledTextFieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = if (isPassword) KeyboardType.Password else keyboardType),
        visualTransformation = if (isPassword && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (isPassword) {
            {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        imageVector = if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = stringResource(
                            if (visible) Res.string.link_password_hide else Res.string.link_password_show
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else null,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Preview
@Composable
private fun LinkEmailScreenPreview() {
    HLTheme {
        LinkEmailScreen(
            state = LinkEmailState(email = "ivan.petrov@mail", password = "12345", confirm = "123456"),
            onAction = {},
            onNavigateBack = {},
        )
    }
}
