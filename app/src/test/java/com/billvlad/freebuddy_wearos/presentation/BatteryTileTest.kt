package com.billvlad.freebuddy_wearos.presentation

import androidx.wear.protolayout.ActionBuilders.LoadAction
import androidx.wear.protolayout.DimensionBuilders.DpProp
import androidx.wear.protolayout.LayoutElementBuilders as Layout
import androidx.wear.protolayout.ProtoLayoutScope
import java.io.DataInputStream
import java.io.EOFException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryTileTest {
    @Test
    fun sendsBatteryQueryAndDecodesResponseWithoutCase() {
        assertArrayEquals(
            byteArrayOf(0x5A, 0, 3, 0, 1, 8, 0xDF.toByte(), 0x73),
            buildQueryPackage(1, 8)
        )
        val frame = byteArrayOf(0x5A, 0, 8, 0, 1, 8, 2, 3, 98, 66, -1, 0xD0.toByte(), 3)
        val input = DataInputStream(frame.inputStream())
        assertEquals(BatteryLevels(98, 66, null), parseBattery(input.readBudsPayload()))
    }

    @Test
    fun skipsNoiseAndCorruptedFramesAndIgnoresAnc() {
        val noise = byteArrayOf(1, 2, 0x5A, 0, -1)
        val anc = buildAncPackage(1)
        val valid = byteArrayOf(0x5A, 0, 8, 0, 1, 0x27, 2, 3, 0, 100, 47, 0xB2.toByte(), 0x3E)
        val corrupt = valid.copyOf().apply { this[8] = 76 }
        val input = DataInputStream((noise + anc + corrupt + valid).inputStream())
        assertNull(parseBattery(input.readBudsPayload()))
        assertEquals(BatteryLevels(0, 100, 47), parseBattery(input.readBudsPayload()))
    }

    @Test(expected = EOFException::class)
    fun truncatedFrameStopsWithoutPublishingPartialValues() {
        DataInputStream(byteArrayOf(0x5A, 0, 8, 0, 1, 8).inputStream()).readBudsPayload()
    }

    @Test
    fun notificationSkipsOtherFieldsAndRejectsOutOfRangeValues() {
        val notification = byteArrayOf(0, 1, 0x22, 1, 1, 75, 2, 3, 101, -1, 0)
        assertEquals(BatteryLevels(null, null, 0), parseBattery(notification))
        assertNull(parseBattery(notification.dropLast(1).toByteArray()))
        assertNull(parseBattery(byteArrayOf(0, 1, 8, 2, 1, 55)))
        assertNull(parseBattery(byteArrayOf(0, 1, 3, 2, 3, 45, 50, 70)))
    }

    @Test
    fun missingCaseDoesNotUseTheFollowingFieldAsItsCharge() {
        val payload = byteArrayOf(0, 1, 8, 2, 2, 55, 60, 3, 1, 80)
        assertEquals(BatteryLevels(55, 60, null), parseBattery(payload))
    }

    @Test
    fun threeReadingsFitCompactWidthsAndTapRefreshesOnlyBattery() {
        for (width in listOf(144, 168, 180, 211)) {
            val root = BatteryTileLayout(ProtoLayoutScope(), width, 64, 1.4f)
                .build(BatteryLevels(100, 0, null), "battery")
            val tap = requireNotNull(root.modifiers?.clickable)
            assertTrue(tap.onClick is LoadAction)
            assertEquals(BatteryTileLayout.REFRESH, tap.id)
            assertNull(TileMode.fromClick(tap.id))
            val row = root.contents.single() as Layout.Row
            val gauges = row.contents.filterIsInstance<Layout.Box>()
            assertEquals(3, gauges.size)
            val gaps = row.contents.filterIsInstance<Layout.Spacer>()
            val used = gauges.map { (it.width as DpProp).value }.sum() +
                gaps.map { (it.width as DpProp).value }.sum()
            assertTrue(used <= width)
            assertEquals(listOf("100", "0", "–"), gauges.map { gauge ->
                val center = gauge.contents.last() as Layout.Column
                val value = center.contents[1] as Layout.Box
                (value.contents.single() as Layout.Text).text?.value
            })
            assertEquals(listOf(2, 1, 1), gauges.map { (it.contents.first() as Layout.Box).contents.size })
        }
    }
}
