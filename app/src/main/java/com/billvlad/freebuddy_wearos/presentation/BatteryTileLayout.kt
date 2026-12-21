package com.billvlad.freebuddy_wearos.presentation

import androidx.wear.protolayout.ActionBuilders.LoadAction
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders as Layout
import androidx.wear.protolayout.ModifiersBuilders as Mod
import androidx.wear.protolayout.ProtoLayoutScope
import androidx.wear.protolayout.ResourceBuilders as Res
import com.billvlad.freebuddy_wearos.R

internal fun batteryTint(level: Int?): Int = when {
    level == null -> 0xFFA3A5AE
    level <= 15 -> 0xFFFF706F
    level <= 30 -> 0xFFFFCA54
    else -> 0xFF36E48D
}.toInt()

internal class BatteryTileLayout(
    private val resources: ProtoLayoutScope,
    width: Int,
    height: Int,
    fontScale: Float
) {
    private val scale = minOf(
        (width.takeIf { it > 0 } ?: 168) / 168f,
        (height.takeIf { it > 0 } ?: 64) / 64f,
        1.15f
    )
    private val textScale = scale / fontScale.coerceAtLeast(1f)
    private fun size(value: Int) = dp(value * scale)

    fun build(levels: BatteryLevels, description: String): Layout.Box {
        val buttons = Layout.Row.Builder()
            .setVerticalAlignment(Layout.VERTICAL_ALIGN_CENTER)
            .addContent(gauge(levels.left, "L"))
            .addContent(Layout.Spacer.Builder().setWidth(size(4)).build())
            .addContent(gauge(levels.right, "R"))
            .addContent(Layout.Spacer.Builder().setWidth(size(4)).build())
            .addContent(gauge(levels.case, null))
            .build()
        val refresh = Mod.Clickable.Builder()
            .setId(REFRESH)
            .setOnClick(LoadAction.Builder().build())
            .build()
        val semantics = Mod.Semantics.Builder()
            .setContentDescription(description)
            .setRole(Mod.SEMANTICS_ROLE_BUTTON)
            .build()
        return Layout.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                Mod.Modifiers.Builder()
                    .setBackground(background(0xFF303446.toInt(), 32))
                    .setClickable(refresh)
                    .setSemantics(semantics)
                    .build()
            )
            .addContent(buttons)
            .build()
    }

    private fun gauge(level: Int?, label: String?): Layout.Box {
        val tint = batteryTint(level)
        val ring = Layout.Box.Builder()
            .setWidth(size(44))
            .setHeight(size(44))
            .addContent(arc(100, 0xFF393B41.toInt()))
        if (level != null && level > 0) ring.addContent(arc(level, tint))

        val value = text(level?.toString() ?: "–", 16, 0xFFFFFFFF.toInt())
        val marker = if (label == null) caseIcon(tint) else text(label, 10, tint)
        val center = Layout.Column.Builder()
            .setHorizontalAlignment(Layout.HORIZONTAL_ALIGN_CENTER)
            .addContent(Layout.Spacer.Builder().setHeight(size(8)).build())
            .addContent(Layout.Box.Builder().setHeight(size(18)).addContent(value).build())
            .addContent(Layout.Box.Builder().setHeight(size(12)).addContent(marker).build())
            .build()
        return Layout.Box.Builder()
            .setWidth(size(48))
            .setHeight(size(48))
            .setModifiers(Mod.Modifiers.Builder().setBackground(background(0xFF191A1E.toInt(), 24)).build())
            .addContent(ring.build())
            .addContent(center)
            .build()
    }

    private fun arc(percentage: Int, color: Int) = Layout.Arc.Builder()
        .setAnchorType(Layout.ARC_ANCHOR_START)
        .setAnchorAngle(degrees(-145f))
        .addContent(
            Layout.ArcLine.Builder()
                .setLength(degrees(290f * percentage / 100))
                .setThickness(dp(3.5f * scale))
                .setColor(argb(color))
                .build()
        )
        .build()

    private fun text(label: String, fontSize: Int, color: Int) = Layout.Text.Builder()
        .setText(label)
        .setMaxLines(1)
        .setFontStyle(
            Layout.FontStyle.Builder()
                .setSize(sp(fontSize * textScale))
                .setWeight(Layout.FONT_WEIGHT_BOLD)
                .setColor(argb(color))
                .build()
        )
        .build()

    private fun caseIcon(tint: Int): Layout.Image {
        val drawable = Res.AndroidImageResourceByResId.Builder()
            .setResourceId(R.drawable.ic_battery_case).build()
        return Layout.Image.Builder(resources)
            .setImageResource(Res.ImageResource.Builder().setAndroidResourceByResId(drawable).build())
            .setColorFilter(Layout.ColorFilter.Builder().setTint(argb(tint)).build())
            .setWidth(size(15))
            .setHeight(size(11))
            .build()
    }

    private fun background(color: Int, radius: Int) = Mod.Background.Builder()
        .setColor(argb(color))
        .setCorner(Mod.Corner.Builder().setRadius(size(radius)).build())
        .build()

    companion object {
        const val REFRESH = "refresh_freebuds_battery"
    }
}
