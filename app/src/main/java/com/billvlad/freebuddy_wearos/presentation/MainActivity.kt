package com.billvlad.freebuddy_wearos.presentation

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.IOException

class MainActivity : ComponentActivity() {
    private var bluetoothSocket: BluetoothSocket? = null
    private var connection by mutableStateOf(ConnectionState.CONNECTING)
    private var levels by mutableStateOf(BatteryLevels(null, null, null))
    private var activeMode by mutableStateOf<TileMode?>(null)

    private val requestPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) connectToBuds() else connection = ConnectionState.PERMISSION
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WearAppUI(connection, levels, activeMode, ::checkPermissionsAndInit, ::sendAncCommand)
        }
        checkPermissionsAndInit()
    }

    private fun checkPermissionsAndInit() {
        connection = ConnectionState.CONNECTING
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            connectToBuds()
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectToBuds() {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter?.isEnabled != true) {
            connection = ConnectionState.BLUETOOTH_OFF
            return
        }
        val device = adapter.bondedDevices.firstOrNull {
            it.name?.contains("FreeBuds 5i", ignoreCase = true) == true
        }
        if (device == null) {
            connection = ConnectionState.UNPAIRED
            return
        }

        lifecycleScope.launch {
            val socket = try {
                device.createRfcommSocketToServiceRecord(BudsConnection.sppUuid)
            } catch (e: IOException) {
                connection = ConnectionState.FAILED
                return@launch
            }
            // Own the socket before connect() so closing the screen interrupts a pending connection.
            bluetoothSocket = socket
            try {
                withContext(Dispatchers.IO) {
                    socket.connect()
                    socket.writePacket(buildAncQuery())
                    socket.writePacket(buildQueryPackage(0x01, 0x08))
                }
                BudsConnection.attach(socket)
                connection = ConnectionState.CONNECTED
                withContext(Dispatchers.IO) {
                    val input = DataInputStream(socket.inputStream.buffered())
                    while (socket.isConnected) {
                        parseIncomingPacket(input.readBudsPayload())
                    }
                }
            } catch (e: IOException) {
                Log.d("Bluetooth", "Соединение FreeBuds закрыто", e)
            } finally {
                BudsConnection.detach(socket)
                closeSocket(socket)
                bluetoothSocket = null
                levels = BatteryLevels(null, null, null)
                activeMode = null
                connection = if (connection == ConnectionState.CONNECTING) {
                    ConnectionState.FAILED
                } else {
                    ConnectionState.DISCONNECTED
                }
            }
        }
    }

    private suspend fun parseIncomingPacket(payload: ByteArray) {
        val battery = parseBattery(payload)
        val mode = parseAncMode(payload)
        if (battery == null && mode == null) return
        withContext(Dispatchers.Main) {
            if (battery != null) {
                levels = battery
                BatteryReadings.publish(applicationContext, battery)
            }
            if (mode != null) {
                activeMode = TileMode.entries.firstOrNull { it.code == mode }
                AncReadings.publish(applicationContext, mode)
            }
        }
    }

    private fun sendAncCommand(mode: TileMode) {
        val socket = bluetoothSocket ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                socket.writePacket(buildAncPackage(mode.code))
                delay(150)
                socket.writePacket(buildAncQuery())
            } catch (e: IOException) {
                // Unblock the reader so there is only one path back to the retry screen.
                closeSocket(socket)
            }
        }
    }

    private fun closeSocket(socket: BluetoothSocket) {
        try {
            socket.close()
        } catch (e: IOException) {
            Log.d("Bluetooth", "Не удалось закрыть соединение", e)
        }
    }

    override fun onDestroy() {
        bluetoothSocket?.let(::closeSocket)
        super.onDestroy()
    }
}
