package com.purelift.wear.tile

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.Chip
import androidx.wear.protolayout.material.ChipColors
import androidx.wear.protolayout.material.CompactChip
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.purelift.wear.PureLiftWearApp
import com.purelift.wear.WearMainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.future

class PureLiftTileService : TileService() {

    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        scope.future {
            val app = application as PureLiftWearApp
            val active = app.localStore.getActiveSession()
            val routines = app.localStore.getRoutines().take(3)
            val deviceParams = requestParams.deviceConfiguration

            val column = LayoutElementBuilders.Column.Builder().setWidth(expand())
            if (active != null) {
                column.addContent(
                    Chip.Builder(this@PureLiftTileService, launchAction(null), deviceParams)
                        .setPrimaryLabelContent("Resume Workout")
                        .setSecondaryLabelContent(active.title)
                        .setChipColors(ChipColors(argb(0xFF2F81F7.toInt()), argb(0xFFFFFFFF.toInt())))
                        .build(),
                )
            } else if (routines.isEmpty()) {
                column.addContent(
                    Text.Builder(this@PureLiftTileService, "Sync routines from S25 Ultra")
                        .setTypography(Typography.TYPOGRAPHY_BODY2)
                        .setColor(argb(0xFF8B949E.toInt()))
                        .build(),
                )
            } else {
                routines.forEach { r ->
                    column.addContent(
                        Chip.Builder(this@PureLiftTileService, launchAction(r.id), deviceParams)
                            .setPrimaryLabelContent(r.name)
                            .setChipColors(ChipColors(argb(0xFF151B24.toInt()), argb(0xFFFFFFFF.toInt())))
                            .build(),
                    )
                    column.addContent(
                        LayoutElementBuilders.Spacer.Builder()
                            .setHeight(androidx.wear.protolayout.DimensionBuilders.dp(4f))
                            .build(),
                    )
                }
            }

            val layout = PrimaryLayout.Builder(deviceParams)
                .setPrimaryLabelTextContent(
                    Text.Builder(this@PureLiftTileService, "PureLift")
                        .setTypography(Typography.TYPOGRAPHY_CAPTION1)
                        .setColor(argb(0xFF2F81F7.toInt()))
                        .build(),
                )
                .setContent(column.build())
                .setPrimaryChipContent(
                    CompactChip.Builder(this@PureLiftTileService, "Quick", launchAction(null), deviceParams)
                        .setChipColors(ChipColors(argb(0xFF22C55E.toInt()), argb(0xFF000000.toInt())))
                        .build(),
                )
                .build()

            TileBuilders.Tile.Builder()
                .setResourcesVersion("1")
                .setTileTimeline(
                    TimelineBuilders.Timeline.Builder()
                        .addTimelineEntry(
                            TimelineBuilders.TimelineEntry.Builder()
                                .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(layout).build())
                                .build(),
                        )
                        .build(),
                )
                .build()
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())

    private fun launchAction(routineId: String?): ModifiersBuilders.Clickable {
        val builder = ActionBuilders.AndroidActivity.Builder()
            .setPackageName(packageName)
            .setClassName(WearMainActivity::class.java.name)
        if (routineId != null) {
            builder.addKeyToExtraMapping(
                WearMainActivity.EXTRA_START_ROUTINE_ID,
                ActionBuilders.AndroidStringExtra.Builder().setValue(routineId).build(),
            )
        }
        return ModifiersBuilders.Clickable.Builder()
            .setId(routineId ?: "quick_open")
            .setOnClick(ActionBuilders.LaunchAction.Builder().setAndroidActivity(builder.build()).build())
            .build()
    }
}
