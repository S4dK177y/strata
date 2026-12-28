package app.strata.finance

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.strata.feature.widgets.StrataWidgetIntents

class QuickAddTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = getString(R.string.tile_quick_add_label)
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val intent =
            Intent(this, QuickAddOverlayActivity::class.java).apply {
                action = StrataWidgetIntents.ACTION_QUICK_ADD
                putExtra(StrataWidgetIntents.EXTRA_PRESET_TYPE, "expense")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent =
                PendingIntent.getActivity(
                    this,
                    REQUEST_CODE_TILE,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            startActivityAndCollapse(pendingIntent)
        } else {
            launchLegacy(intent)
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchLegacy(intent: Intent) {
        startActivityAndCollapse(intent)
    }

    private companion object {
        const val REQUEST_CODE_TILE = 4101
    }
}
