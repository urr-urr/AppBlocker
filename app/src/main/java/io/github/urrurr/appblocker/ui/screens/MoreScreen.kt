package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.BuildConfig
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.system.Permissions
import io.github.urrurr.appblocker.ui.Routes
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingRow
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.components.SwitchRow

@Composable
fun MoreScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    val settings by g.settings.state.collectAsStateWithLifecycle()
    val missing = rememberOnResume {
        listOf(Permissions.usageAccess(context), Permissions.accessibility(context)).count { !it }
    }
    ScreenScaffold(title = "More") { padding ->
        LazyColumn(contentPadding = padding) {
            item { SectionHeader("Blocking") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Bedtime",
                        subtitle = if (settings.bedtime.enabled)
                            "${Format.minuteOfDay(settings.bedtime.startMin)} – ${Format.minuteOfDay(settings.bedtime.endMin)} · ${settings.bedtime.apps.size} Apps"
                        else "Off",
                        icon = Icons.Default.Bedtime,
                        onClick = { nav.navigate(Routes.BEDTIME) },
                    )
                    SettingRow(
                        title = "Websites & short videos",
                        subtitle = "${settings.blockedWebsites.size} websites · ${settings.blockedShorts.size} short video feeds blocked",
                        icon = Icons.Default.Block,
                        onClick = { nav.navigate(Routes.CONTENT) },
                    )
                }
            }
            item { SectionHeader("Stats") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Excluded apps",
                        subtitle = "${settings.excludedApps.size} apps don't count towards the total",
                        icon = Icons.Default.PieChart,
                        onClick = { nav.navigate(Routes.EXCLUDED) },
                    )
                }
            }
            item { SectionHeader("Appearance") }
            item {
                SettingsCard {
                    SwitchRow(
                        title = "Always dark (AMOLED)",
                        subtitle = if (settings.alwaysDark) "Pure black, regardless of the system theme. Saves battery on OLED displays."
                        else "Light or dark like the system, dark in pure black",
                        icon = Icons.Default.DarkMode,
                        checked = settings.alwaysDark,
                        onCheckedChange = { on -> g.settings.update { it.copy(alwaysDark = on) } },
                    )
                }
            }
            item { SectionHeader("Protection & system") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Invincible mode & protection",
                        subtitle = if (settings.invincibleMode) "On" else "Tamper protection, emergency pause, reminders, app lock",
                        icon = Icons.Default.Shield,
                        onClick = { nav.navigate(Routes.PROTECTION) },
                    )
                    SettingRow(
                        title = "Permissions",
                        subtitle = if (missing == 0) "All important ones granted" else "$missing important permission(s) missing",
                        icon = Icons.Default.Security,
                        onClick = { nav.navigate(Routes.PERMISSIONS) },
                    )
                    SettingRow(
                        title = "Backup",
                        subtitle = "Import from Mindful, export, import",
                        icon = Icons.Default.Save,
                        onClick = { nav.navigate(Routes.BACKUP) },
                    )
                }
            }
            item {
                Text(
                    "AppBlocker ${BuildConfig.VERSION_NAME} · works fully offline, no data leaves the device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
