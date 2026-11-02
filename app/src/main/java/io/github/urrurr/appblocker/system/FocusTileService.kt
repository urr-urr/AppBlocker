package io.github.urrurr.appblocker.system

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import io.github.urrurr.appblocker.data.FocusType
import io.github.urrurr.appblocker.graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Quick settings tile that starts/stops a focus session with the last used settings. */
class FocusTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val g = graph
        scope.launch {
            val running = g.focus.openSession.value?.takeIf { it.isRunning(System.currentTimeMillis()) }
            if (running != null) {
                if (!g.focus.stop()) {
                    Toast.makeText(this@FocusTileService, "Die Fokus-Sitzung kann gerade nicht beendet werden", Toast.LENGTH_SHORT).show()
                }
            } else {
                val s = g.settings.value
                g.focus.start(FocusType.of(s.focusLastType), s.focusLastDurationMin, strict = false)
            }
            g.enforcer.reevaluate()
            updateTile()
        }
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val running = graph.focus.openSession.value?.isRunning(System.currentTimeMillis()) == true
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Fokus"
        tile.subtitle = if (running) "Läuft" else "${graph.settings.value.focusLastDurationMin} Min."
        tile.updateTile()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
