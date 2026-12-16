package org.gmautostop.hitchlogmp.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.gmautostop.hitchlogmp.ui.hitchlog.ChronicleAuthorAvatar
import org.gmautostop.hitchlogmp.ui.races.ChronicleAuthor

@Composable
internal fun HistoryOperationAuthor(author: ChronicleAuthor) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ChronicleAuthorAvatar(author, size = 20.dp, fontSize = 10.sp)
        Text(author.name, style = HLTypography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
