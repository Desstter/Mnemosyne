package com.mnemosyne.core.data.repository

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.data.mapper.toEntity
import com.mnemosyne.core.database.dao.EntityDao
import com.mnemosyne.core.database.dao.LifeEntryDao
import com.mnemosyne.core.database.dao.MetricDao
import com.mnemosyne.core.domain.model.AppUsageSummary
import com.mnemosyne.core.domain.model.DashboardSnapshot
import com.mnemosyne.core.domain.model.EntityMentionCount
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.model.MetricPoint
import com.mnemosyne.core.domain.repository.MetricsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

@Singleton
class DefaultMetricsRepository @Inject constructor(
    private val metricDao: MetricDao,
    private val lifeEntryDao: LifeEntryDao,
    private val entityDao: EntityDao,
    private val timeProvider: TimeProvider,
) : MetricsRepository {

    override suspend fun record(metric: Metric) {
        metricDao.insert(metric.toEntity())
    }

    override suspend fun recordAll(metrics: List<Metric>) {
        if (metrics.isEmpty()) return
        metricDao.insertAll(metrics.map { it.toEntity() })
    }

    override suspend fun getAll(since: Long): List<Metric> =
        metricDao.getAllSince(since).map { it.toDomain() }

    override suspend fun series(key: MetricKey, since: Long): List<MetricPoint> =
        metricDao.seriesSince(key.value, since).map { it.toDomain() }

    override fun observeDashboard(): Flow<DashboardSnapshot> {
        val weekAgo = timeProvider.nowMillis() - 7 * MILLIS_PER_DAY
        val twoWeeksAgo = timeProvider.nowMillis() - 14 * MILLIS_PER_DAY

        val counts = combine(
            lifeEntryDao.observeActiveCount(),
            lifeEntryDao.observeCountSince(weekAgo),
        ) { total, week -> total to week }

        val averages = combine(
            metricDao.observeAvgSince(MetricKey.MOOD_VALENCE.value, weekAgo),
            metricDao.observeAvgSince(MetricKey.ENERGY_LEVEL.value, weekAgo),
            metricDao.observeAvgSince(MetricKey.SLEEP_HOURS.value, weekAgo),
        ) { mood, energy, sleep -> Triple(mood, energy, sleep) }

        val sums = combine(
            metricDao.observeSumSince(MetricKey.SOCIAL_MINUTES.value, weekAgo),
            metricDao.observeSumSince(MetricKey.LEISURE_MINUTES.value, weekAgo),
            metricDao.observeSumSince(MetricKey.WORKOUT_MINUTES.value, weekAgo),
            metricDao.observeSumSince(MetricKey.SCREEN_TIME_MINUTES.value, weekAgo),
            metricDao.observeSumSince(MetricKey.PHONE_UNLOCKS.value, weekAgo),
        ) { social, leisure, workout, screenTime, unlocks ->
            Sums(social ?: 0.0, leisure ?: 0.0, workout ?: 0.0, screenTime ?: 0.0, unlocks ?: 0.0)
        }

        val phone = combine(
            metricDao.observeSumSince(MetricKey.NIGHT_SCREEN_TIME_MINUTES.value, weekAgo),
            metricDao.observeByKeySince(MetricKey.APP_USAGE_MINUTES.value, weekAgo),
            metricDao.observeByKeySince(MetricKey.APP_OPENS.value, weekAgo),
        ) { night, appMinutes, appOpens ->
            PhoneUsage(night ?: 0.0, topApps(appMinutes, appOpens))
        }

        val sumsAndPhone = combine(sums, phone) { s, p -> s to p }

        val tops = combine(
            entityDao.observeTopMentioned(EntityType.PERSON.value, TOP_LIMIT).toMentionCounts(),
            entityDao.observeTopMentioned(EntityType.LOCATION.value, TOP_LIMIT).toMentionCounts(),
            entityDao.observeTopMentioned(EntityType.TOPIC.value, TOP_LIMIT).toMentionCounts(),
        ) { people, places, themes -> Triple(people, places, themes) }

        val moodSeries = metricDao.observeSeriesSince(MetricKey.MOOD_VALENCE.value, twoWeeksAgo)
            .map { rows -> rows.map { it.toDomain() } }

        return combine(counts, averages, sumsAndPhone, tops, moodSeries) { c, avg, (sum, phoneUsage), top, series ->
            DashboardSnapshot(
                totalEntries = c.first,
                entriesLast7Days = c.second,
                avgMoodValence7d = avg.first,
                avgEnergy7d = avg.second,
                avgSleepHours7d = avg.third,
                socialMinutes7d = sum.social,
                leisureMinutes7d = sum.leisure,
                workoutMinutes7d = sum.workout,
                screenTimeMinutes7d = sum.screenTime,
                phoneUnlocks7d = sum.unlocks,
                nightScreenMinutes7d = phoneUsage.nightMinutes,
                topApps = phoneUsage.topApps,
                topPeople = top.first,
                topPlaces = top.second,
                topThemes = top.third,
                moodSeries = series,
            )
        }
    }

    /** Aggregates the per-day app metrics into a 7-day ranking by minutes. */
    private fun topApps(
        appMinutes: List<com.mnemosyne.core.database.entity.MetricEntity>,
        appOpens: List<com.mnemosyne.core.database.entity.MetricEntity>,
    ): List<AppUsageSummary> {
        val opensByApp = appOpens
            .groupBy { it.properties["appName"].orEmpty() }
            .mapValues { (_, rows) -> rows.sumOf { it.value } }
        return appMinutes
            .filter { it.properties["appName"] != null }
            .groupBy { it.properties.getValue("appName") }
            .map { (appName, rows) ->
                AppUsageSummary(
                    appName = appName,
                    category = rows.last().properties["category"] ?: "otras apps",
                    minutes = rows.sumOf { it.value },
                    opens = opensByApp[appName] ?: 0.0,
                )
            }
            .sortedByDescending { it.minutes }
            .take(TOP_APP_LIMIT)
    }

    private fun Flow<List<com.mnemosyne.core.database.relation.EntityWithMentions>>.toMentionCounts():
        Flow<List<EntityMentionCount>> = map { list -> list.map { it.toDomain() } }

    private data class Sums(
        val social: Double,
        val leisure: Double,
        val workout: Double,
        val screenTime: Double,
        val unlocks: Double,
    )

    private data class PhoneUsage(
        val nightMinutes: Double,
        val topApps: List<AppUsageSummary>,
    )

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
        const val TOP_LIMIT = 5
        const val TOP_APP_LIMIT = 8
    }
}
