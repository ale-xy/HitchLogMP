package org.gmautostop.hitchlogmp.ui.designsystem.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.nav_chronicles
import hitchlogmp.composeapp.generated.resources.nav_profile
import hitchlogmp.composeapp.generated.resources.nav_races
import hitchlogmp.composeapp.generated.resources.nav_sections
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Top-level sections (design RcNotes / RcProfile: «Хроники» · «Гонки» · «Профиль»).
 * «Гонки» does nothing until «Мои гонки» (task 2.7).
 */
enum class HLSection(val label: StringResource, val icon: ImageVector) {
    Chronicles(Res.string.nav_chronicles, Icons.Default.AutoStories),
    Races(Res.string.nav_races, Icons.Default.Flag),
    Profile(Res.string.nav_profile, Icons.Default.Person),
}

/** M3 NavigationBar: surface-container background, secondary-container pill on the current section. */
@Composable
fun HLNavigationBar(
    current: HLSection,
    onSelect: (HLSection) -> Unit,
    modifier: Modifier = Modifier,
    labelTextStyle: TextStyle = HLTypography.labelSmall,
) {
    val sectionsLabel = stringResource(Res.string.nav_sections)
    NavigationBar(
        modifier = modifier.semantics { contentDescription = sectionsLabel },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        HLSection.entries.forEach { section ->
            val selected = section == current
            NavigationBarItem(
                selected = selected,
                onClick = { if (!selected) onSelect(section) },
                icon = { Icon(section.icon, contentDescription = null) },
                label = {
                    Text(
                        text = stringResource(section.label),
                        style = labelTextStyle,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Preview
@Composable
private fun NavigationBarPreview() {
    HLTheme {
        HLNavigationBar(current = HLSection.Profile, onSelect = {})
    }
}
