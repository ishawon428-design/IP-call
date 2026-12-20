package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.core.database.RecordingEntity
import com.example.core.security.CredentialCipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Local encrypted VoIP recording manager using Android Keystore AES-256-GCM.
 * Recordings are strictly opt-in with explicit user consent and never capture
 * cellular SIM calls covertly.
 */
class CallRecordingManager(private val context: Context) {

    private val dir = File(context.filesDir, "recordings").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeBuffer: ByteArrayOutputStream? = null
    private var recordingStartMs: Long = 0L
    private var activeContact: String = ""
    private var activeNumber: String = ""
    private var activeSource: String = ""
    private var playbackTrack: AudioTrack? = null

    fun isRecording(): Boolean = activeBuffer != null

    fun startVoipRecording(contactName: String, phoneNumber: String, sourceLabel: String) {
        activeContact = contactName
        activeNumber = phoneNumber
        activeSource = sourceLabel
        recordingStartMs = System.currentTimeMillis()
        activeBuffer = ByteArrayOutputStream()
    }

    fun appendPcmFrame(pcm8k16Bit: ByteArray) {
        val buf = activeBuffer ?: return
        synchronized(buf) {
            buf.write(pcm8k16Bit)
        }
    }

    fun stopAndSave(): RecordingEntity? {
        val buf = activeBuffer ?: return null
        activeBuffer = null
        val pcmData = synchronized(buf) { buf.toByteArray() }
        if (pcmData.isEmpty()) return null

        val durationSec = ((System.currentTimeMillis() - recordingStartMs) / 1000L).coerceAtLeast(1)
        val fileName = "rec_${UUID.randomUUID().toString().take(8)}.enc"
        val file = File(dir, fileName)
        val (iv, encrypted) = CredentialCipher.encryptBytes(pcmData)
        file.writeBytes(encrypted)

        return RecordingEntity(
            title = "${activeContact.ifBlank { activeNumber }} • VoIP",
            fileName = fileName,
            contactName = activeContact,
            phoneNumber = activeNumber,
            sourceLabel = activeSource,
            timestamp = recordingStartMs,
            durationSec = durationSec,
            sizeBytes = encrypted.size.toLong(),
            isEncrypted = true,
            ivBase64 = iv
        )
    }

    fun playRecording(recording: RecordingEntity, onFinished: () -> Unit) {
        stopPlayback()
        scope.launch {
            val file = File(dir, recording.fileName)
            if (!file.exists()) {
                onFinished()
                return@launch
            }
            val pcm = runCatching {
                val enc = file.readBytes()
                if (recording.isEncrypted && recording.ivBase64.isNotBlank()) {
                    CredentialCipher.decryptBytes(recording.ivBase64, enc)
                } else enc
            }.getOrNull() ?: run {
                onFinished()
                return@launch
            }

            val sampleRate = 8000
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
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
                    .setBufferSizeInBytes(minBuf.coerceAtLeast(3200))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: run {
                onFinished()
                return@launch
            }
            playbackTrack = track
            track.play()
            var offset = 0
            while (offset < pcm.size && playbackTrack === track) {
                val chunk = minOf(3200, pcm.size - offset)
                track.write(pcm, offset, chunk)
                offset += chunk
            }
            runCatching { track.stop(); track.release() }
            if (playbackTrack === track) playbackTrack = null
            onFinished()
        }
    }

    fun stopPlayback() {
        val t = playbackTrack
        playbackTrack = null
        runCatching { t?.stop(); t?.release() }
    }

    fun deleteFile(fileName: String) {
        val safeName = File(fileName).name
        val target = File(dir, safeName)
        if (target.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
            target.delete()
        }
    }
}
