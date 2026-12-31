package com.ydskelime.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** YDS Mind v6.0 5 sekmeli ana alt gezinme yapısı. */
enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME(Routes.HOME, "Ana Sayfa", Icons.Filled.Home),
    WORDS(Routes.WORDS_HUB, "Kelimeler", Icons.AutoMirrored.Filled.List),
    GRAMMAR(Routes.GRAMMAR, "Gramer", Icons.Filled.Info),
    EXAMS(Routes.EXAMS_HUB, "Sınavlar", Icons.Filled.Create),
    SETTINGS(Routes.SETTINGS, "Ayarlar", Icons.Filled.Settings);

    companion object {
        val ROUTES: Set<String> = entries.map { it.route }.toSet()
        fun fromRoute(route: String?): MainTab? = entries.firstOrNull { it.route == route }
    }
}

@Composable
fun YdsBottomBar(
    currentRoute: String?,
    onSelect: (MainTab) -> Unit,
) {
    val active = MainTab.fromRoute(currentRoute) ?: return
    androidx.compose.foundation.layout.Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == active
                NavigationBarItem(
                    selected = selected,
                    onClick = { if (!selected) onSelect(tab) },
                    modifier = Modifier.semantics { contentDescription = tab.label },
                    icon = { Icon(tab.icon, contentDescription = null) },
                    label = {
                        Text(
                            tab.label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
