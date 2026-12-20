package com.example.sip.protocol

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.security.SecureRandom

data class StunResult(
    val publicIp: String,
    val publicPort: Int,
    val rttMs: Long
)

/**
 * Genuine RFC 5389 STUN Binding Request client over UDP for NAT traversal diagnostics.
 */
object StunClient {
    private const val MAGIC_COOKIE = 0x2112A442
    private const val BINDING_REQUEST = 0x0001
    private const val BINDING_SUCCESS_RESPONSE = 0x0101
    private const val ATTR_MAPPED_ADDRESS = 0x0001
    private const val ATTR_XOR_MAPPED_ADDRESS = 0x0020

    suspend fun discoverMappedAddress(serverHostPort: String, timeoutMs: Int = 2500): StunResult? =
        withContext(Dispatchers.IO) {
            if (serverHostPort.isBlank()) return@withContext null
            val parts = serverHostPort.trim().removePrefix("stun:").split(':')
            val host = parts.getOrNull(0)?.trim().orEmpty()
            val port = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 3478
            if (host.isBlank()) return@withContext null

            runCatching {
                val txId = ByteArray(12).also { SecureRandom().nextBytes(it) }
                val req = ByteBuffer.allocate(20).apply {
                    putShort(BINDING_REQUEST.toShort())
                    putShort(0) // message length
                    putInt(MAGIC_COOKIE)
                    put(txId)
                }.array()

                val address = InetAddress.getByName(host)
                val start = System.currentTimeMillis()
                DatagramSocket().use { socket ->
                    socket.soTimeout = timeoutMs
                    socket.send(DatagramPacket(req, req.size, address, port))
                    val respBuf = ByteArray(512)
                    val respPacket = DatagramPacket(respBuf, respBuf.size)
                    socket.receive(respPacket)
                    val rtt = System.currentTimeMillis() - start

                    val bb = ByteBuffer.wrap(respBuf, 0, respPacket.length)
                    val msgType = bb.short.toInt() and 0xFFFF
                    if (msgType != BINDING_SUCCESS_RESPONSE) return@use null
                    val msgLen = bb.short.toInt() and 0xFFFF
                    val cookie = bb.int
                    if (cookie != MAGIC_COOKIE) return@use null
                    bb.position(20) // skip transaction ID

                    val end = (20 + msgLen).coerceAtMost(respPacket.length)
                    while (bb.position() + 4 <= end) {
                        val attrType = bb.short.toInt() and 0xFFFF
                        val attrLen = bb.short.toInt() and 0xFFFF
                        val nextPos = bb.position() + ((attrLen + 3) and 3.inv())
                        if (attrType == ATTR_XOR_MAPPED_ADDRESS && attrLen >= 8) {
                            bb.get() // reserved
                            val family = bb.get().toInt() and 0xFF
                            if (family == 0x01) {
                                val xPort = bb.short.toInt() and 0xFFFF
                                val pubPort = xPort xor (MAGIC_COOKIE ushr 16)
                                val xAddr = bb.int
                                val pubAddr = xAddr xor MAGIC_COOKIE
                                val ip = "${(pubAddr ushr 24) and 0xFF}.${(pubAddr ushr 16) and 0xFF}.${(pubAddr ushr 8) and 0xFF}.${pubAddr and 0xFF}"
                                return@use StunResult(ip, pubPort, rtt)
                            }
                        } else if (attrType == ATTR_MAPPED_ADDRESS && attrLen >= 8) {
                            bb.get() // reserved
                            val family = bb.get().toInt() and 0xFF
                            if (family == 0x01) {
                                val pubPort = bb.short.toInt() and 0xFFFF
                                val addr = bb.int
                                val ip = "${(addr ushr 24) and 0xFF}.${(addr ushr 16) and 0xFF}.${(addr ushr 8) and 0xFF}.${addr and 0xFF}"
                                return@use StunResult(ip, pubPort, rtt)
                            }
                        }
                        bb.position(nextPos.coerceAtMost(end))
                    }
                    null
                }
            }.getOrNull()
        }
}
