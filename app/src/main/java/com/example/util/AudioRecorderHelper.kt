package com.example.util

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

class AudioRecorderHelper {
    private val isRecording = AtomicBoolean(false)
    private var recorder: AudioRecord? = null
    private var recordedStream: ByteArrayOutputStream? = null
    private var recordThread: Thread? = null

    @SuppressLint("MissingPermission")
    fun startRecording(sampleRate: Int = 16000) {
        if (isRecording.get()) return
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf
        )
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            throw IllegalStateException("Microphone AudioRecord failed to initialize")
        }

        val stream = ByteArrayOutputStream()
        recordedStream = stream
        recorder = audioRecord
        isRecording.set(true)
        audioRecord.startRecording()

        recordThread = Thread {
            val buf = ByteArray(minBuf)
            while (isRecording.get()) {
                val read = audioRecord.read(buf, 0, buf.size)
                if (read > 0) {
                    synchronized(stream) {
                        stream.write(buf, 0, read)
                    }
                }
            }
        }.apply { start() }
    }

    fun stopAndGetWavBytes(sampleRate: Int = 16000): ByteArray {
        isRecording.set(false)
        try {
            recordThread?.join(500)
        } catch (_: InterruptedException) {
        }
        recorder?.run {
            try {
                stop()
            } catch (_: Exception) {
            }
            release()
        }
        recorder = null
        val pcm = recordedStream?.toByteArray() ?: ByteArray(0)
        recordedStream = null
        return wrapPcmAsWav(pcm, sampleRate, 1, 16)
    }

    fun release() {
        if (isRecording.get()) {
            stopAndGetWavBytes()
        }
    }

    companion object {
        fun wrapPcmAsWav(pcmData: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val totalDataLen = pcmData.size + 36
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray())
            header.putInt(totalDataLen)
            header.put("WAVE".toByteArray())
            header.put("fmt ".toByteArray())
            header.putInt(16)
            header.putShort(1.toShort())
            header.putShort(channels.toShort())
            header.putInt(sampleRate)
            header.putInt(byteRate)
            header.putShort((channels * bitsPerSample / 8).toShort())
            header.putShort(bitsPerSample.toShort())
            header.put("data".toByteArray())
            header.putInt(pcmData.size)
            return header.array() + pcmData
        }
    }
}

class AudioPlaybackHelper {
    private var mediaPlayer: MediaPlayer? = null
    private var audioTrack: AudioTrack? = null

    suspend fun playDataUriOrBytes(
        cacheDir: File,
        bytes: ByteArray?,
        dataUri: String?,
        onCompletion: () -> Unit
    ) = withContext(Dispatchers.IO) {
        stop()
        val raw = bytes ?: dataUri?.substringAfter("base64,", "")?.let {
            if (it.isNotBlank()) Base64.decode(it, Base64.DEFAULT) else null
        } ?: return@withContext

        if (raw.size >= 4 && raw[0] == 'R'.code.toByte() && raw[1] == 'I'.code.toByte() ||
            (dataUri?.contains("audio/mpeg") == true || dataUri?.contains("audio/ogg") == true || dataUri?.contains("audio/wav") == true)
        ) {
            val ext = when {
                dataUri?.contains("mpeg") == true -> ".mp3"
                dataUri?.contains("ogg") == true -> ".ogg"
                else -> ".wav"
            }
            val tempFile = File.createTempFile("owl_audio_", ext, cacheDir)
            tempFile.writeBytes(raw)
            withContext(Dispatchers.Main) {
                mediaPlayer = MediaPlayer().apply {
                    setDataSource(tempFile.absolutePath)
                    setOnCompletionListener {
                        onCompletion()
                        tempFile.delete()
                    }
                    prepare()
                    start()
                }
            }
        } else {
            // Raw 24kHz 16-bit mono PCM fallback (e.g. Gemini TTS/Live PCM output)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(24000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(raw.size.coerceAtLeast(4096))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            audioTrack = track
            track.write(raw, 0, raw.size)
            track.play()
        }
    }

    fun stop() {
        mediaPlayer?.run {
            try {
                if (isPlaying) stop()
            } catch (_: Exception) {
            }
            release()
        }
        mediaPlayer = null
        audioTrack?.run {
            try {
                stop()
            } catch (_: Exception) {
            }
            release()
        }
        audioTrack = null
    }
}
