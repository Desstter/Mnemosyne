package com.mnemosyne.core.domain.model

/**
 * Something that happened, extracted from an experience.
 * Event types are open-ended strings wrapped in a value class so new kinds of
 * events never require a schema change.
 */
data class Event(
    val id: String,
    /** Provenance: entry this event was extracted from, if any. */
    val entryId: String? = null,
    val type: EventType,
    val title: String,
    val description: String? = null,
    val startedAt: Long? = null,
    val endedAt: Long? = null,
    val durationMinutes: Long? = null,
    val properties: Map<String, String> = emptyMap(),
    val createdAt: Long,
)

@JvmInline
value class EventType(val value: String) {
    companion object {
        val SLEEP = EventType("sleep")
        val DREAM = EventType("dream")
        val MEAL = EventType("meal")
        val WORKOUT = EventType("workout")
        val SOCIAL = EventType("social")
        val LEISURE = EventType("leisure")
        val WORK = EventType("work")
        val STUDY = EventType("study")
        val INTIMACY = EventType("intimacy")
        val TRAVEL = EventType("travel")
        val HEALTH = EventType("health")
        val REFLECTION = EventType("reflection")
        val APP_USAGE_SESSION = EventType("app_usage_session")
        val OTHER = EventType("other")
    }
}
