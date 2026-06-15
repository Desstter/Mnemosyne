package com.mnemosyne.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.mnemosyne.core.database.dao.AttachmentDao
import com.mnemosyne.core.database.dao.CheckInDao
import com.mnemosyne.core.database.dao.EmbeddingDao
import com.mnemosyne.core.database.dao.EntityAliasDao
import com.mnemosyne.core.database.dao.EntityDao
import com.mnemosyne.core.database.dao.EntryAssetDao
import com.mnemosyne.core.database.dao.EventDao
import com.mnemosyne.core.database.dao.GraphDao
import com.mnemosyne.core.database.dao.IdentityDao
import com.mnemosyne.core.database.dao.InsightDao
import com.mnemosyne.core.database.dao.LifeEntryDao
import com.mnemosyne.core.database.dao.MetricDao
import com.mnemosyne.core.database.dao.RelationshipDao
import com.mnemosyne.core.database.dao.SummaryDao
import com.mnemosyne.core.database.dao.TagDao
import com.mnemosyne.core.database.dao.TranscriptDao
import com.mnemosyne.core.database.dao.UserDao
import com.mnemosyne.core.database.entity.AttachmentEntity
import com.mnemosyne.core.database.entity.BeliefEntity
import com.mnemosyne.core.database.entity.CheckInEntity
import com.mnemosyne.core.database.entity.ConceptEntity
import com.mnemosyne.core.database.entity.DailySummaryEntity
import com.mnemosyne.core.database.entity.EmbeddingReferenceEntity
import com.mnemosyne.core.database.entity.EntityAliasEntity
import com.mnemosyne.core.database.entity.EntryAssetEntity
import com.mnemosyne.core.database.entity.EntryEntityCrossRef
import com.mnemosyne.core.database.entity.EntryTagCrossRef
import com.mnemosyne.core.database.entity.EventEntity
import com.mnemosyne.core.database.entity.GraphEdgeEntity
import com.mnemosyne.core.database.entity.GraphNodeEntity
import com.mnemosyne.core.database.entity.HypothesisEntity
import com.mnemosyne.core.database.entity.IdentityProfileEntity
import com.mnemosyne.core.database.entity.InsightEntity
import com.mnemosyne.core.database.entity.InsightEntryCrossRef
import com.mnemosyne.core.database.entity.KnowledgeEntityEntity
import com.mnemosyne.core.database.entity.LifeEntryEntity
import com.mnemosyne.core.database.entity.LifeEntryFtsEntity
import com.mnemosyne.core.database.entity.LifeThemeEntity
import com.mnemosyne.core.database.entity.MemoryClusterEntity
import com.mnemosyne.core.database.entity.MetricEntity
import com.mnemosyne.core.database.entity.ObservationEntity
import com.mnemosyne.core.database.entity.PatternEntity
import com.mnemosyne.core.database.entity.PredictionEntity
import com.mnemosyne.core.database.entity.RelationshipEntity
import com.mnemosyne.core.database.entity.RelationshipObservationEntity
import com.mnemosyne.core.database.entity.TagEntity
import com.mnemosyne.core.database.entity.TranscriptEntity
import com.mnemosyne.core.database.entity.UserEntity

@Database(
    entities = [
        UserEntity::class,
        LifeEntryEntity::class,
        LifeEntryFtsEntity::class,
        EntryAssetEntity::class,
        TranscriptEntity::class,
        AttachmentEntity::class,
        CheckInEntity::class,
        KnowledgeEntityEntity::class,
        EntityAliasEntity::class,
        RelationshipEntity::class,
        RelationshipObservationEntity::class,
        EventEntity::class,
        EntryEntityCrossRef::class,
        TagEntity::class,
        EntryTagCrossRef::class,
        InsightEntity::class,
        InsightEntryCrossRef::class,
        PatternEntity::class,
        HypothesisEntity::class,
        ObservationEntity::class,
        PredictionEntity::class,
        MetricEntity::class,
        DailySummaryEntity::class,
        GraphNodeEntity::class,
        GraphEdgeEntity::class,
        EmbeddingReferenceEntity::class,
        IdentityProfileEntity::class,
        BeliefEntity::class,
        LifeThemeEntity::class,
        MemoryClusterEntity::class,
        ConceptEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class MnemosyneDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun lifeEntryDao(): LifeEntryDao
    abstract fun entryAssetDao(): EntryAssetDao
    abstract fun transcriptDao(): TranscriptDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun checkInDao(): CheckInDao
    abstract fun entityDao(): EntityDao
    abstract fun entityAliasDao(): EntityAliasDao
    abstract fun relationshipDao(): RelationshipDao
    abstract fun eventDao(): EventDao
    abstract fun tagDao(): TagDao
    abstract fun insightDao(): InsightDao
    abstract fun metricDao(): MetricDao
    abstract fun summaryDao(): SummaryDao
    abstract fun graphDao(): GraphDao
    abstract fun embeddingDao(): EmbeddingDao
    abstract fun identityDao(): IdentityDao

    companion object {
        const val NAME = "mnemosyne.db"
    }
}
