package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NoAdultContent
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.data.AppSettings
import io.github.urrurr.appblocker.data.ShortsPlatform
import io.github.urrurr.appblocker.enforce.Browsers
import io.github.urrurr.appblocker.enforce.Guard
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.components.DurationDialog
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.components.SettingRow
import io.github.urrurr.appblocker.ui.components.SwitchRow
import io.github.urrurr.appblocker.ui.components.TextInputDialog
import io.github.urrurr.appblocker.ui.rememberGuard

@Composable
fun ContentScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    val guard = rememberGuard()
    val settings by g.settings.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var editAllowance by remember { mutableStateOf(false) }
    rememberNow(10_000) // refresh "used today"

    fun save(transform: (AppSettings) -> AppSettings) {
        val new = transform(settings)
        val running = g.focus.openSession.value?.isRunning(System.currentTimeMillis()) == true
        guard.run(Guard.isLoosening(settings, new, running)) { g.settings.update(transform) }
    }

    ScreenScaffold(title = "Websites & Kurzvideos", onBack = { nav.popBackStack() }) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                Text(
                    "Funktioniert über die Bedienungshilfe: Die Adresszeile unterstützter Browser (u. a. Vanadium, " +
                        "Chromium, Firefox/Fennec/IronFox, Brave, DuckDuckGo) bzw. die Kurzvideo-Ansicht der Apps wird erkannt.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
                )
            }
            item { SectionHeader("Kurzvideos") }
            item {
                SettingsCard {
                    ShortsPlatform.entries.forEach { p ->
                        SwitchRow(
                            title = p.label,
                            icon = Icons.Default.Slideshow,
                            checked = settings.isShortsBlocked(p),
                            onCheckedChange = { on ->
                                save { it.copy(blockedShorts = if (on) it.blockedShorts + p.name else it.blockedShorts - p.name) }
                            },
                        )
                    }
                    val used = g.contentGuard.shortsUsedToday()
                    SettingRow(
                        title = "Tägliches Kontingent",
                        subtitle = if (settings.shortsAllowanceMin == 0) "Keins – sofort sperren"
                        else "${Format.duration(settings.shortsAllowanceMin * 60_000L)} pro Tag · heute genutzt: ${Format.duration(used)}",
                        icon = Icons.Default.HourglassBottom,
                        onClick = { editAllowance = true },
                    )
                }
            }

            item { SectionHeader("Websites") }
            item {
                SettingsCard {
                    SwitchRow(
                        title = "Erotik-Websites sperren",
                        subtitle = "Integrierte Liste und Schlüsselwörter",
                        icon = Icons.Default.NoAdultContent,
                        checked = settings.blockAdultSites,
                        onCheckedChange = { on -> save { it.copy(blockAdultSites = on) } },
                    )
                    settings.blockedWebsites.sorted().forEach { domain ->
                        SettingRow(
                            title = domain,
                            icon = Icons.Default.Language,
                            trailing = {
                                IconButton(onClick = { save { it.copy(blockedWebsites = it.blockedWebsites - domain) } }) {
                                    Icon(Icons.Default.Delete, "Entfernen")
                                }
                            },
                        )
                    }
                    SettingRow(
                        title = "Website hinzufügen",
                        icon = Icons.Default.Add,
                        onClick = { adding = true },
                        trailing = null,
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (adding) {
        TextInputDialog(
            title = "Website sperren",
            label = "z. B. youtube.com",
            onDismiss = { adding = false },
            validate = { Browsers.normalizeDomain(it) != null },
            onConfirm = { input ->
                adding = false
                Browsers.normalizeDomain(input)?.let { d -> save { it.copy(blockedWebsites = it.blockedWebsites + d) } }
            },
        )
    }
    if (editAllowance) {
        DurationDialog(
            title = "Kontingent pro Tag",
            message = "Wie lange dürfen Kurzvideos insgesamt pro Tag geschaut werden?",
            initialMs = settings.shortsAllowanceMin * 60_000L,
            maxHours = 4,
            presetsMin = listOf(5, 10, 15, 30),
            noneLabel = "Kein Kontingent (sofort sperren)",
            onDismiss = { editAllowance = false },
            onConfirm = { ms -> editAllowance = false; save { it.copy(shortsAllowanceMin = (ms / 60_000).toInt()) } },
        )
    }
}
