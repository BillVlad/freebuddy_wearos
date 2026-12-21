package com.billvlad.freebuddy_wearos.presentation

import androidx.wear.protolayout.ActionBuilders.LoadAction
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders as Layout
import androidx.wear.protolayout.ModifiersBuilders as Mod
import androidx.wear.protolayout.ProtoLayoutScope
import androidx.wear.protolayout.ResourceBuilders as Res
import androidx.wear.protolayout.TypeBuilders.FloatProp
import androidx.wear.protolayout.TypeBuilders.StringProp
import com.billvlad.freebuddy_wearos.R

internal enum class TileMode(
    val code: Byte,
    val label: Int,
    val description: Int,
    val icon: Int,
    val background: Int
) {
    ANC(1, R.string.tile_anc, R.string.tile_anc_description, R.drawable.ic_tile_anc, 0xFF16362F.toInt()),
    AWARE(2, R.string.tile_aware, R.string.tile_aware_description, R.drawable.ic_tile_aware, 0xFF192F4A.toInt()),
    OFF(0, R.string.tile_off, R.string.tile_off_description, R.drawable.ic_tile_off, 0xFF292C34.toInt());

    // Keep click IDs compatible with tiles cached before the update.
    val clickId = "action_anc_$code"

    companion object {
        fun fromClick(id: String) = entries.firstOrNull { it.clickId == id }
    }
}

internal class BudsTileLayout(
    private val resources: ProtoLayoutScope,
    private val getString: (Int) -> String
) {
    fun compact(width: Int, height: Int, active: TileMode? = null): Layout.Box {
        val scale = minOf(
            (width.takeIf { it > 0 } ?: 168) / 168f,
            (height.takeIf { it > 0 } ?: 64) / 64f,
            1.15f
        )
        val row = Layout.Row.Builder().setVerticalAlignment(Layout.VERTICAL_ALIGN_CENTER)
        for (mode in TileMode.entries) {
            if (mode != TileMode.ANC) {
                row.addContent(Layout.Spacer.Builder().setWidth(dp(4 * scale)).build())
            }
            row.addContent(
                Layout.Box.Builder()
                    .setWidth(dp(48 * scale))
                    .setHeight(dp(48 * scale))
                    .setModifiers(buttonModifiers(mode, 24 * scale, active))
                    .addContent(icon(mode, scale * when {
                        active == null -> 42
                        mode == active -> 38
                        else -> 32
                    }))
                    .build()
            )
        }
        return Layout.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                Mod.Modifiers.Builder().setBackground(
                    Mod.Background.Builder().setColor(argb(0xFF252A38.toInt()))
                        .setCorner(Mod.Corner.Builder().setRadius(dp(32 * scale)).build()).build()
                ).build()
            )
            .addContent(row.build())
            .build()
    }

    fun build(diameter: Int, fontScale: Float, active: TileMode? = null): Layout.Box {
        val scale = (diameter.takeIf { it > 0 } ?: 180).coerceAtMost(220) / 180f
        val column = Layout.Column.Builder()
            .setHorizontalAlignment(Layout.HORIZONTAL_ALIGN_CENTER)
        for (mode in TileMode.entries) {
            if (mode != TileMode.ANC) {
                column.addContent(Layout.Spacer.Builder().setHeight(dp(5 * scale)).build())
            }
            column.addContent(pill(mode, scale, fontScale, active))
        }
        return Layout.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setVerticalAlignment(Layout.VERTICAL_ALIGN_CENTER)
            .setHorizontalAlignment(Layout.HORIZONTAL_ALIGN_CENTER)
            .addContent(column.build())
            .build()
    }

    @androidx.annotation.OptIn(androidx.wear.protolayout.expression.ProtoLayoutExperimental::class)
    private fun pill(
        mode: TileMode,
        scale: Float,
        fontScale: Float,
        active: TileMode?
    ): Layout.Box {
        // The middle row has the full chord of the round screen available.
        val middle = mode == TileMode.AWARE
        val width = (if (middle) 164 else 128) * scale
        val height = (if (middle) 48 else 44) * scale
        val maxScale = if (middle) 1.1f else 1.35f
        val textSize = 14 * scale / (fontScale / maxScale).coerceAtLeast(1f)
        val text = Layout.Text.Builder()
            .setText(getString(mode.label))
            .setMaxLines(1)
            .setFontStyle(
                Layout.FontStyle.Builder()
                    .setSize(sp(textSize))
                    .setWeight(Layout.FONT_WEIGHT_MEDIUM)
                    .setColor(argb(0xFFFFFFFF.toInt()))
                    .build()
            )
            .build()
        val row = Layout.Row.Builder()
            .setVerticalAlignment(Layout.VERTICAL_ALIGN_CENTER)
            .addContent(icon(mode, 28 * scale))
            .addContent(Layout.Spacer.Builder().setWidth(dp(8 * scale)).build())
            .addContent(text)
            .build()
        return Layout.Box.Builder()
            .setWidth(dp(width))
            .setHeight(dp(height))
            .setModifiers(buttonModifiers(mode, height / 2, active))
            .addContent(row)
            .build()
    }

    private fun buttonModifiers(mode: TileMode, radius: Float, active: TileMode?): Mod.Modifiers {
        val clickable = Mod.Clickable.Builder()
            .setId(mode.clickId)
            .setOnClick(LoadAction.Builder().build())
            .build()
        val background = Mod.Background.Builder()
            .setColor(argb(mode.background))
            .setCorner(Mod.Corner.Builder().setRadius(dp(radius)).build())
            .build()
        val semantics = Mod.Semantics.Builder()
            .setRole(Mod.SEMANTICS_ROLE_BUTTON)
            .setContentDescription(getString(mode.description))
        val modifiers = Mod.Modifiers.Builder()
            .setBackground(background)
            .setClickable(clickable)
        if (mode == active) {
            semantics.setStateDescription(StringProp.Builder(getString(R.string.tile_active)).build())
            modifiers.setBorder(
                Mod.Border.Builder()
                    .setWidth(dp(radius / 10f))
                    .setColor(argb(0xFFFFFFFF.toInt()))
                    .build()
            )
        } else if (active != null) {
            modifiers.setOpacity(FloatProp.Builder(0.65f).build())
        }
        return modifiers.setSemantics(semantics.build()).build()
    }

    private fun icon(mode: TileMode, size: Float): Layout.Image {
        val drawable = Res.AndroidImageResourceByResId.Builder().setResourceId(mode.icon).build()
        return Layout.Image.Builder(resources)
            .setImageResource(Res.ImageResource.Builder().setAndroidResourceByResId(drawable).build())
            .setWidth(dp(size))
            .setHeight(dp(size))
            .build()
    }
}
