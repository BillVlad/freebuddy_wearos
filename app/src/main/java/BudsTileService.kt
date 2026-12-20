package com.billvlad.freebuddy_wearos.presentation

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.billvlad.freebuddy_wearos.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

class CompactBudsTileService : BudsTileService() {
    override val compact = true
}

open class BudsTileService : TileService() {
    protected open val compact = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sending = false

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<Tile> {
        val device = requestParams.deviceConfiguration
        val diameter = minOf(device.screenWidthDp, device.screenHeightDp)
        val builder = BudsTileLayout(requestParams.scope, ::getString)
        val layout = if (compact) {
            builder.compact(device.screenWidthDp, device.screenHeightDp)
        } else {
            builder.build(diameter, device.fontScale)
        }
        val tile = Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setTileTimeline(Timeline.fromLayoutElement(layout))
            .build()

        val mode = TileMode.fromClick(requestParams.currentState.lastClickableId)
        if (mode == null || sending) return Futures.immediateFuture(tile)

        // Keep the service bound while the Bluetooth command is in flight.
        val result = SettableFuture.create<Tile>()
        sending = true
        scope.launch {
            try {
                val message = withContext(Dispatchers.IO) { send(mode) }
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
            } finally {
                sending = false
                result.set(tile)
            }
        }
        return result
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun send(mode: TileMode): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return getString(R.string.tile_permission)

        try {
            val adapter = getSystemService(BluetoothManager::class.java)?.adapter
            if (adapter?.isEnabled != true) return getString(R.string.tile_enable_bluetooth)
            val buds = adapter.bondedDevices.firstOrNull {
                it.name?.contains("FreeBuds 5i", ignoreCase = true) == true
            } ?: return getString(R.string.tile_pair)

            buds.createRfcommSocketToServiceRecord(SPP_UUID).use { socket ->
                coroutineScope {
                    // connect() blocks. Closing the socket interrupts it before the tile deadline.
                    val timeout = launch {
                        delay(6_000)
                        socket.close()
                    }
                    try {
                        socket.connect()
                        socket.outputStream.write(buildAncPackage(mode.code))
                        socket.outputStream.flush()
                    } finally {
                        timeout.cancel()
                    }
                }
            }
            return getString(R.string.tile_sent, getString(mode.label))
        } catch (_: SecurityException) {
            return getString(R.string.tile_permission)
        } catch (e: IOException) {
            Log.w("BudsTileService", "Could not send ANC command", e)
            return getString(R.string.tile_failed)
        }
    }

    private companion object {
        const val RESOURCES_VERSION = "2"
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
    }
}
