package com.billvlad.freebuddy_wearos.presentation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.MaterialTheme
import com.billvlad.freebuddy_wearos.R

internal enum class ConnectionState(val message: Int) {
    CONNECTING(R.string.buds_connecting),
    CONNECTED(R.string.buds_connected),
    DISCONNECTED(R.string.buds_disconnected),
    FAILED(R.string.buds_failed),
    PERMISSION(R.string.buds_permission),
    BLUETOOTH_OFF(R.string.tile_enable_bluetooth),
    UNPAIRED(R.string.buds_pair)
}

private val Mint = Color(0xFF73F0BC)
private val Blue = Color(0xFF91C7FF)
private val Silver = Color(0xFFD6DCEF)

@Composable
internal fun WearAppUI(
    connection: ConnectionState,
    levels: BatteryLevels,
    active: TileMode?,
    onRetry: () -> Unit,
    onMode: (TileMode) -> Unit
) {
    MaterialTheme {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
            // Centre both layouts in the inscribed watch face, including on rectangular displays.
            val unit = minOf(maxWidth, maxHeight) / 212f
            if (connection == ConnectionState.CONNECTED) {
                Dashboard(unit, levels, active, onMode)
            } else {
                ConnectionPanel(unit, connection, onRetry)
            }
        }
    }
}

@Composable
private fun Dashboard(u: Dp, levels: BatteryLevels, active: TileMode?, onMode: (TileMode) -> Unit) {
    val connected = stringResource(R.string.buds_connected)
    Row(
        Modifier.offset(y = u * -77).clearAndSetSemantics { contentDescription = connected },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.size(u * 6).background(Mint, CircleShape))
        Spacer(Modifier.width(u * 6))
        Label(stringResource(R.string.buds_model), u * 17, Modifier.sizeIn(maxWidth = u * 112, maxHeight = u * 25))
    }

    Row(
        Modifier.offset(y = u * -30).size(u * 180, u * 62).background(Color(0xFF303446), CircleShape),
        horizontalArrangement = Arrangement.spacedBy(u * 4, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Gauge(u, levels.left, R.string.buds_battery_left, "L")
        Gauge(u, levels.right, R.string.buds_battery_right, "R")
        Gauge(u, levels.case, R.string.buds_battery_case, null)
    }

    Row(
        Modifier.offset(y = u * 35).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(u * 6)
    ) {
        for (mode in TileMode.entries) {
            ModeButton(u, mode, mode == active) { onMode(mode) }
        }
    }

    val (caption, accent) = when (active) {
        TileMode.ANC -> R.string.buds_anc to Mint
        TileMode.AWARE -> R.string.tile_aware to Blue
        TileMode.OFF -> R.string.buds_off to Silver
        null -> R.string.buds_select to Silver
    }
    Label(stringResource(caption), u * 15, Modifier.offset(y = u * 75).size(u * 136, u * 21), accent)
}

@Composable
private fun Gauge(u: Dp, level: Int?, description: Int, marker: String?) {
    val tint = Color(batteryTint(level))
    val value = level?.let { "$it%" } ?: stringResource(R.string.battery_tile_unknown)
    val spoken = stringResource(description, value)
    val sweep by animateFloatAsState((level ?: 0) * 2.9f, tween(320), label = "battery")
    Box(
        Modifier.size(u * 52).background(Color(0xFF191A1E), CircleShape)
            .clearAndSetSemantics { contentDescription = spoken },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(u * 48)) {
            val width = (u * 3.75f).toPx()
            val style = Stroke(width, cap = StrokeCap.Round)
            val inset = Offset(width / 2, width / 2)
            val bounds = Size(size.width - width, size.height - width)
            drawArc(Color(0xFF393B41), 125f, 290f, false, inset, bounds, style = style)
            if (level != null && level > 0) {
                drawArc(tint, 125f, sweep, false, inset, bounds, style = style)
            }
        }
        Label(
            level?.toString() ?: "–", u * 18,
            Modifier.offset(y = u * -2).size(u * 37, u * 24),
            if (level == null) tint else Color.White, FontWeight.Bold
        )
        if (marker == null) {
            Image(
                painterResource(R.drawable.ic_battery_case), null,
                Modifier.offset(y = u * 15).size(u * 16, u * 12),
                colorFilter = ColorFilter.tint(tint)
            )
        } else {
            Label(marker, u * 11, Modifier.offset(y = u * 15).size(u * 16, u * 15), tint, FontWeight.Bold)
        }
    }
}

@Composable
private fun ModeButton(u: Dp, mode: TileMode, selected: Boolean, onSelect: () -> Unit) {
    val emphasis by animateFloatAsState(if (selected) 1f else 0f, tween(160), label = "mode")
    Box(
        Modifier.size(u * 50).clip(CircleShape)
            .background(Color(mode.background))
            .border(u * 2.4f, Color.White.copy(alpha = emphasis), CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painterResource(mode.icon), stringResource(mode.description),
            Modifier.size(u * (34 + emphasis * 6)).alpha(0.7f + emphasis * 0.3f)
        )
    }
}

@Composable
private fun ConnectionPanel(u: Dp, state: ConnectionState, onRetry: () -> Unit) {
    Image(
        painterResource(R.drawable.ic_freebuds), null,
        Modifier.offset(y = u * -54).size(u * 56, u * 44)
    )
    Label(stringResource(R.string.buds_model), u * 20, Modifier.offset(y = u * -13).size(u * 158, u * 28))
    Label(
        stringResource(state.message), u * 14, Modifier.offset(y = u * 19).size(u * 164, u * 38),
        Silver, FontWeight.Medium, lines = 2
    )
    if (state == ConnectionState.CONNECTING) {
        CircularProgressIndicator(modifier = Modifier.offset(y = u * 58).size(u * 24))
    } else {
        val action = if (state == ConnectionState.PERMISSION) R.string.buds_allow else R.string.buds_retry
        Box(
            Modifier.offset(y = u * 63).size(u * 120, u * 44)
                .clip(CircleShape).background(Mint).clickable(role = Role.Button, onClick = onRetry),
            contentAlignment = Alignment.Center
        ) {
            Label(stringResource(action), u * 16, Modifier.size(u * 106, u * 30), Color(0xFF10251D))
        }
    }
}

@Composable
private fun Label(
    text: String,
    size: Dp,
    modifier: Modifier,
    color: Color = Color.White,
    weight: FontWeight = FontWeight.SemiBold,
    lines: Int = 1
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        BasicText(
            text,
            style = TextStyle(color = color, fontWeight = weight, textAlign = TextAlign.Center),
            maxLines = lines,
            autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = size.value.sp, stepSize = 0.5.sp)
        )
    }
}
