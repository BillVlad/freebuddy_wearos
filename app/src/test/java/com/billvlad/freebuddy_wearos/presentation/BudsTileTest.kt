package com.billvlad.freebuddy_wearos.presentation

import androidx.wear.protolayout.ActionBuilders.LoadAction
import androidx.wear.protolayout.DimensionBuilders.DpProp
import androidx.wear.protolayout.LayoutElementBuilders as Layout
import androidx.wear.protolayout.ProtoLayoutScope
import kotlin.math.hypot
import org.junit.Assert.assertTrue
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BudsTileTest {
    @Test
    fun threeClickablePillsFitRoundDisplays() {
        for (diameter in listOf(160, 180, 192, 200, 220, 240)) {
            val layout = BudsTileLayout(ProtoLayoutScope()) { it.toString() }
            val root = layout.build(diameter, fontScale = 1f)
            val rows = (root.contents.single() as Layout.Column).contents
            val pills = rows.filterIsInstance<Layout.Box>()
            assertEquals(TileMode.entries.map { it.clickId }, pills.map { it.modifiers?.clickable?.id })
            val gap = (rows.filterIsInstance<Layout.Spacer>().first().height as DpProp).value
            val heights = pills.map { (it.height as DpProp).value }
            var y = -(heights.sum() / 2 + gap)
            for ((i, pill) in pills.withIndex()) {
                assertTrue(pill.modifiers?.clickable?.onClick is LoadAction)
                val width = (pill.width as DpProp).value
                val radius = heights[i] / 2
                val outerEdge = hypot(width / 2 - radius, y + radius) + radius
                assertTrue("Pill $i clipped at $diameter dp", outerEdge <= diameter / 2f)
                y += heights[i] + gap
            }
        }
    }

    @Test
    fun compactTileHasThreeDirectActionsInOneRow() {
        val root = BudsTileLayout(ProtoLayoutScope()) { it.toString() }.compact(168, 64)
        val row = root.contents.single() as Layout.Row
        val buttons = row.contents.filterIsInstance<Layout.Box>()
        assertEquals(TileMode.entries.map { it.clickId }, buttons.map { it.modifiers?.clickable?.id })
        assertTrue(buttons.all { it.modifiers?.clickable?.onClick is LoadAction })
        assertTrue(buttons.all { it.contents.single() is Layout.Image })
    }

    @Test
    fun eachButtonSendsTheExpectedFreeBudsPacket() {
        val packets = mapOf(
            TileMode.ANC to byteArrayOf(0x5A, 0, 6, 0, 0x2B, 4, 1, 1, 1, 0x78, 0),
            TileMode.AWARE to byteArrayOf(0x5A, 0, 6, 0, 0x2B, 4, 1, 1, 2, 0x48, 0x63),
            TileMode.OFF to byteArrayOf(0x5A, 0, 6, 0, 0x2B, 4, 1, 1, 0, 0x68, 0x21)
        )
        for ((mode, packet) in packets) {
            val clicked = requireNotNull(TileMode.fromClick(mode.clickId))
            assertEquals(mode, clicked)
            assertArrayEquals(packet, buildAncPackage(clicked.code))
        }
    }

    @Test
    fun cachedTileActionsStillWork() {
        assertEquals(TileMode.ANC, TileMode.fromClick("action_anc_1"))
        assertEquals(TileMode.AWARE, TileMode.fromClick("action_anc_2"))
        assertEquals(TileMode.OFF, TileMode.fromClick("action_anc_0"))
    }

    @Test
    fun openingOrRefreshingTheTileDoesNotSendACommand() {
        assertNull(TileMode.fromClick(""))
        assertNull(TileMode.fromClick("action_anc_3"))
    }
}
