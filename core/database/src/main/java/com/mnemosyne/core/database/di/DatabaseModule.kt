package com.mnemosyne.core.database.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mnemosyne.core.database.MnemosyneDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    /** v2: alias de entidades (resolución "Mari" → "Marilyn"). */
    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `entity_aliases` (" +
                    "`id` TEXT NOT NULL, " +
                    "`entityId` TEXT NOT NULL, " +
                    "`alias` TEXT NOT NULL, " +
                    "`aliasKey` TEXT NOT NULL, " +
                    "`source` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_entity_aliases_entityId` ON `entity_aliases` (`entityId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_entity_aliases_aliasKey` ON `entity_aliases` (`aliasKey`)")
        }
    }

    /** v3: provenance per entry of each relationship, so deleting an entry can cascade. */
    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `relationship_observations` (" +
                    "`relationshipId` TEXT NOT NULL, " +
                    "`entryId` TEXT NOT NULL, " +
                    "`observedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`relationshipId`, `entryId`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_relationship_observations_entryId` " +
                    "ON `relationship_observations` (`entryId`)",
            )
            // Backfill with the only provenance the old schema kept (its last
            // observing entry), so pre-existing edges also die with it.
            db.execSQL(
                "INSERT OR IGNORE INTO relationship_observations (relationshipId, entryId, observedAt) " +
                    "SELECT id, entryId, lastObservedAt FROM relationships WHERE entryId IS NOT NULL",
            )
        }
    }

    /** v4: motor de inferencia — hipótesis causales estructuradas y predicciones falsables. */
    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE hypotheses ADD COLUMN driverMetricKey TEXT")
            db.execSQL("ALTER TABLE hypotheses ADD COLUMN outcomeMetricKey TEXT")
            db.execSQL("ALTER TABLE hypotheses ADD COLUMN lagDays INTEGER")
            db.execSQL("ALTER TABLE hypotheses ADD COLUMN direction TEXT")
            db.execSQL("ALTER TABLE hypotheses ADD COLUMN supportCount INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE hypotheses ADD COLUMN contradictionCount INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE hypotheses ADD COLUMN lastEvaluatedAt INTEGER")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `predictions` (" +
                    "`id` TEXT NOT NULL, " +
                    "`hypothesisId` TEXT, " +
                    "`statement` TEXT NOT NULL, " +
                    "`metricKey` TEXT, " +
                    "`comparator` TEXT, " +
                    "`threshold` REAL, " +
                    "`conditionMetricKey` TEXT, " +
                    "`conditionComparator` TEXT, " +
                    "`conditionThreshold` REAL, " +
                    "`lagDays` INTEGER NOT NULL, " +
                    "`windowStartAt` INTEGER NOT NULL, " +
                    "`windowEndAt` INTEGER NOT NULL, " +
                    "`confidence` REAL NOT NULL, " +
                    "`status` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`verifiedAt` INTEGER, " +
                    "`outcomeNote` TEXT, " +
                    "PRIMARY KEY(`id`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_predictions_status` ON `predictions` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_predictions_hypothesisId` ON `predictions` (`hypothesisId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_predictions_windowEndAt` ON `predictions` (`windowEndAt`)")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MnemosyneDatabase =
        Room.databaseBuilder(context, MnemosyneDatabase::class.java, MnemosyneDatabase.NAME)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()

    @Provides fun provideUserDao(db: MnemosyneDatabase) = db.userDao()
    @Provides fun provideLifeEntryDao(db: MnemosyneDatabase) = db.lifeEntryDao()
    @Provides fun provideEntryAssetDao(db: MnemosyneDatabase) = db.entryAssetDao()
    @Provides fun provideTranscriptDao(db: MnemosyneDatabase) = db.transcriptDao()
    @Provides fun provideAttachmentDao(db: MnemosyneDatabase) = db.attachmentDao()
    @Provides fun provideCheckInDao(db: MnemosyneDatabase) = db.checkInDao()
    @Provides fun provideEntityDao(db: MnemosyneDatabase) = db.entityDao()
    @Provides fun provideEntityAliasDao(db: MnemosyneDatabase) = db.entityAliasDao()
    @Provides fun provideRelationshipDao(db: MnemosyneDatabase) = db.relationshipDao()
    @Provides fun provideEventDao(db: MnemosyneDatabase) = db.eventDao()
    @Provides fun provideTagDao(db: MnemosyneDatabase) = db.tagDao()
    @Provides fun provideInsightDao(db: MnemosyneDatabase) = db.insightDao()
    @Provides fun provideMetricDao(db: MnemosyneDatabase) = db.metricDao()
    @Provides fun provideSummaryDao(db: MnemosyneDatabase) = db.summaryDao()
    @Provides fun provideGraphDao(db: MnemosyneDatabase) = db.graphDao()
    @Provides fun provideEmbeddingDao(db: MnemosyneDatabase) = db.embeddingDao()
    @Provides fun provideIdentityDao(db: MnemosyneDatabase) = db.identityDao()
}
