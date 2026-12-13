package org.gmautostop.hitchlogmp.ui.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLShapes
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLSpacing
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography

/**
 * Section header component for grouped lists.
 * Used as sticky header in LazyColumn to separate content by date or category.
 *
 * @param text Header text (typically uppercase)
 * @param modifier Optional modifier
 */
@Composable
fun HLSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = HLTypography.labelMedium,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    outerPadding: PaddingValues = PaddingValues(start = HLSpacing.xl, end = HLSpacing.xl, top = HLSpacing.lg, bottom = HLSpacing.sm),
    contentPadding: PaddingValues = PaddingValues(horizontal = HLSpacing.xl, vertical = HLSpacing.md),
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(outerPadding)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(HLShapes.small)
                .background(containerColor)
                .padding(contentPadding)
        ) {
            Text(
                text = text,
                style = textStyle.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ── Previews ─────────────────────────────────────────────────────────────────

@Preview
@Composable
private fun SectionHeaderPreview() {
    HLTheme {
        Column(Modifier.background(MaterialTheme.colorScheme.background)) {
            HLSectionHeader(text = "28 АПРЕЛЯ 2026")
            HLSectionHeader(text = "ПОНЕДЕЛЬНИК")
            HLSectionHeader(text = "СЕГОДНЯ")
        }
    }
}
