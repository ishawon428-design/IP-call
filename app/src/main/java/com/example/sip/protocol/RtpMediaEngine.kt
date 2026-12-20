package com.example.sip.protocol

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import com.example.core.security.SecureLogger
import com.example.sip.model.SipCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

data class RtpStats(
    val packetsSent: Long = 0,
    val packetsReceived: Long = 0,
    val packetLossPct: Double = 0.0,
    val jitterMs: Double = 0.0
)

/**
 * Real G.711 (PCMU/PCMA) RTP audio media engine with Android AudioRecord/AudioTrack,
 * Acoustic Echo Cancellation, Noise Suppression, Automatic Gain Control, RFC 2833 DTMF,
 * and live packet loss / jitter metrics.
 */
class RtpMediaEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var socket: DatagramSocket? = null
    private var sendJob: Job? = null
    private var recvJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var agc: AutomaticGainControl? = null

    private val running = AtomicBoolean(false)
    private val muted = AtomicBoolean(false)
    private val held = AtomicBoolean(false)
    private val seqNum = AtomicInteger(SecureRandom().nextInt(65535))
    private val ssrc = SecureRandom().nextInt()
    private var timestamp = SecureRandom().nextInt().toLong() and 0xFFFFFFFFL

    @Volatile
    private var remoteAddress: InetAddress? = null
    @Volatile
    private var remotePort: Int = 0
    @Volatile
    private var activeCodec: SipCodec = SipCodec.PCMU

    @Volatile
    var stats: RtpStats = RtpStats()
        private set

    fun allocateLocalPort(): Int {
        closeSocket()
        val s = DatagramSocket(0)
        s.soTimeout = 1000
        socket = s
        return s.localPort
    }

    fun getLocalPort(): Int = socket?.localPort ?: allocateLocalPort()

    @SuppressLint("MissingPermission")
    fun start(
        remoteIp: String,
        remotePort: Int,
        codec: SipCodec,
        enableAec: Boolean,
        enableNs: Boolean,
        enableAgc: Boolean,
        onPcmFrameRecorded: ((ByteArray) -> Unit)? = null
    ) {
        if (running.getAndSet(true)) {
            updateRemote(remoteIp, remotePort, codec)
            return
        }
        activeCodec = if (codec.supportedInNativeEngine) codec else SipCodec.PCMU
        this.remotePort = remotePort
        this.remoteAddress = runCatching { InetAddress.getByName(remoteIp) }.getOrNull()

        val sock = socket ?: DatagramSocket(0).also {
            it.soTimeout = 1000
            socket = it
        }

        val sampleRate = 8000
        val frameSamples = 160 // 20ms @ 8kHz

        // Init AudioRecord (best effort; gracefully skips if mic permission missing)
        val minRecBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(frameSamples * 4)

        audioRecord = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minRecBuf
            ).also { rec ->
                if (enableAec && AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
                }
                if (enableNs && NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true }
                }
                if (enableAgc && AutomaticGainControl.isAvailable()) {
                    agc = AutomaticGainControl.create(rec.audioSessionId)?.apply { enabled = true }
                }
                rec.startRecording()
            }
        }.onFailure {
            SecureLogger.w("RtpMedia", "AudioRecord init failed: ${it.javaClass.simpleName}")
        }.getOrNull()

        val minPlayBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(frameSamples * 4)

        audioTrack = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minPlayBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also { it.play() }
        }.onFailure {
            SecureLogger.w("RtpMedia", "AudioTrack init failed: ${it.javaClass.simpleName}")
        }.getOrNull()

        // Send loop (20ms packets)
        sendJob = scope.launch {
            val pcmBuf = ShortArray(frameSamples)
            val payload = ByteArray(frameSamples)
            val pcmBytes = ByteArray(frameSamples * 2)
            var sent = 0L

            while (isActive && running.get()) {
                val targetAddr = remoteAddress
                val targetPort = this@RtpMediaEngine.remotePort
                val read = audioRecord?.read(pcmBuf, 0, frameSamples) ?: -1
                if (read <= 0) {
                    kotlinx.coroutines.delay(20)
                    continue
                }
                if (muted.get() || held.get()) {
                    pcmBuf.fill(0)
                }

                if (onPcmFrameRecorded != null) {
                    val bb = ByteBuffer.wrap(pcmBytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until read) bb.putShort(pcmBuf[i])
                    onPcmFrameRecorded(pcmBytes.copyOf(read * 2))
                }

                for (i in 0 until read) {
                    payload[i] = if (activeCodec == SipCodec.PCMA) {
                        G711Codec.linearToAlaw(pcmBuf[i])
                    } else {
                        G711Codec.linearToMulaw(pcmBuf[i])
                    }
                }

                if (targetAddr != null && targetPort > 0 && !held.get()) {
                    val packetBytes = buildRtpPacket(activeCodec.payloadType, payload, read, false)
                    runCatching {
                        sock.send(DatagramPacket(packetBytes, packetBytes.size, targetAddr, targetPort))
                        sent++
                        stats = stats.copy(packetsSent = sent)
                    }
                }
                timestamp = (timestamp + read) and 0xFFFFFFFFL
            }
        }

        // Receive loop with RFC 3550 jitter estimate & sequence gap packet-loss tracking
        recvJob = scope.launch {
            val rxBuf = ByteArray(1500)
            val pcmOut = ShortArray(512)
            var received = 0L
            var expected = 0L
            var lastSeq = -1
            var lastArrivalMs = -1L
            var lastTransit = 0.0
            var jitter = 0.0

            while (isActive && running.get()) {
                val packet = DatagramPacket(rxBuf, rxBuf.size)
                val ok = runCatching { sock.receive(packet) }.isSuccess
                if (!ok || packet.length < 12) continue

                val pt = rxBuf[1].toInt() and 0x7F
                val seq = ((rxBuf[2].toInt() and 0xFF) shl 8) or (rxBuf[3].toInt() and 0xFF)
                val rtpTs = ((rxBuf[4].toLong() and 0xFF) shl 24) or
                    ((rxBuf[5].toLong() and 0xFF) shl 16) or
                    ((rxBuf[6].toLong() and 0xFF) shl 8) or
                    (rxBuf[7].toLong() and 0xFF)

                received++
                if (lastSeq >= 0) {
                    val delta = (seq - lastSeq) and 0xFFFF
                    if (delta in 1..1000) expected += delta
                } else {
                    expected = 1
                }
                lastSeq = seq

                val nowMs = System.currentTimeMillis()
                if (lastArrivalMs >= 0) {
                    val transit = (nowMs * 8.0) - rtpTs.toDouble()
                    val d = abs(transit - lastTransit)
                    jitter += (d - jitter) / 16.0
                    lastTransit = transit
                } else {
                    lastTransit = (nowMs * 8.0) - rtpTs.toDouble()
                }
                lastArrivalMs = nowMs

                val lossPct = if (expected > 0) {
                    (((expected - received).coerceAtLeast(0).toDouble() / expected.toDouble()) * 100.0)
                        .coerceIn(0.0, 100.0)
                } else 0.0
                stats = stats.copy(
                    packetsReceived = received,
                    packetLossPct = lossPct,
                    jitterMs = (jitter / 8.0).coerceIn(0.0, 999.0)
                )

                val cc = rxBuf[0].toInt() and 0x0F
                val headerLen = 12 + cc * 4
                val payloadLen = packet.length - headerLen
                if (payloadLen <= 0 || held.get()) continue
                if (pt == SipCodec.PCMU.payloadType || pt == SipCodec.PCMA.payloadType) {
                    val count = payloadLen.coerceAtMost(pcmOut.size)
                    for (i in 0 until count) {
                        val b = rxBuf[headerLen + i]
                        pcmOut[i] = if (pt == SipCodec.PCMA.payloadType) {
                            G711Codec.alawToLinear(b)
                        } else {
                            G711Codec.mulawToLinear(b)
                        }
                    }
                    audioTrack?.write(pcmOut, 0, count)
                }
            }
        }
    }

    fun updateRemote(remoteIp: String, remotePort: Int, codec: SipCodec?) {
        this.remoteAddress = runCatching { InetAddress.getByName(remoteIp) }.getOrNull()
        this.remotePort = remotePort
        if (codec != null && codec.supportedInNativeEngine) this.activeCodec = codec
    }

    fun setMuted(value: Boolean) {
        muted.set(value)
    }

    fun setHeld(value: Boolean) {
        held.set(value)
    }

    /**
     * Sends RFC 2833 telephone-event DTMF packets (payload type 101).
     */
    fun sendDtmfEvent(digit: Char) {
        val code = when (digit) {
            in '0'..'9' -> digit - '0'
            '*' -> 10
            '#' -> 11
            in 'A'..'D' -> 12 + (digit - 'A')
            else -> return
        }
        val targetAddr = remoteAddress ?: return
        val targetPort = remotePort
        val sock = socket ?: return
        if (targetPort <= 0) return

        scope.launch {
            val eventPayload = ByteArray(4)
            eventPayload[0] = code.toByte()
            eventPayload[1] = 10 // volume
            eventPayload[2] = 0x00
            eventPayload[3] = 0xA0.toByte() // 160 samples duration

            repeat(3) { idx ->
                val isEnd = idx == 2
                if (isEnd) eventPayload[1] = (0x80 or 10).toByte()
                val pkt = buildRtpPacket(101, eventPayload, 4, marker = idx == 0)
                runCatching { sock.send(DatagramPacket(pkt, pkt.size, targetAddr, targetPort)) }
                kotlinx.coroutines.delay(25)
            }
        }
    }

    private fun buildRtpPacket(payloadType: Int, payload: ByteArray, length: Int, marker: Boolean): ByteArray {
        val seq = seqNum.incrementAndGet() and 0xFFFF
        val out = ByteArray(12 + length)
        out[0] = 0x80.toByte() // V=2
        out[1] = ((if (marker) 0x80 else 0x00) or (payloadType and 0x7F)).toByte()
        out[2] = ((seq ushr 8) and 0xFF).toByte()
        out[3] = (seq and 0xFF).toByte()
        out[4] = ((timestamp ushr 24) and 0xFF).toByte()
        out[5] = ((timestamp ushr 16) and 0xFF).toByte()
        out[6] = ((timestamp ushr 8) and 0xFF).toByte()
        out[7] = (timestamp and 0xFF).toByte()
        out[8] = ((ssrc ushr 24) and 0xFF).toByte()
        out[9] = ((ssrc ushr 16) and 0xFF).toByte()
        out[10] = ((ssrc ushr 8) and 0xFF).toByte()
        out[11] = (ssrc and 0xFF).toByte()
        System.arraycopy(payload, 0, out, 12, length)
        return out
    }

    fun stop() {
        running.set(false)
        sendJob?.cancel()
        recvJob?.cancel()
        sendJob = null
        recvJob = null
        runCatching { aec?.release() }; aec = null
        runCatching { ns?.release() }; ns = null
        runCatching { agc?.release() }; agc = null
        runCatching { audioRecord?.stop(); audioRecord?.release() }; audioRecord = null
        runCatching { audioTrack?.stop(); audioTrack?.release() }; audioTrack = null
        closeSocket()
        stats = RtpStats()
    }

    private fun closeSocket() {
        runCatching { socket?.close() }
        socket = null
    }
}

