package com.billvlad.freebuddy_wearos.presentation

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.billvlad.freebuddy_wearos.R
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import java.io.DataInputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

internal class Unavailable(val messageId: Int) : IOException()

internal object BudsConnection {
    val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
    private val active = AtomicReference<BluetoothSocket?>()
    private val tileLock = Mutex()

    fun attach(socket: BluetoothSocket) = active.set(socket)
    fun detach(socket: BluetoothSocket) = active.compareAndSet(socket, null)

    // The activity reads its own socket. Only create a reader for a tile-owned connection.
    suspend fun <T> useForTile(
        context: Context,
        block: suspend (BluetoothSocket, DataInputStream?) -> T
    ): T {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) throw Unavailable(R.string.tile_permission)

        // The battery and ANC cards often appear together. Bound the total wait below 10s.
        val owner = Any()
        try {
            withTimeoutOrNull(2_500) { tileLock.lock(owner) } ?: throw IOException("FreeBuds busy")
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            if (adapter?.isEnabled != true) throw Unavailable(R.string.tile_enable_bluetooth)
            active.get()?.takeIf { it.isConnected }?.let { return block(it, null) }

            val buds = adapter.bondedDevices.firstOrNull {
                it.name?.contains("FreeBuds 5i", ignoreCase = true) == true
            } ?: throw Unavailable(R.string.tile_pair)

            return buds.createRfcommSocketToServiceRecord(sppUuid).use { socket ->
                coroutineScope {
                    // Closing RFCOMM is what interrupts a blocking connect or read.
                    val timeout = launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            delay(5_500)
                        } finally {
                            socket.close()
                        }
                    }
                    try {
                        socket.connect()
                        block(socket, DataInputStream(socket.inputStream.buffered()))
                    } finally {
                        timeout.cancel()
                    }
                }
            }
        } finally {
            if (tileLock.holdsLock(owner)) tileLock.unlock(owner)
        }
    }
}

internal fun BluetoothSocket.writePacket(packet: ByteArray) {
    synchronized(this) {
        outputStream.write(packet)
        outputStream.flush()
    }
}
