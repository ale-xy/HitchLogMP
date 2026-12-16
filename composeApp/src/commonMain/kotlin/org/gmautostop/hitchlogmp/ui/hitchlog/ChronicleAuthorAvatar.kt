package org.gmautostop.hitchlogmp.ui.hitchlog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import org.gmautostop.hitchlogmp.ui.races.ChronicleAuthor
import org.gmautostop.hitchlogmp.ui.races.authorInitials

@Composable
internal fun ChronicleAuthorAvatar(author: ChronicleAuthor, size: Dp, fontSize: TextUnit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(size)
            .background(if (author.isLeader) colors.primaryContainer else colors.secondaryContainer, CircleShape)
            .semantics { contentDescription = author.name },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = authorInitials(author.name),
            color = if (author.isLeader) colors.onPrimaryContainer else colors.onSecondaryContainer,
            fontSize = fontSize,
            lineHeight = fontSize,
            maxLines = 1,
            fontWeight = FontWeight.Bold,
        )
    }
}