/**
 * Standard ITU-T G.711 μ-law and A-law PCM <-> 8-bit sample transcoder.
 */
object G711Codec {
    private const val BIAS = 0x84
    private const val CLIP = 32635

    fun linearToMulaw(sample: Short): Byte {
        var s = sample.toInt()
        val sign = (s ushr 8) and 0x80
        if (sign != 0) s = -s
        if (s > CLIP) s = CLIP
        s += BIAS
        var exponent = 7
        var expMask = 0x4000
        while ((s and expMask) == 0 && exponent > 0) {
            exponent--
            expMask = expMask ushr 1
        }
        val mantissa = (s ushr (exponent + 3)) and 0x0F
        return (sign or (exponent shl 4) or mantissa).inv().toByte()
    }

    fun mulawToLinear(uVal: Byte): Short {
        val u = uVal.toInt().inv() and 0xFF
        val sign = u and 0x80
        val exponent = (u ushr 4) and 0x07
        val mantissa = u and 0x0F
        var sample = ((mantissa shl 3) + BIAS) shl exponent
        sample -= BIAS
        return (if (sign != 0) -sample else sample).toShort()
    }

    fun linearToAlaw(sample: Short): Byte {
        var s = sample.toInt()
        val sign = if (s >= 0) 0xD5 else 0x55
        if (s < 0) s = (-s - 1).coerceAtLeast(0)
        if (s > 32767) s = 32767
        val encoded = if (s >= 256) {
            var exponent = 7
            var expMask = 0x4000
            while ((s and expMask) == 0 && exponent > 1) {
                exponent--
                expMask = expMask ushr 1
            }
            val mantissa = (s ushr (exponent + 3)) and 0x0F
            (exponent shl 4) or mantissa
        } else {
            s ushr 4
        }
        return (encoded xor sign).toByte()
    }

    fun alawToLinear(aVal: Byte): Short {
        var a = (aVal.toInt() and 0xFF) xor 0x55
        var t = (a and 0x0F) shl 4
        val seg = (a and 0x70) ushr 4
        when (seg) {
            0 -> t += 8
            1 -> t += 0x108
            else -> {
                t += 0x108
                t = t shl (seg - 1)
            }
        }
        return (if ((a and 0x80) != 0) t else -t).toShort()
    }
}
