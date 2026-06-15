package com.mnemosyne.core.domain.model

/**
 * Binary payload attached to a [LifeEntry] (audio recording, photo, file).
 * The original media is part of the permanent memory record.
 */
data class EntryAsset(
    val id: String,
    val entryId: String,
    val type: AssetType,
    /** Local uri or absolute file path. Local-first by design. */
    val uri: String,
    val mimeType: String,
    val durationMillis: Long? = null,
    val sizeBytes: Long = 0L,
    val createdAt: Long,
)

enum class AssetType {
    AUDIO,
    IMAGE,
    FILE,
}

/** Typed view over an audio [EntryAsset]. */
@JvmInline
value class AudioAsset(val asset: EntryAsset) {
    val durationMillis: Long get() = asset.durationMillis ?: 0L

    companion object {
        fun of(asset: EntryAsset): AudioAsset? =
            if (asset.type == AssetType.AUDIO) AudioAsset(asset) else null
    }
}

/** Typed view over an image [EntryAsset]. */
@JvmInline
value class ImageAsset(val asset: EntryAsset) {
    companion object {
        fun of(asset: EntryAsset): ImageAsset? =
            if (asset.type == AssetType.IMAGE) ImageAsset(asset) else null
    }
}
