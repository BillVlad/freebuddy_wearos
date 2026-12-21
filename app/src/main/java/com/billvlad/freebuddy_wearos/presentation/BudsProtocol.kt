package com.billvlad.freebuddy_wearos.presentation

import java.io.DataInputStream

internal data class BatteryLevels(val left: Int?, val right: Int?, val case: Int?)

internal fun buildAncQuery() = buildQueryPackage(0x2B, 0x2A)

// 2B 04 is a write acknowledgement. Only 2B 2A reports the current mode.
internal fun parseAncMode(payload: ByteArray): Byte? {
    if (payload.size < 3 || payload[1].toInt() != 0x2B || payload[2].toInt() != 0x2A) return null
    var i = 3
    while (i + 1 < payload.size) {
        val type = payload[i].toInt()
        val length = payload[i + 1].toInt() and 0xFF
        i += 2
        if (i + length > payload.size) return null
        if (type == 1 && length > 0) {
            val mode = payload[if (length == 1) i else i + 1]
            return mode.takeIf { it.toInt() in 0..2 }
        }
        i += length
    }
    return null
}

// Both the main screen and a one-shot tile request receive interleaved status packets.
internal fun DataInputStream.readBudsPayload(): ByteArray {
    while (true) {
        if (readUnsignedByte() != 0x5A) continue
        val length = readUnsignedShort()
        if (length !in 3..128) continue
        val payload = ByteArray(length)
        readFully(payload)
        val crc = readUnsignedShort()
        val frame = byteArrayOf(0x5A, 0, length.toByte()) + payload
        if (calculateCRC16XModem(frame) == crc) return payload
    }
}

internal fun parseBattery(payload: ByteArray): BatteryLevels? {
    if (payload.size < 3 || payload[1].toInt() != 0x01) return null
    when (payload[2].toInt()) {
        0x08, 0x22, 0x27 -> Unit
        else -> return null
    }

    fun level(index: Int) = payload[index].toInt().takeIf { it in 0..100 }
    var i = 3
    while (i + 1 < payload.size) {
        val type = payload[i].toInt()
        val length = payload[i + 1].toInt() and 0xFF
        i += 2
        if (i + length > payload.size) return null
        if (type == 2 && length >= 2) {
            val case = if (length >= 3) level(i + 2) else null
            return BatteryLevels(level(i), level(i + 1), case)
        }
        i += length
    }
    return null
}

internal fun buildQueryPackage(serviceId: Byte, commandId: Byte): ByteArray {
    val dataLength = 3 // 1 байт нуля + 2 байта ID команды
    val payload = ByteArray(6)
    payload[0] = 0x5A
    payload[1] = 0x00
    payload[2] = dataLength.toByte()
    payload[3] = 0x00
    payload[4] = serviceId
    payload[5] = commandId

    val crc = calculateCRC16XModem(payload)
    val fullPackage = ByteArray(payload.size + 2)
    System.arraycopy(payload, 0, fullPackage, 0, payload.size)
    fullPackage[payload.size] = (crc ushr 8).toByte()
    fullPackage[payload.size + 1] = (crc and 0xFF).toByte()
    return fullPackage
}

internal fun buildAncPackage(mode: Byte): ByteArray {
    val serviceId: Byte = 0x2B
    val commandId: Byte = 0x04
    val parameters = byteArrayOf(0x01, 0x01, mode)
    val paramLength = parameters.size
    val dataLength = paramLength + 3

    val payload = ByteArray(6 + paramLength)
    payload[0] = 0x5A
    payload[1] = (dataLength ushr 8).toByte()
    payload[2] = (dataLength and 0xFF).toByte()
    payload[3] = 0x00
    payload[4] = serviceId
    payload[5] = commandId
    System.arraycopy(parameters, 0, payload, 6, paramLength)

    val crc = calculateCRC16XModem(payload)

    val fullPackage = ByteArray(payload.size + 2)
    System.arraycopy(payload, 0, fullPackage, 0, payload.size)
    fullPackage[payload.size] = (crc ushr 8).toByte()
    fullPackage[payload.size + 1] = (crc and 0xFF).toByte()

    return fullPackage
}

private fun calculateCRC16XModem(data: ByteArray): Int {
    var crc = 0x0000
    val polynomial = 0x1021
    for (b in data) {
        crc = crc xor (b.toInt() and 0xFF shl 8)
        for (i in 0 until 8) {
            crc = if (crc and 0x8000 != 0) {
                (crc shl 1) xor polynomial
            } else {
                crc shl 1
            }
        }
    }
    return crc and 0xFFFF
}
