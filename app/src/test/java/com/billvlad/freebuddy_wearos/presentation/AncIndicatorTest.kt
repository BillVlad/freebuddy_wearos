package com.billvlad.freebuddy_wearos.presentation

import androidx.wear.protolayout.LayoutElementBuilders as Layout
import androidx.wear.protolayout.ProtoLayoutScope
import java.io.DataInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AncIndicatorTest {
    @Test
    fun readsStatusInsteadOfTreatingAWriteAsConfirmation() {
        assertArrayEquals(byteArrayOf(90, 0, 3, 0, 43, 42, 0x32, 0x7E), buildAncQuery())
        val status = byteArrayOf(90, 0, 7, 0, 43, 42, 1, 2, 1, 2, 6, 0x42)
        val input = DataInputStream((buildAncPackage(1) + status).inputStream())
        assertNull(parseAncMode(input.readBudsPayload()))
        assertEquals(2.toByte(), parseAncMode(input.readBudsPayload()))
    }

    @Test
    fun recognizesAllModesAndSkipsUnrelatedFields() {
        for (mode in TileMode.entries) {
            assertEquals(mode.code, parseAncMode(byteArrayOf(0, 43, 42, 1, 1, mode.code)))
            assertEquals(mode.code, parseAncMode(byteArrayOf(0, 43, 42, 3, 1, 22, 1, 2, 0, mode.code)))
        }
    }

    @Test
    fun ignoresBatteryMessagesAndMalformedOrUnknownStatus() {
        assertNull(parseAncMode(byteArrayOf(0, 1, 8, 1, 1, 0)))
        assertNull(parseAncMode(byteArrayOf(0, 43, 42, 1, 2, 1)))
        assertNull(parseAncMode(byteArrayOf(0, 43, 42, 1, 0)))
        assertNull(parseAncMode(byteArrayOf(0, 43, 42, 1, 2, 0, -1)))
        assertNull(parseAncMode(byteArrayOf(0, 43, 42, 1, 1, 3)))
    }

    @Test
    fun onlyTheConfirmedModeHasARingAndAnAccessibleState() {
        for (mode in TileMode.entries + null) {
            val builder = BudsTileLayout(ProtoLayoutScope()) { it.toString() }
            val compact = builder.compact(168, 64, mode).contents.single() as Layout.Row
            val full = builder.build(180, 1f, mode).contents.single() as Layout.Column
            for (items in listOf(compact.contents, full.contents)) {
                val buttons = items.filterIsInstance<Layout.Box>()
                assertEquals(3, buttons.size)
                for ((i, button) in buttons.withIndex()) {
                    val mod = requireNotNull(button.modifiers)
                    val selected = mode == TileMode.entries[i]
                    assertEquals(selected, mod.border != null)
                    assertEquals(selected, mod.semantics?.stateDescription != null)
                    assertEquals(mode != null && !selected, mod.opacity != null)
                    assertEquals(TileMode.entries[i].clickId, mod.clickable?.id)
                }
            }
        }
    }
}
