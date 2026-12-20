package com.example.sip.protocol

/**
 * Genuine RFC 3261 SIP message parser and builder supporting requests, responses,
 * compact headers, multi-value headers, and Content-Length framing.
 */
data class SipMessage(
    val startLine: String,
    val headers: LinkedHashMap<String, MutableList<String>> = linkedMapOf(),
    val body: String = ""
) {
    val isResponse: Boolean get() = startLine.startsWith("SIP/2.0 ")

    val statusCode: Int?
        get() = if (isResponse) startLine.split(' ', limit = 3).getOrNull(1)?.toIntOrNull() else null

    val reasonPhrase: String?
        get() = if (isResponse) startLine.split(' ', limit = 3).getOrNull(2)?.trim() else null

    val method: String?
        get() = if (!isResponse) startLine.split(' ', limit = 3).getOrNull(0) else null

    val requestUri: String?
        get() = if (!isResponse) startLine.split(' ', limit = 3).getOrNull(1) else null

    fun header(name: String): String? {
        val canonical = canonicalName(name)
        return headers.entries.firstOrNull { canonicalName(it.key).equals(canonical, true) }
            ?.value?.firstOrNull()
    }

    fun headersNamed(name: String): List<String> {
        val canonical = canonicalName(name)
        return headers.entries.firstOrNull { canonicalName(it.key).equals(canonical, true) }
            ?.value?.toList().orEmpty()
    }

    fun setHeader(name: String, value: String) {
        headers[name] = mutableListOf(value)
    }

    fun addHeader(name: String, value: String) {
        headers.getOrPut(name) { mutableListOf() }.add(value)
    }

    fun cseqMethod(): String? = header("CSeq")?.trim()?.split(Regex("\\s+"))?.getOrNull(1)

    fun cseqNumber(): Int? = header("CSeq")?.trim()?.split(Regex("\\s+"))?.getOrNull(0)?.toIntOrNull()

    fun callId(): String? = header("Call-ID")?.trim()

    fun fromTag(): String? = extractParam(header("From"), "tag")

    fun toTag(): String? = extractParam(header("To"), "tag")

    fun contactUri(): String? {
        val raw = header("Contact") ?: return null
        val lt = raw.indexOf('<')
        val gt = raw.indexOf('>')
        return if (lt >= 0 && gt > lt) raw.substring(lt + 1, gt).trim()
        else raw.substringBefore(';').trim()
    }

    fun serialize(): String {
        val sb = StringBuilder()
        sb.append(startLine).append("\r\n")
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        var wroteContentLength = false
        for ((k, values) in headers) {
            if (k.equals("Content-Length", true) || k.equals("l", true)) {
                wroteContentLength = true
                sb.append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            } else {
                for (v in values) {
                    sb.append(k).append(": ").append(v).append("\r\n")
                }
            }
        }
        if (!wroteContentLength) {
            sb.append("Content-Length: ").append(bodyBytes.size).append("\r\n")
        }
        sb.append("\r\n")
        if (body.isNotEmpty()) sb.append(body)
        return sb.toString()
    }

    companion object {
        private val compactHeaders = mapOf(
            "i" to "Call-ID",
            "f" to "From",
            "t" to "To",
            "v" to "Via",
            "m" to "Contact",
            "l" to "Content-Length",
            "c" to "Content-Type",
            "k" to "Supported"
        )

        fun canonicalName(name: String): String =
            compactHeaders[name.lowercase()] ?: name

        fun extractParam(headerValue: String?, paramName: String): String? {
            if (headerValue.isNullOrBlank()) return null
            val parts = headerValue.split(';')
            for (p in parts.drop(1)) {
                val eq = p.indexOf('=')
                if (eq > 0 && p.substring(0, eq).trim().equals(paramName, true)) {
                    return p.substring(eq + 1).trim().trim('"')
                }
            }
            return null
        }

        fun extractUri(headerValue: String?): String? {
            if (headerValue.isNullOrBlank()) return null
            val lt = headerValue.indexOf('<')
            val gt = headerValue.indexOf('>')
            return if (lt >= 0 && gt > lt) headerValue.substring(lt + 1, gt).trim()
            else headerValue.substringBefore(';').trim()
        }

        fun extractDisplayName(headerValue: String?): String? {
            if (headerValue.isNullOrBlank()) return null
            val lt = headerValue.indexOf('<')
            return if (lt > 0) headerValue.substring(0, lt).trim().trim('"').takeIf { it.isNotBlank() }
            else null
        }

        fun parse(raw: String): SipMessage? {
            val normalized = raw.trimStart('\r', '\n')
            if (normalized.isBlank()) return null
            val sepIdx = normalized.indexOf("\r\n\r\n")
            val altSepIdx = if (sepIdx < 0) normalized.indexOf("\n\n") else -1
            val headerPart: String
            val bodyPart: String
            if (sepIdx >= 0) {
                headerPart = normalized.substring(0, sepIdx)
                bodyPart = normalized.substring(sepIdx + 4)
            } else if (altSepIdx >= 0) {
                headerPart = normalized.substring(0, altSepIdx)
                bodyPart = normalized.substring(altSepIdx + 2)
            } else {
                headerPart = normalized
                bodyPart = ""
            }

            val lines = headerPart.split(Regex("\r?\n")).filter { it.isNotEmpty() }
            if (lines.isEmpty()) return null
            val startLine = lines.first().trim()
            if (!startLine.contains("SIP/2.0")) return null

            val headers = LinkedHashMap<String, MutableList<String>>()
            var lastKey: String? = null
            for (line in lines.drop(1)) {
                if ((line.startsWith(' ') || line.startsWith('\t')) && lastKey != null) {
                    val list = headers[lastKey]
                    if (list != null && list.isNotEmpty()) {
                        list[list.lastIndex] = list.last() + " " + line.trim()
                    }
                    continue
                }
                val colon = line.indexOf(':')
                if (colon <= 0) continue
                val key = canonicalName(line.substring(0, colon).trim())
                val value = line.substring(colon + 1).trim()
                headers.getOrPut(key) { mutableListOf() }.add(value)
                lastKey = key
            }

            return SipMessage(startLine = startLine, headers = headers, body = bodyPart)
        }
    }
}
