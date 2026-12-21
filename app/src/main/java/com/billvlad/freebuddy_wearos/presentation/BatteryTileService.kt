package com.billvlad.freebuddy_wearos.presentation

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.wear.protolayout.LayoutElementBuilders.Layout
import androidx.wear.protolayout.TimelineBuilders.TimeInterval
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.protolayout.TimelineBuilders.TimelineEntry
import androidx.wear.tiles.EventBuilders.TileInteractionEvent
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.billvlad.freebuddy_wearos.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.DataInputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

private const val REFRESH_AFTER_MS = 60_000L
private const val EXPIRE_AFTER_MS = 10 * 60_000L

internal class Reading(val levels: BatteryLevels, val time: Long = System.currentTimeMillis())

// The activity owns its socket and is the only reader of that stream.
internal object BatteryReadings {
    private val active = AtomicReference<BluetoothSocket?>()
    private val latest = MutableStateFlow<Reading?>(null)
    var lastAttempt = 0L

    fun attach(socket: BluetoothSocket) = active.set(socket)
    fun detach(socket: BluetoothSocket) = active.compareAndSet(socket, null)

    fun publish(context: Context, levels: BatteryLevels) {
        val old = latest.value
        val reading = Reading(levels)
        latest.value = reading
        if (old == null || old.levels != levels || reading.time - old.time >= REFRESH_AFTER_MS) {
            TileService.getUpdater(context).requestUpdate(BatteryTileService::class.java)
        }
    }

    fun cached(now: Long) = latest.value?.takeIf { now - it.time in 0 until REFRESH_AFTER_MS }

    suspend fun queryActive(): Reading? {
        val socket = active.get()?.takeIf { it.isConnected } ?: return null
        val before = latest.value
        socket.outputStream.write(buildQueryPackage(0x01, 0x08))
        socket.outputStream.flush()
        return withTimeoutOrNull(4_000) {
            latest.first { it != null && it !== before }
        } ?: throw IOException("No battery response on active connection")
    }

    fun remember(levels: BatteryLevels) = Reading(levels).also { latest.value = it }
}

class BatteryTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pending: Deferred<Reading>? = null

    override fun onTileRequest(requestParams: TileRequest): ListenableFuture<Tile> {
        val manual = requestParams.currentState.lastClickableId == BatteryTileLayout.REFRESH
        val now = System.currentTimeMillis()
        if (!manual) {
            BatteryReadings.cached(now)?.let { return Futures.immediateFuture(render(requestParams, it)) }
        }
        // Each tile request needs its own resource scope, but can share a Bluetooth read.
        val query = pending ?: scope.async(Dispatchers.IO) { readBattery() }.also {
            BatteryReadings.lastAttempt = now
            pending = it
        }
        val result = SettableFuture.create<Tile>()
        scope.launch {
            try {
                result.set(render(requestParams, query.await()))
            } catch (e: CancellationException) {
                result.cancel(false)
            } catch (e: Exception) {
                val message = when (e) {
                    is SecurityException -> R.string.tile_permission
                    is Unavailable -> e.messageId
                    else -> R.string.battery_tile_failed
                }
                Log.d("FreeBuddyBattery", "Battery refresh unavailable", e)
                if (manual) Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                result.set(render(requestParams, null))
            } finally {
                if (pending === query) pending = null
            }
        }
        return result
    }

    override fun onRecentInteractionEventsAsync(events: List<TileInteractionEvent>): ListenableFuture<Void> {
        val now = System.currentTimeMillis()
        val event = events.lastOrNull()
        if (event?.eventType == TileInteractionEvent.ENTER &&
            now - event.timestamp.toEpochMilli() in 0..10_000L &&
            now - BatteryReadings.lastAttempt >= REFRESH_AFTER_MS &&
            BatteryReadings.cached(now) == null
        ) {
            getUpdater(this).requestUpdate(BatteryTileService::class.java)
        }
        return super.onRecentInteractionEventsAsync(events)
    }

    private fun render(request: TileRequest, reading: Reading?): Tile {
        val device = request.deviceConfiguration
        val layout = BatteryTileLayout(request.scope, device.screenWidthDp, device.screenHeightDp, device.fontScale)
        fun card(levels: BatteryLevels): Layout {
            val unknown = getString(R.string.battery_tile_unknown)
            val description = getString(
                R.string.battery_tile_accessibility,
                levels.left?.let { "$it%" } ?: unknown,
                levels.right?.let { "$it%" } ?: unknown,
                levels.case?.let { "$it%" } ?: unknown
            )
            return Layout.fromLayoutElement(layout.build(levels, description))
        }

        // Expire old readings even if the host keeps a cached tile for a long time.
        val timeline = Timeline.Builder()
        if (reading != null) {
            val valid = TimeInterval.Builder()
                .setStartMillis(reading.time)
                .setEndMillis(reading.time + EXPIRE_AFTER_MS)
                .build()
            timeline.addTimelineEntry(TimelineEntry.Builder().setValidity(valid).setLayout(card(reading.levels)).build())
        }
        timeline.addTimelineEntry(TimelineEntry.Builder().setLayout(card(BatteryLevels(null, null, null))).build())
        return Tile.Builder().setResourcesVersion("1").setTileTimeline(timeline.build()).build()
    }

    private suspend fun readBattery(): Reading {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) throw Unavailable(R.string.tile_permission)
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter?.isEnabled != true) throw Unavailable(R.string.tile_enable_bluetooth)
        BatteryReadings.queryActive()?.let { return it }
        val buds = adapter.bondedDevices.firstOrNull {
            it.name?.contains("FreeBuds 5i", ignoreCase = true) == true
        } ?: throw Unavailable(R.string.tile_pair)

        return buds.createRfcommSocketToServiceRecord(SPP_UUID).use { socket ->
            coroutineScope {
                // A coroutine timeout alone cannot interrupt blocking RFCOMM connect/read.
                val timeout = launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        delay(5_500)
                    } finally {
                        socket.close()
                    }
                }
                try {
                    socket.connect()
                    socket.outputStream.write(buildQueryPackage(0x01, 0x08))
                    socket.outputStream.flush()
                    val input = DataInputStream(socket.inputStream.buffered())
                    var response: BatteryLevels?
                    do {
                        response = parseBattery(input.readBudsPayload())
                    } while (response == null)
                    BatteryReadings.remember(response)
                } finally {
                    timeout.cancel()
                }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private class Unavailable(val messageId: Int) : IOException()
    private companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
    }
}
