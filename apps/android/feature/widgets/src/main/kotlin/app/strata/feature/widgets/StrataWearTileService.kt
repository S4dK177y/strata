package app.strata.feature.widgets

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.ChipColors
import androidx.wear.protolayout.material.Colors
import androidx.wear.protolayout.material.CompactChip
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import app.strata.core.model.AppLocale
import app.strata.design.tokens.StrataTokens
import com.google.common.util.concurrent.ListenableFuture
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Zero-GMS Wear OS Tile showing Safe-to-Spend, Net Worth / pending drafts,
 * Privacy Blur masking, and a Quick Add launch chip.
 */
class StrataWearTileService : TileService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        CallbackToFutureAdapter.getFuture { completer ->
            serviceScope.launch {
                runCatching {
                    val snapshot = WidgetSnapshotProvider.load(applicationContext)
                    val locale =
                        if (Locale.getDefault().language.startsWith("ru")) AppLocale.RU else AppLocale.EN
                    val copy =
                        WearTileCopy(
                            safeToSpendLabel = getString(R.string.widget_safe_to_spend),
                            netWorthPrefix = getString(R.string.widget_net_worth),
                            quickAddLabel = getString(R.string.wear_tile_quick_add),
                            signInLabel = getString(R.string.widget_sign_in),
                            draftsFormat = resources.getQuantityString(
                                R.plurals.widget_drafts_badge,
                                snapshot.draftsCount.coerceAtLeast(1),
                                snapshot.draftsCount
                            )
                        )
                    val model = WearTilePresentation.buildModel(snapshot, locale, copy)
                    buildTile(requestParams, model)
                }.onSuccess { completer.set(it) }
                    .onFailure { completer.setException(it) }
            }
            "strata_wear_tile_request"
        }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> = CallbackToFutureAdapter.getFuture { completer ->
        completer.set(
            ResourceBuilders.Resources.Builder()
                .setVersion(RESOURCES_VERSION)
                .build()
        )
        "strata_wear_tile_resources"
    }

    private fun buildTile(requestParams: RequestBuilders.TileRequest, model: WearTileModel): TileBuilders.Tile {
        val targetActivity =
            if (model.signedIn) {
                "app.strata.finance.QuickAddOverlayActivity"
            } else {
                "app.strata.finance.MainActivity"
            }
        val launchAction =
            ActionBuilders.LaunchAction.Builder()
                .setAndroidActivity(
                    ActionBuilders.AndroidActivity.Builder()
                        .setPackageName(packageName)
                        .setClassName(targetActivity)
                        .build()
                )
                .build()
        val clickable =
            ModifiersBuilders.Clickable.Builder()
                .setId(CHIP_ID)
                .setOnClick(launchAction)
                .build()

        val textPrimary = ColorBuilders.argb(StrataTokens.dark.textPrimary.toInt())
        val textSecondary = ColorBuilders.argb(StrataTokens.dark.textSecondary.toInt())
        val onAccent = ColorBuilders.argb(StrataTokens.dark.bgCanvas.toInt())
        val accent = ColorBuilders.argb(model.accentHexArgb)
        val wearColors =
            Colors(
                model.accentHexArgb,
                StrataTokens.dark.bgCanvas.toInt(),
                StrataTokens.dark.bgSurface.toInt(),
                StrataTokens.dark.textPrimary.toInt()
            )

        val chip =
            CompactChip.Builder(this, model.quickAddLabel, clickable, requestParams.deviceConfiguration)
                .setChipColors(ChipColors(accent, onAccent))
                .build()

        val primaryValue =
            Text.Builder(this, model.primaryValue)
                .setColor(accent)
                .setTypography(Typography.TYPOGRAPHY_DISPLAY3)
                .setMaxLines(1)
                .build()

        val label =
            Text.Builder(this, model.primaryLabel)
                .setColor(textSecondary)
                .setTypography(Typography.TYPOGRAPHY_CAPTION1)
                .setMaxLines(1)
                .build()

        val secondary =
            Text.Builder(this, model.secondaryLine)
                .setColor(textPrimary)
                .setTypography(Typography.TYPOGRAPHY_CAPTION2)
                .setMaxLines(1)
                .build()

        val layout =
            PrimaryLayout.Builder(requestParams.deviceConfiguration)
                .setResponsiveContentInsetEnabled(true)
                .setPrimaryLabelTextContent(label)
                .setContent(primaryValue)
                .setSecondaryLabelTextContent(secondary)
                .setPrimaryChipContent(chip)
                .build()

        val root =
            LayoutElementBuilders.Box.Builder()
                .setModifiers(
                    ModifiersBuilders.Modifiers.Builder()
                        .setBackground(
                            ModifiersBuilders.Background.Builder()
                                .setColor(ColorBuilders.argb(wearColors.surface))
                                .build()
                        )
                        .build()
                )
                .addContent(layout)
                .build()

        return TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(FRESHNESS_INTERVAL_MS)
            .setTileTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(
                                LayoutElementBuilders.Layout.Builder()
                                    .setRoot(root)
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .build()
    }

    private companion object {
        const val RESOURCES_VERSION = "1"
        const val CHIP_ID = "strata_wear_quick_add"
        const val FRESHNESS_INTERVAL_MS = 15L * 60L * 1000L
    }
}
