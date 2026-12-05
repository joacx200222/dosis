package app.dosis.wear.tile

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.FontStyle
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.LayoutElementBuilders.Text
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import app.dosis.core.ui.DosisPalette
import app.dosis.wear.MainActivity
import app.dosis.wear.NextDoseInfo
import com.google.common.util.concurrent.ListenableFuture

/** Tile: the next planned dose, how many you took today, and a button to register one. */
class DosisTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val info = NextDoseInfo.now()
        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(NextDoseInfo.refreshIn(info).inWholeMilliseconds)
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout(info)))
            .build()
        return immediate(tile)
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> =
        immediate(ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION).build())

    private fun layout(info: NextDoseInfo): LayoutElementBuilders.LayoutElement {
        val column = Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(text("Próxima toma", 13f, DosisPalette.InkMuted))
            .addContent(space(4f))
        if (info.medicine != null) {
            column.addContent(text(info.time.orEmpty(), 34f, DosisPalette.Yellow, bold = true))
            column.addContent(text(info.medicine, 16f, 0xFFFFFFFF, bold = true, maxLines = 2))
        } else {
            column.addContent(text("Nada programado", 16f, 0xFFFFFFFF, bold = true, maxLines = 2))
        }
        column.addContent(space(4f))
        column.addContent(
            text(
                when (info.takenToday) {
                    0 -> "Hoy aún no registras nada"
                    1 -> "Hoy: 1 tomada"
                    else -> "Hoy: ${info.takenToday} tomadas"
                },
                12f, DosisPalette.InkMuted,
            ),
        )
        column.addContent(space(10f))
        column.addContent(registerButton())

        return Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(ModifiersBuilders.Background.Builder().setColor(argb(DosisPalette.WatchBackground.toInt())).build())
                    .build(),
            )
            .addContent(column.build())
            .build()
    }

    private fun registerButton(): LayoutElementBuilders.LayoutElement {
        val open = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(MainActivity::class.java.name)
                    .build(),
            )
            .build()
        return Box.Builder()
            .setWidth(wrap())
            .setHeight(wrap())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(ModifiersBuilders.Clickable.Builder().setId("register").setOnClick(open).build())
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(DosisPalette.Pink.toInt()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(20f)).build())
                            .build(),
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(18f)).setEnd(dp(18f)).setTop(dp(8f)).setBottom(dp(8f))
                            .build(),
                    )
                    .setSemantics(ModifiersBuilders.Semantics.Builder().setContentDescription("Registrar toma").build())
                    .build(),
            )
            .addContent(text("Registrar", 14f, 0xFFFFFFFF, bold = true))
            .build()
    }

    private fun text(s: String, size: Float, color: Long, bold: Boolean = false, maxLines: Int = 1) =
        Text.Builder()
            .setText(s)
            .setMaxLines(maxLines)
            .setMultilineAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
            .setFontStyle(
                FontStyle.Builder()
                    .setSize(sp(size))
                    .setColor(argb(color.toInt()))
                    .setWeight(if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL)
                    .build(),
            )
            .build()

    private fun space(h: Float) = Spacer.Builder().setHeight(dp(h)).build()

    private fun <T> immediate(value: T): ListenableFuture<T> =
        CallbackToFutureAdapter.getFuture { completer -> completer.set(value); "dosis-tile" }

    private companion object {
        const val RESOURCES_VERSION = "1"
    }
}
