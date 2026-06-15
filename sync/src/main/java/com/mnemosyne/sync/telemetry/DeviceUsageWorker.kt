package com.mnemosyne.sync.telemetry

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.mnemosyne.core.common.IdGenerator
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.Event
import com.mnemosyne.core.domain.model.EventType
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.model.RelationType
import com.mnemosyne.core.domain.repository.EntityRepository
import com.mnemosyne.core.domain.repository.EventRepository
import com.mnemosyne.core.domain.repository.MetricsRepository
import com.mnemosyne.core.domain.repository.RelationshipRepository
import com.mnemosyne.core.domain.telemetry.DeviceUsageSettingsRepository
import com.mnemosyne.core.security.UsageAccessChecker
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Opt-in passive capture: turns yesterday's (and any missed days') device
 * usage into the same open metrics/events vocabulary as manual entries —
 * screen_time_minutes, night_screen_time_minutes, phone_unlocks,
 * app_usage_minutes, app_opens and app_category_minutes, plus one
 * app_usage_session event per relevant app. The apps themselves enter the
 * knowledge graph (app → is_a → category) so phone habits connect with the
 * rest of life. A watermark (last collected day) makes re-runs idempotent:
 * each day is recorded exactly once.
 */
@HiltWorker
class DeviceUsageWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val settingsRepository: DeviceUsageSettingsRepository,
    private val usageAccessChecker: UsageAccessChecker,
    private val metricsRepository: MetricsRepository,
    private val eventRepository: EventRepository,
    private val entityRepository: EntityRepository,
    private val relationshipRepository: RelationshipRepository,
    private val idGenerator: IdGenerator,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = settingsRepository.settings.first()
        // Disabled or permission revoked → quietly do nothing.
        if (!settings.enabled || !usageAccessChecker.hasAccess()) return Result.success()

        return try {
            val zone = ZoneId.systemDefault()
            val yesterday = LocalDate.now(zone).minusDays(1)
            // First run ever: backfill the whole retention window so the
            // dashboard starts with a week of context, not a single day.
            val firstPending = settings.lastCollectedEpochDay?.let { it + 1 }
                ?: (yesterday.toEpochDay() - MAX_BACKFILL_DAYS + 1)
            var day = maxOf(firstPending, yesterday.toEpochDay() - MAX_BACKFILL_DAYS + 1)
            while (day <= yesterday.toEpochDay()) {
                val isMostRecent = day == yesterday.toEpochDay()
                when (collectDay(LocalDate.ofEpochDay(day), zone)) {
                    // The usage service isn't ready (e.g. just after a reboot):
                    // stop without sealing the day so the next run retries it.
                    DayResult.UNAVAILABLE -> break
                    // A successful read that came back empty. For older days this
                    // is normal — Android only retains a few days of events, so
                    // the oldest backfill day is frequently empty. Sealing it and
                    // moving on is what lets the loop reach yesterday's real data
                    // instead of stalling on day -6 forever. Only the most recent
                    // day is left un-sealed, since an empty read there may just be
                    // the service warming up right after enabling capture.
                    DayResult.EMPTY -> {
                        if (isMostRecent) break
                        settingsRepository.recordCollectedDay(day)
                        day++
                    }
                    DayResult.COLLECTED -> {
                        settingsRepository.recordCollectedDay(day)
                        day++
                    }
                }
            }
            Result.success()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    /**
     * Required because the immediate collection runs as an expedited request: on
     * API < 31 WorkManager runs expedited work as a short foreground service and
     * needs a notification. A minimum-importance, ongoing notification keeps it
     * silent and unobtrusive. On API 31+ this is never invoked (expedited jobs use
     * the JobScheduler quota instead).
     */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                FOREGROUND_CHANNEL_ID,
                "Uso del dispositivo",
                NotificationManager.IMPORTANCE_MIN,
            ).apply { description = "Recolección puntual del uso del teléfono." },
        )
        val notification = Notification.Builder(appContext, FOREGROUND_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Recolectando uso del teléfono…")
            .setOngoing(true)
            .build()
        return ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notification)
    }

    /** Outcome of trying to read and record one day; see [doWork] for how each is handled. */
    private enum class DayResult { COLLECTED, EMPTY, UNAVAILABLE }

    /**
     * Reads and records a single day's usage. Returns [DayResult.UNAVAILABLE]
     * when the usage service can't be queried at all, [DayResult.EMPTY] when the
     * read succeeded but held no foreground activity or unlocks, and
     * [DayResult.COLLECTED] once the metrics and events are persisted.
     */
    private suspend fun collectDay(date: LocalDate, zone: ZoneId): DayResult {
        val startMs = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val usage = readUsage(startMs, endMs) ?: return DayResult.UNAVAILABLE
        if (usage.foregroundMillisByPackage.isEmpty() && (usage.unlockCount ?: 0) <= 0) {
            return DayResult.EMPTY
        }

        val totalMinutes = usage.foregroundMillisByPackage.values.sum() / 60_000
        val nightMinutes = usage.nightMillisByPackage.values.sum() / 60_000
        val recordedAt = endMs - 1
        val metrics = mutableListOf<Metric>()
        val events = mutableListOf<Event>()

        metrics += Metric(
            id = idGenerator.newId(),
            key = MetricKey.SCREEN_TIME_MINUTES,
            value = totalMinutes.toDouble(),
            unit = "minutos",
            recordedAt = recordedAt,
            properties = mapOf("date" to date.toString()),
        )
        metrics += Metric(
            id = idGenerator.newId(),
            key = MetricKey.NIGHT_SCREEN_TIME_MINUTES,
            value = nightMinutes.toDouble(),
            unit = "minutos",
            recordedAt = recordedAt,
            properties = mapOf("date" to date.toString()),
        )
        if (usage.unlockCount != null) {
            metrics += Metric(
                id = idGenerator.newId(),
                key = MetricKey.PHONE_UNLOCKS,
                value = usage.unlockCount.toDouble(),
                unit = "desbloqueos",
                recordedAt = recordedAt,
                properties = mapOf("date" to date.toString()),
            )
        }

        val minutesByCategory = mutableMapOf<String, Long>()
        usage.foregroundMillisByPackage.entries
            // Launcher, System UI, keyboards and other unlaunchable plumbing
            // would otherwise dominate the metrics and pollute the graph.
            .filter { (packageName, millis) -> millis >= MIN_APP_MILLIS && isUserFacing(packageName) }
            .sortedByDescending { it.value }
            .take(MAX_APPS)
            .forEach { (packageName, millis) ->
                val minutes = millis / 60_000
                val appName = labelOf(packageName)
                val category = categoryOf(packageName)
                val opens = usage.opensByPackage[packageName] ?: 0
                val appNightMinutes = (usage.nightMillisByPackage[packageName] ?: 0L) / 60_000
                minutesByCategory.merge(category, minutes, Long::plus)
                val properties = mapOf(
                    "date" to date.toString(),
                    "packageName" to packageName,
                    "appName" to appName,
                    "category" to category,
                )
                metrics += Metric(
                    id = idGenerator.newId(),
                    key = MetricKey.APP_USAGE_MINUTES,
                    value = minutes.toDouble(),
                    unit = "minutos",
                    recordedAt = recordedAt,
                    properties = properties,
                )
                metrics += Metric(
                    id = idGenerator.newId(),
                    key = MetricKey.APP_OPENS,
                    value = opens.toDouble(),
                    unit = "aperturas",
                    recordedAt = recordedAt,
                    properties = properties,
                )
                events += Event(
                    id = idGenerator.newId(),
                    type = EventType.APP_USAGE_SESSION,
                    title = "$appName · $minutes min · $opens aperturas",
                    durationMinutes = minutes,
                    startedAt = startMs,
                    endedAt = endMs,
                    properties = properties + mapOf(
                        "durationMinutes" to minutes.toString(),
                        "opens" to opens.toString(),
                        "nightMinutes" to appNightMinutes.toString(),
                    ),
                    createdAt = recordedAt,
                )
                // Only meaningful use earns the app a node in the life graph;
                // brief opens stay as metrics without becoming knowledge.
                if (millis >= MIN_GRAPH_MILLIS) {
                    linkAppToGraph(appName, packageName, category, recordedAt)
                }
            }

        minutesByCategory.forEach { (category, minutes) ->
            metrics += Metric(
                id = idGenerator.newId(),
                key = MetricKey.APP_CATEGORY_MINUTES,
                value = minutes.toDouble(),
                unit = "minutos",
                recordedAt = recordedAt,
                properties = mapOf("date" to date.toString(), "category" to category),
            )
        }

        metricsRepository.recordAll(metrics)
        eventRepository.insertAll(events)
        return DayResult.COLLECTED
    }

    /**
     * Apps live in the same graph as people and emotions: each observed day
     * reinforces the app node and its is_a edge to the category, so the graph
     * view and the insight engines can connect "Instagram" with sleep or mood.
     */
    private suspend fun linkAppToGraph(
        appName: String,
        packageName: String,
        category: String,
        observedAt: Long,
    ) {
        val app = entityRepository.upsertMention(
            name = appName,
            type = EntityType.APP,
            observedAt = observedAt,
            properties = mapOf("packageName" to packageName, "category" to category),
        )
        val categoryEntity = entityRepository.upsertMention(
            name = category,
            type = EntityType.CATEGORY,
            observedAt = observedAt,
        )
        relationshipRepository.upsertObservation(
            sourceEntityId = app.id,
            targetEntityId = categoryEntity.id,
            type = RelationType.IS_A,
            entryId = null,
            observedAt = observedAt,
        )
    }

    private fun readUsage(startMs: Long, endMs: Long): DayUsage? {
        val manager = appContext.getSystemService(Context.USAGE_STATS_SERVICE)
            as? UsageStatsManager ?: return null
        val events = manager.queryEvents(startMs, endMs) ?: return null

        // ACTIVITY_RESUMED/PAUSED (API 29) share values with the deprecated
        // MOVE_TO_FOREGROUND/BACKGROUND, so the legacy constants read every level.
        @Suppress("DEPRECATION")
        val resumedType = UsageEvents.Event.MOVE_TO_FOREGROUND

        @Suppress("DEPRECATION")
        val pausedType = UsageEvents.Event.MOVE_TO_BACKGROUND

        // The night window competing with sleep: 00:00–06:00 and 23:00–24:00.
        val nightRanges = listOf(
            startMs until (startMs + 6 * MILLIS_PER_HOUR),
            (startMs + 23 * MILLIS_PER_HOUR) until endMs,
        )

        val foreground = mutableMapOf<String, Long>()
        val night = mutableMapOf<String, Long>()
        val opens = mutableMapOf<String, Int>()
        val openSince = mutableMapOf<String, Long>()
        var unlocks = 0
        val event = UsageEvents.Event()

        fun closeSession(packageName: String, since: Long, until: Long) {
            foreground.merge(packageName, (until - since).coerceAtLeast(0), Long::plus)
            nightRanges.forEach { range ->
                val overlap = minOf(until, range.last + 1) - maxOf(since, range.first)
                if (overlap > 0) night.merge(packageName, overlap, Long::plus)
            }
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                resumedType -> {
                    if (openSince.putIfAbsent(event.packageName, event.timeStamp) == null) {
                        opens.merge(event.packageName, 1, Int::plus)
                    }
                }
                pausedType -> {
                    val since = openSince.remove(event.packageName) ?: continue
                    closeSession(event.packageName, since, event.timeStamp)
                }
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    event.eventType == UsageEvents.Event.KEYGUARD_HIDDEN
                ) {
                    unlocks++
                }
            }
        }
        // Apps still in the foreground at the end of the window count up to it.
        openSince.forEach { (packageName, since) -> closeSession(packageName, since, endMs) }

        return DayUsage(
            foregroundMillisByPackage = foreground,
            nightMillisByPackage = night,
            opensByPackage = opens,
            unlockCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) unlocks else null,
        )
    }

    /** Apps the user actually opens: launchable and not Mnemosyne itself. */
    private fun isUserFacing(packageName: String): Boolean =
        packageName != appContext.packageName &&
            appContext.packageManager.getLaunchIntentForPackage(packageName) != null

    private fun labelOf(packageName: String): String = try {
        val info = appContext.packageManager.getApplicationInfo(packageName, 0)
        appContext.packageManager.getApplicationLabel(info).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName.substringAfterLast('.')
    }

    /** Spanish category names shared with the manual-entry graph vocabulary. */
    private fun categoryOf(packageName: String): String {
        val category = try {
            appContext.packageManager.getApplicationInfo(packageName, 0).category
        } catch (_: PackageManager.NameNotFoundException) {
            ApplicationInfo.CATEGORY_UNDEFINED
        }
        return when (category) {
            ApplicationInfo.CATEGORY_GAME -> "juegos"
            ApplicationInfo.CATEGORY_AUDIO -> "audio y música"
            ApplicationInfo.CATEGORY_VIDEO -> "video"
            ApplicationInfo.CATEGORY_IMAGE -> "fotografía"
            ApplicationInfo.CATEGORY_SOCIAL -> "redes sociales"
            ApplicationInfo.CATEGORY_NEWS -> "noticias"
            ApplicationInfo.CATEGORY_MAPS -> "mapas"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "productividad"
            else -> "otras apps"
        }
    }

    private data class DayUsage(
        val foregroundMillisByPackage: Map<String, Long>,
        /** Foreground millis that fall between 23:00 and 06:00. */
        val nightMillisByPackage: Map<String, Long>,
        /** Times each app came to the foreground. */
        val opensByPackage: Map<String, Int>,
        /** Null when the platform cannot report unlocks (API < 28). */
        val unlockCount: Int?,
    )

    companion object {
        const val UNIQUE_PERIODIC_NAME = "device-usage-collection"
        const val UNIQUE_IMMEDIATE_NAME = "device-usage-collection-now"
        private const val FOREGROUND_CHANNEL_ID = "device_usage_collection"
        private const val FOREGROUND_NOTIFICATION_ID = 4202
        private const val MAX_ATTEMPTS = 3
        private const val MAX_BACKFILL_DAYS = 7L
        private const val MAX_APPS = 20
        private const val MIN_APP_MILLIS = 3 * 60_000L
        private const val MIN_GRAPH_MILLIS = 10 * 60_000L
        private const val MILLIS_PER_HOUR = 60 * 60 * 1000L
    }
}
