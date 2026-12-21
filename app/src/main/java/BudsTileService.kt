package com.billvlad.freebuddy_wearos.presentation

import android.content.Context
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

private const val REUSE_MS = 5_000L
private const val EXPIRE_MS = 120_000L

internal class AncReading(val mode: TileMode, val time: Long = System.currentTimeMillis())

internal object AncReadings {
    private val latest = MutableStateFlow<AncReading?>(null)
    private var lastAttempt = 0L

    fun recent(now: Long) = latest.value?.takeIf { now - it.time in 0 until REUSE_MS }

    fun shouldRefresh(now: Long) = recent(now) == null && now - lastAttempt >= REUSE_MS

    // The main activity receives unsolicited reports, including switches on an earbud.
    fun publish(context: Context, code: Byte, source: Class<out TileService>? = null): AncReading {
        val reading = AncReading(TileMode.entries.first { it.code == code })
        val previous = latest.getAndUpdate { reading }
        if (previous?.mode != reading.mode || reading.time - previous.time >= EXPIRE_MS / 2) {
            val updater = TileService.getUpdater(context)
            for (tile in listOf(BudsTileService::class.java, CompactBudsTileService::class.java)) {
                if (tile != source) updater.requestUpdate(tile)
            }
        }
        return reading
    }

    suspend fun refresh(service: BudsTileService, requested: TileMode?): AncReading {
        lastAttempt = System.currentTimeMillis()
        return withContext(Dispatchers.IO) {
            BudsConnection.useForTile(service) { socket, input ->
                // The other ANC layout may have finished its query while we were waiting.
                if (requested == null) recent(System.currentTimeMillis())?.let { return@useForTile it }
                val before = latest.value
                if (requested != null) {
                    socket.writePacket(buildAncPackage(requested.code))
                    delay(150)
                }
                socket.writePacket(buildAncQuery())
                if (input == null) {
                    // MainActivity reads the stream and publishes the reply.
                    withTimeoutOrNull(4_000) {
                        latest.first { it != null && it !== before }
                    } ?: throw IOException("No ANC status from FreeBuds")
                } else {
                    var mode: Byte?
                    do {
                        mode = parseAncMode(input.readBudsPayload())
                    } while (mode == null)
                    publish(service, mode, service.javaClass)
                }
            }
        }
    }
}

class CompactBudsTileService : BudsTileService() {
    override val compact = true
}

open class BudsTileService : TileService() {
    protected open val compact = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onTileRequest(requestParams: TileRequest): ListenableFuture<Tile> {
        val requested = TileMode.fromClick(requestParams.currentState.lastClickableId)
        if (requested == null) {
            AncReadings.recent(System.currentTimeMillis())?.let {
                return Futures.immediateFuture(render(requestParams, it))
            }
        }

        val result = SettableFuture.create<Tile>()
        scope.launch {
            try {
                val reading = AncReadings.refresh(this@BudsTileService, requested)
                result.set(render(requestParams, reading))
                if (requested != null) {
                    showMessage(getString(R.string.tile_sent, getString(reading.mode.label)))
                }
            } catch (e: CancellationException) {
                result.cancel(false)
            } catch (e: Exception) {
                Log.d("BudsTileService", "Could not read ANC status", e)
                result.set(render(requestParams, null))
                if (requested != null) {
                    val message = when (e) {
                        is SecurityException -> R.string.tile_permission
                        is Unavailable -> e.messageId
                        else -> R.string.tile_no_confirmation
                    }
                    showMessage(getString(message))
                }
            }
        }
        return result
    }

    private fun showMessage(message: String) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
    }

    override fun onRecentInteractionEventsAsync(events: List<TileInteractionEvent>): ListenableFuture<Void> {
        val event = events.lastOrNull()
        val now = System.currentTimeMillis()
        if (event?.eventType == TileInteractionEvent.ENTER &&
            now - event.timestamp.toEpochMilli() in 0..10_000L && AncReadings.shouldRefresh(now)
        ) {
            getUpdater(this).requestUpdate(javaClass)
        }
        return super.onRecentInteractionEventsAsync(events)
    }

    private fun render(request: TileRequest, reading: AncReading?): Tile {
        val device = request.deviceConfiguration
        val builder = BudsTileLayout(request.scope, ::getString)
        fun layout(mode: TileMode?): Layout {
            val content = if (compact) {
                builder.compact(device.screenWidthDp, device.screenHeightDp, mode)
            } else {
                builder.build(minOf(device.screenWidthDp, device.screenHeightDp), device.fontScale, mode)
            }
            return Layout.fromLayoutElement(content)
        }

        // Do not leave an old selection highlighted indefinitely on a cached tile.
        val timeline = Timeline.Builder()
        if (reading != null) {
            val valid = TimeInterval.Builder()
                .setStartMillis(reading.time)
                .setEndMillis(reading.time + EXPIRE_MS)
                .build()
            timeline.addTimelineEntry(TimelineEntry.Builder().setValidity(valid).setLayout(layout(reading.mode)).build())
        }
        timeline.addTimelineEntry(TimelineEntry.Builder().setLayout(layout(null)).build())
        return Tile.Builder().setResourcesVersion("3").setTileTimeline(timeline.build()).build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
