package com.mnemosyne.core.domain.model

/** Full aggregate of a single experience for the detail screen. */
data class LifeEntryDetails(
    val entry: LifeEntry,
    val transcript: Transcript? = null,
    val assets: List<EntryAsset> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val events: List<Event> = emptyList(),
    val entities: List<KnowledgeEntity> = emptyList(),
    val relationships: List<Relationship> = emptyList(),
    val insights: List<Insight> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val checkIn: CheckIn? = null,
) {
    val audioAsset: EntryAsset?
        get() = assets.firstOrNull { it.type == AssetType.AUDIO }
}
