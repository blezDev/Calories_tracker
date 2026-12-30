package com.blez.caloriestracker.feature.widgets.impl

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Quick Settings tile: +1 glass of water from the notification shade. */
class WaterTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() { scope.launch { render() } }

    override fun onClick() {
        scope.launch {
            runCatching { addGlass(applicationContext) }
            render()
        }
    }

    private suspend fun render() {
        val tile = qsTile ?: return
        val d = runCatching { deps(applicationContext).summary()(LocalDate.now()).first() }.getOrNull()
        tile.state = Tile.STATE_ACTIVE
        tile.label = "+1 glass"
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = d?.let { "%.1f / %.1f L".format(it.waterMl / 1000.0, it.targets.waterMl / 1000.0) } ?: "Water"
        }
        tile.updateTile()
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}

