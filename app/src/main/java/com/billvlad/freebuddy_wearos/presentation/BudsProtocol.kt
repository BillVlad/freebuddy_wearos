package com.billvlad.freebuddy_wearos.presentation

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
