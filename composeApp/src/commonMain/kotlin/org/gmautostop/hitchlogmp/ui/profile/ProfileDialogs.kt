package org.gmautostop.hitchlogmp.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.cancel
import hitchlogmp.composeapp.generated.resources.link_conflict_email_text
import hitchlogmp.composeapp.generated.resources.link_conflict_email_title
import hitchlogmp.composeapp.generated.resources.link_conflict_google_text
import hitchlogmp.composeapp.generated.resources.link_conflict_google_title
import hitchlogmp.composeapp.generated.resources.link_conflict_other_email
import hitchlogmp.composeapp.generated.resources.link_conflict_sign_in
import hitchlogmp.composeapp.generated.resources.link_conflict_warning
import hitchlogmp.composeapp.generated.resources.link_email_verification_failed_text
import hitchlogmp.composeapp.generated.resources.link_email_verification_failed_title
import hitchlogmp.composeapp.generated.resources.link_email_verification_later
import hitchlogmp.composeapp.generated.resources.link_email_verification_retry
import hitchlogmp.composeapp.generated.resources.link_error_network
import hitchlogmp.composeapp.generated.resources.link_error_title
import hitchlogmp.composeapp.generated.resources.link_error_unknown
import hitchlogmp.composeapp.generated.resources.link_google_progress
import hitchlogmp.composeapp.generated.resources.link_retry
import hitchlogmp.composeapp.generated.resources.profile_name_label
import hitchlogmp.composeapp.generated.resources.profile_name_message
import hitchlogmp.composeapp.generated.resources.profile_name_save
import hitchlogmp.composeapp.generated.resources.profile_name_title
import org.jetbrains.compose.resources.stringResource

/**
 * Dialogs of linking an account: progress (Google), «already in use», error
 * (design RcAccountLinkEmail). [onOtherEmail] is set only for the email conflict.
 */
@Composable
fun LinkDialogHost(
    dialog: LinkDialog,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onSignInExisting: () -> Unit,
    onOtherEmail: (() -> Unit)? = null,
    onRetryEmailVerification: (() -> Unit)? = null,
) {
    when (dialog) {
        LinkDialog.None -> Unit
        LinkDialog.Progress -> AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    Text(
                        text = stringResource(Res.string.link_google_progress),
                        modifier = Modifier.padding(start = 16.dp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
        )
        is LinkDialog.Conflict -> AlertDialog(
            onDismissRequest = onCancel,
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = {
                Text(
                    stringResource(
                        if (dialog.isGoogle) Res.string.link_conflict_google_title else Res.string.link_conflict_email_title
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(
                            if (dialog.isGoogle) Res.string.link_conflict_google_text else Res.string.link_conflict_email_text
                        )
                    )
                    Text(
                        text = stringResource(Res.string.link_conflict_warning),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                }
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!dialog.isGoogle && onOtherEmail != null) {
                        TextButton(onClick = onOtherEmail) { Text(stringResource(Res.string.link_conflict_other_email)) }
                    }
                    TextButton(
                        onClick = onSignInExisting,
                        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                    ) { Text(stringResource(Res.string.link_conflict_sign_in)) }
                    TextButton(onClick = onCancel) { Text(stringResource(Res.string.cancel)) }
                }
            },
        )
        is LinkDialog.Error -> AlertDialog(
            onDismissRequest = onCancel,
            icon = {
                Icon(
                    if (dialog.isNetwork) Icons.Default.WifiOff else Icons.Default.Error,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            title = {
                Text(
                    stringResource(Res.string.link_error_title),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            },
            text = {
                Text(
                    stringResource(if (dialog.isNetwork) Res.string.link_error_network else Res.string.link_error_unknown)
                )
            },
            dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(Res.string.cancel)) } },
            confirmButton = { Button(onClick = onRetry) { Text(stringResource(Res.string.link_retry)) } },
        )
        LinkDialog.EmailVerificationFailed -> AlertDialog(
            onDismissRequest = onCancel,
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = {
                Text(
                    stringResource(Res.string.link_email_verification_failed_title),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            },
            text = {
                Text(stringResource(Res.string.link_email_verification_failed_text))
            },
            dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(Res.string.link_email_verification_later)) } },
            confirmButton = { Button(onClick = { onRetryEmailVerification?.invoke() }) { Text(stringResource(Res.string.link_email_verification_retry)) } },
        )
    }
}

/** «Твоё имя» (design RcAccountLinkEmail, scenario name-dialog). */
@Composable
fun NameDialog(
    name: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.profile_name_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text(stringResource(Res.string.profile_name_message))
                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(Res.string.profile_name_label)) },
                    singleLine = true,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
        confirmButton = {
            TextButton(onClick = onSave, enabled = name.isNotBlank()) {
                Text(stringResource(Res.string.profile_name_save))
            }
        },
    )
}
