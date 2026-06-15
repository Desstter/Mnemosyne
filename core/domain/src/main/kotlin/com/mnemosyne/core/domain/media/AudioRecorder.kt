package com.mnemosyne.core.domain.media

/** Device audio capture contract. Implemented in the data layer with MediaRecorder. */
interface AudioRecorder {
    val isRecording: Boolean

    /** Starts a new recording session. */
    fun start()

    /** Stops and returns the finished recording. */
    fun stop(): RecordedAudio

    /** Aborts and deletes the in-flight recording. */
    fun cancel()
}

data class RecordedAudio(
    val filePath: String,
    val durationMillis: Long,
    val sizeBytes: Long,
    val mimeType: String = "audio/mp4",
)
