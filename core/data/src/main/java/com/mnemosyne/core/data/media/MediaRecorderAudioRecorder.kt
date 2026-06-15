package com.mnemosyne.core.data.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.media.AudioRecorder
import com.mnemosyne.core.domain.media.RecordedAudio
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MediaRecorder-backed implementation. Recordings are stored in app-private
 * storage (local-first, no other app can read them).
 */
@Singleton
class MediaRecorderAudioRecorder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timeProvider: TimeProvider,
) : AudioRecorder {

    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startedAt: Long = 0L

    override val isRecording: Boolean
        get() = recorder != null

    override fun start() {
        check(recorder == null) { "Ya hay una grabación en curso" }
        val dir = File(context.filesDir, "audio").apply { mkdirs() }
        val file = File(dir, "rec_${timeProvider.nowMillis()}.m4a")

        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128_000)
                setAudioSamplingRate(44_100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
        } catch (error: Exception) {
            // Mic busy or recorder misconfigured: don't leak the native recorder
            // nor leave a zero-byte file behind.
            mediaRecorder.release()
            file.delete()
            throw error
        }

        recorder = mediaRecorder
        currentFile = file
        startedAt = timeProvider.nowMillis()
    }

    override fun stop(): RecordedAudio {
        val mediaRecorder = checkNotNull(recorder) { "No hay grabación en curso" }
        val file = checkNotNull(currentFile)
        try {
            mediaRecorder.stop()
        } finally {
            mediaRecorder.release()
            recorder = null
            currentFile = null
        }
        return RecordedAudio(
            filePath = file.absolutePath,
            durationMillis = timeProvider.nowMillis() - startedAt,
            sizeBytes = file.length(),
        )
    }

    override fun cancel() {
        val mediaRecorder = recorder ?: return
        try {
            mediaRecorder.stop()
        } catch (_: RuntimeException) {
            // Stopping immediately after start can throw; the file is discarded anyway.
        } finally {
            mediaRecorder.release()
            recorder = null
        }
        currentFile?.delete()
        currentFile = null
    }
}
