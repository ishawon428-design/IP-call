package com.example.sip.protocol

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Genuine RFC 2617 / RFC 7616 HTTP/SIP Digest Authentication implementation.
 * Supports MD5 and SHA-256 with optional qop=auth, opaque, and cnonce.
 */
object DigestAuth {

    data class Challenge(
        val realm: String,
        val nonce: String,
        val algorithm: String = "MD5",
        val qop: String? = null,
        val opaque: String? = null
    )

    fun parseChallenge(headerValue: String): Challenge? {
        val trimmed = headerValue.trim()
        val body = if (trimmed.startsWith("Digest ", ignoreCase = true)) {
            trimmed.substring(7).trim()
        } else {
            return null
        }

        val params = mutableMapOf<String, String>()
        val regex = Regex("""([a-zA-Z0-9_-]+)\s*=\s*("([^"]*)"|([^,\s]+))""")
        for (match in regex.findAll(body)) {
            val key = match.groupValues[1].lowercase()
            val value = if (match.groupValues[3].isNotEmpty() || match.groupValues[2].startsWith("\"")) {
                match.groupValues[3]
            } else {
                match.groupValues[4]
            }
            params[key] = value
        }

        val realm = params["realm"] ?: return null
        val nonce = params["nonce"] ?: return null
        return Challenge(
            realm = realm,
            nonce = nonce,
            algorithm = params["algorithm"]?.uppercase() ?: "MD5",
            qop = params["qop"],
            opaque = params["opaque"]
        )
    }

    fun buildAuthorizationHeader(
        challenge: Challenge,
        username: String,
        password: String,
        method: String,
        uri: String,
        nc: Int = 1
    ): String {
        val hashAlgo = when {
            challenge.algorithm.startsWith("SHA-256") -> "SHA-256"
            else -> "MD5"
        }
        val ha1Base = hash("$username:${challenge.realm}:$password", hashAlgo)
        val cnonce = randomHex(8)
        val ncStr = String.format("%08x", nc)
        val ha1 = if (challenge.algorithm.endsWith("-SESS")) {
            hash("$ha1Base:${challenge.nonce}:$cnonce", hashAlgo)
        } else ha1Base

        val ha2 = hash("$method:$uri", hashAlgo)

        val selectedQop = challenge.qop?.split(',')?.map { it.trim() }
            ?.firstOrNull { it.equals("auth", true) }

        val response = if (selectedQop != null) {
            hash("$ha1:${challenge.nonce}:$ncStr:$cnonce:$selectedQop:$ha2", hashAlgo)
        } else {
            hash("$ha1:${challenge.nonce}:$ha2", hashAlgo)
        }

        return buildString {
            append("Digest username=\"").append(username).append("\"")
            append(", realm=\"").append(challenge.realm).append("\"")
            append(", nonce=\"").append(challenge.nonce).append("\"")
            append(", uri=\"").append(uri).append("\"")
            append(", response=\"").append(response).append("\"")
            append(", algorithm=").append(challenge.algorithm)
            if (selectedQop != null) {
                append(", qop=").append(selectedQop)
                append(", nc=").append(ncStr)
                append(", cnonce=\"").append(cnonce).append("\"")
            }
            if (!challenge.opaque.isNullOrEmpty()) {
                append(", opaque=\"").append(challenge.opaque).append("\"")
            }
        }
    }

    private fun hash(input: String, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun randomHex(bytes: Int): String {
        val buf = ByteArray(bytes)
        SecureRandom().nextBytes(buf)
        return buf.joinToString("") { "%02x".format(it) }
    }
}
