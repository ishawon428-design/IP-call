package com.example.sip.protocol

import com.example.sip.model.SipCodec

data class SdpMediaInfo(
    val remoteIp: String,
    val remotePort: Int,
    val payloadTypes: List<Int>,
    val negotiatedCodec: SipCodec?,
    val isHold: Boolean
)

object SdpHelper {

    fun buildAudioOffer(
        localIp: String,
        rtpPort: Int,
        codecs: List<SipCodec>,
        hold: Boolean = false
    ): String {
        val sessionId = System.currentTimeMillis() / 1000
        // Prioritize codecs actually supported in RTP media pipeline while respecting user list
        val effectiveCodecs = codecs.filter { it.supportedInNativeEngine }.ifEmpty {
            listOf(SipCodec.PCMU, SipCodec.PCMA)
        }
        val ptList = (effectiveCodecs.map { it.payloadType } + 101).joinToString(" ")
        val direction = if (hold) "sendonly" else "sendrecv"

        return buildString {
            append("v=0\r\n")
            append("o=ipcall $sessionId $sessionId IN IP4 $localIp\r\n")
            append("s=IP CALL\r\n")
            append("c=IN IP4 $localIp\r\n")
            append("t=0 0\r\n")
            append("m=audio $rtpPort RTP/AVP $ptList\r\n")
            for (codec in effectiveCodecs) {
                append("a=rtpmap:${codec.payloadType} ${codec.sdpName}/${codec.clockRate}\r\n")
            }
            append("a=rtpmap:101 telephone-event/8000\r\n")
            append("a=fmtp:101 0-16\r\n")
            append("a=ptime:20\r\n")
            append("a=$direction\r\n")
        }
    }

    fun parseRemoteSdp(sdp: String): SdpMediaInfo? {
        if (sdp.isBlank()) return null
        var ip: String? = null
        var port: Int? = null
        val payloadTypes = mutableListOf<Int>()
        var isHold = false

        for (rawLine in sdp.split(Regex("\r?\n"))) {
            val line = rawLine.trim()
            when {
                line.startsWith("c=IN IP4 ") -> {
                    val parsedIp = line.removePrefix("c=IN IP4 ").trim().substringBefore('/')
                    if (parsedIp == "0.0.0.0") isHold = true
                    ip = parsedIp
                }
                line.startsWith("m=audio ") -> {
                    val tokens = line.split(Regex("\\s+"))
                    port = tokens.getOrNull(1)?.toIntOrNull()
                    tokens.drop(3).forEach { pt ->
                        pt.toIntOrNull()?.let { payloadTypes.add(it) }
                    }
                }
                line.equals("a=sendonly", true) || line.equals("a=inactive", true) -> {
                    isHold = true
                }
            }
        }

        if (ip == null || port == null || port <= 0) return null

        val negotiated = payloadTypes.firstNotNullOfOrNull { pt ->
            SipCodec.entries.firstOrNull { it.payloadType == pt && it.supportedInNativeEngine }
        } ?: payloadTypes.firstNotNullOfOrNull { pt ->
            SipCodec.entries.firstOrNull { it.payloadType == pt }
        }

        return SdpMediaInfo(
            remoteIp = ip,
            remotePort = port,
            payloadTypes = payloadTypes,
            negotiatedCodec = negotiated,
            isHold = isHold
        )
    }
}
