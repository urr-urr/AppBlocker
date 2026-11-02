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
    ScreenScaffold(title = "Mehr") { padding ->
        LazyColumn(contentPadding = padding) {
            item { SectionHeader("Sperren") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Schlafenszeit",
                        subtitle = if (settings.bedtime.enabled)
                            "${Format.minuteOfDay(settings.bedtime.startMin)} – ${Format.minuteOfDay(settings.bedtime.endMin)} · ${settings.bedtime.apps.size} Apps"
                        else "Aus",
                        icon = Icons.Default.Bedtime,
                        onClick = { nav.navigate(Routes.BEDTIME) },
                    )
                    SettingRow(
                        title = "Websites & Kurzvideos",
                        subtitle = "${settings.blockedWebsites.size} Websites · ${settings.blockedShorts.size} Kurzvideo-Feeds gesperrt",
                        icon = Icons.Default.Block,
                        onClick = { nav.navigate(Routes.CONTENT) },
                    )
                }
            }
            item { SectionHeader("Statistik") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Ausgeschlossene Apps",
                        subtitle = "${settings.excludedApps.size} Apps zählen nicht zur Gesamtzeit",
                        icon = Icons.Default.PieChart,
                        onClick = { nav.navigate(Routes.EXCLUDED) },
                    )
                }
            }
            item { SectionHeader("Darstellung") }
            item {
                SettingsCard {
                    SwitchRow(
                        title = "Immer dunkel (AMOLED)",
                        subtitle = if (settings.alwaysDark) "Reines Schwarz, unabhängig vom Systemdesign. Spart auf OLED-Displays Akku."
                        else "Hell oder dunkel wie das System, dunkel in reinem Schwarz",
                        icon = Icons.Default.DarkMode,
                        checked = settings.alwaysDark,
                        onCheckedChange = { on -> g.settings.update { it.copy(alwaysDark = on) } },
                    )
                }
            }
            item { SectionHeader("Schutz & System") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Unbesiegbar-Modus & Schutz",
                        subtitle = if (settings.invincibleMode) "Aktiv" else "Manipulationsschutz, Notfallpause, Erinnerungen, App-Sperre",
                        icon = Icons.Default.Shield,
                        onClick = { nav.navigate(Routes.PROTECTION) },
                    )
                    SettingRow(
                        title = "Berechtigungen",
                        subtitle = if (missing == 0) "Alles Wichtige erteilt" else "$missing wichtige Berechtigung(en) fehlen",
                        icon = Icons.Default.Security,
                        onClick = { nav.navigate(Routes.PERMISSIONS) },
                    )
                    SettingRow(
                        title = "Sicherung",
                        subtitle = "Aus Mindful übernehmen, exportieren, importieren",
                        icon = Icons.Default.Save,
                        onClick = { nav.navigate(Routes.BACKUP) },
                    )
                }
            }
            item {
                Text(
                    "AppBlocker ${BuildConfig.VERSION_NAME} · arbeitet komplett offline, keine Daten verlassen das Gerät.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
