package com.mnemosyne.core.data.mapper

import com.mnemosyne.core.database.entity.AttachmentEntity
import com.mnemosyne.core.database.entity.BeliefEntity
import com.mnemosyne.core.database.entity.CheckInEntity
import com.mnemosyne.core.database.entity.ConceptEntity
import com.mnemosyne.core.database.entity.DailySummaryEntity
import com.mnemosyne.core.database.entity.EmbeddingReferenceEntity
import com.mnemosyne.core.database.entity.EntityAliasEntity
import com.mnemosyne.core.database.entity.EntryAssetEntity
import com.mnemosyne.core.database.entity.EventEntity
import com.mnemosyne.core.database.entity.GraphEdgeEntity
import com.mnemosyne.core.database.entity.GraphNodeEntity
import com.mnemosyne.core.database.entity.HypothesisEntity
import com.mnemosyne.core.database.entity.IdentityProfileEntity
import com.mnemosyne.core.database.entity.InsightEntity
import com.mnemosyne.core.database.entity.KnowledgeEntityEntity
import com.mnemosyne.core.database.entity.LifeEntryEntity
import com.mnemosyne.core.database.entity.LifeThemeEntity
import com.mnemosyne.core.database.entity.MemoryClusterEntity
import com.mnemosyne.core.database.entity.MetricEntity
import com.mnemosyne.core.database.entity.ObservationEntity
import com.mnemosyne.core.database.entity.PatternEntity
import com.mnemosyne.core.database.entity.PredictionEntity
import com.mnemosyne.core.database.entity.RelationshipEntity
import com.mnemosyne.core.database.entity.TagEntity
import com.mnemosyne.core.database.entity.TranscriptEntity
import com.mnemosyne.core.database.entity.UserEntity
import com.mnemosyne.core.database.relation.EntityWithMentions
import com.mnemosyne.core.database.relation.LifeEntryWithRelations
import com.mnemosyne.core.database.relation.MetricPointRow
import com.mnemosyne.core.domain.model.AliasSource
import com.mnemosyne.core.domain.model.AssetType
import com.mnemosyne.core.domain.model.Attachment
import com.mnemosyne.core.domain.model.Belief
import com.mnemosyne.core.domain.model.BeliefStatus
import com.mnemosyne.core.domain.model.CausalDirection
import com.mnemosyne.core.domain.model.CheckIn
import com.mnemosyne.core.domain.model.Concept
import com.mnemosyne.core.domain.model.DailySummary
import com.mnemosyne.core.domain.model.EmbeddingOwnerType
import com.mnemosyne.core.domain.model.EmbeddingReference
import com.mnemosyne.core.domain.model.EntityAlias
import com.mnemosyne.core.domain.model.EntityMentionCount
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.EntryAsset
import com.mnemosyne.core.domain.model.EntryKind
import com.mnemosyne.core.domain.model.Event
import com.mnemosyne.core.domain.model.EventType
import com.mnemosyne.core.domain.model.GraphEdge
import com.mnemosyne.core.domain.model.GraphNode
import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.HypothesisStatus
import com.mnemosyne.core.domain.model.IdentityProfile
import com.mnemosyne.core.domain.model.Insight
import com.mnemosyne.core.domain.model.InsightKind
import com.mnemosyne.core.domain.model.InsightSource
import com.mnemosyne.core.domain.model.InsightStatus
import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.model.LifeEntryDetails
import com.mnemosyne.core.domain.model.LifeTheme
import com.mnemosyne.core.domain.model.MemoryCluster
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.model.MetricPoint
import com.mnemosyne.core.domain.model.Observation
import com.mnemosyne.core.domain.model.Pattern
import com.mnemosyne.core.domain.model.Prediction
import com.mnemosyne.core.domain.model.PredictionComparator
import com.mnemosyne.core.domain.model.PredictionStatus
import com.mnemosyne.core.domain.model.ProcessingState
import com.mnemosyne.core.domain.model.RelationType
import com.mnemosyne.core.domain.model.Relationship
import com.mnemosyne.core.domain.model.Tag
import com.mnemosyne.core.domain.model.TimelineEntry
import com.mnemosyne.core.domain.model.Transcript
import com.mnemosyne.core.domain.model.User

// region User

fun UserEntity.toDomain() = User(id, displayName, createdAt, rootNodeId)

fun User.toEntity() = UserEntity(id, displayName, createdAt, rootNodeId)

// endregion

// region LifeEntry

fun LifeEntryEntity.toDomain() = LifeEntry(
    id = id,
    userId = userId,
    kind = EntryKind.valueOf(kind),
    capturedAt = capturedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    rawText = rawText,
    summary = summary,
    processingState = ProcessingState.valueOf(processingState),
    isDeleted = isDeleted,
)

fun LifeEntry.toEntity() = LifeEntryEntity(
    id = id,
    userId = userId,
    kind = kind.name,
    capturedAt = capturedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    rawText = rawText,
    summary = summary,
    processingState = processingState.name,
    isDeleted = isDeleted,
)

fun EntryAssetEntity.toDomain() = EntryAsset(
    id = id,
    entryId = entryId,
    type = AssetType.valueOf(type),
    uri = uri,
    mimeType = mimeType,
    durationMillis = durationMillis,
    sizeBytes = sizeBytes,
    createdAt = createdAt,
)

fun EntryAsset.toEntity() = EntryAssetEntity(
    id = id,
    entryId = entryId,
    type = type.name,
    uri = uri,
    mimeType = mimeType,
    durationMillis = durationMillis,
    sizeBytes = sizeBytes,
    createdAt = createdAt,
)

fun TranscriptEntity.toDomain() = Transcript(id, entryId, text, language, confidence, engine, createdAt)

fun Transcript.toEntity() = TranscriptEntity(id, entryId, text, language, confidence, engine, createdAt)

fun AttachmentEntity.toDomain() = Attachment(id, entryId, uri, mimeType, label, sizeBytes, createdAt)

fun Attachment.toEntity() = AttachmentEntity(id, entryId, uri, mimeType, label, sizeBytes, createdAt)

fun CheckInEntity.toDomain() = CheckIn(id, entryId, mood, moodValence, energy, note, createdAt)

fun CheckIn.toEntity() = CheckInEntity(id, entryId, mood, moodValence, energy, note, createdAt)

// endregion

// region Knowledge graph

fun KnowledgeEntityEntity.toDomain() = KnowledgeEntity(
    id = id,
    type = EntityType(type),
    name = name,
    canonicalKey = canonicalKey,
    firstSeenAt = firstSeenAt,
    lastSeenAt = lastSeenAt,
    mentionCount = mentionCount,
    properties = properties,
    isArchived = isArchived,
)

fun KnowledgeEntity.toEntity() = KnowledgeEntityEntity(
    id = id,
    type = type.value,
    name = name,
    canonicalKey = canonicalKey,
    firstSeenAt = firstSeenAt,
    lastSeenAt = lastSeenAt,
    mentionCount = mentionCount,
    properties = properties,
    isArchived = isArchived,
)

fun EntityAliasEntity.toDomain() = EntityAlias(
    id = id,
    entityId = entityId,
    alias = alias,
    aliasKey = aliasKey,
    source = AliasSource.valueOf(source),
    createdAt = createdAt,
)

fun EntityAlias.toEntity() = EntityAliasEntity(
    id = id,
    entityId = entityId,
    alias = alias,
    aliasKey = aliasKey,
    source = source.name,
    createdAt = createdAt,
)

fun RelationshipEntity.toDomain() = Relationship(
    id = id,
    sourceEntityId = sourceEntityId,
    targetEntityId = targetEntityId,
    type = RelationType(type),
    entryId = entryId,
    strength = strength,
    observationCount = observationCount,
    firstObservedAt = firstObservedAt,
    lastObservedAt = lastObservedAt,
    properties = properties,
)

fun Relationship.toEntity() = RelationshipEntity(
    id = id,
    sourceEntityId = sourceEntityId,
    targetEntityId = targetEntityId,
    type = type.value,
    entryId = entryId,
    strength = strength,
    observationCount = observationCount,
    firstObservedAt = firstObservedAt,
    lastObservedAt = lastObservedAt,
    properties = properties,
)

fun EventEntity.toDomain() = Event(
    id = id,
    entryId = entryId,
    type = EventType(type),
    title = title,
    description = description,
    startedAt = startedAt,
    endedAt = endedAt,
    durationMinutes = durationMinutes,
    properties = properties,
    createdAt = createdAt,
)

fun Event.toEntity() = EventEntity(
    id = id,
    entryId = entryId,
    type = type.value,
    title = title,
    description = description,
    startedAt = startedAt,
    endedAt = endedAt,
    durationMinutes = durationMinutes,
    properties = properties,
    createdAt = createdAt,
)

fun TagEntity.toDomain() = Tag(id, name, color, createdAt)

fun EntityWithMentions.toDomain() = EntityMentionCount(entity.toDomain(), mentions)

// endregion

// region Insights

fun InsightEntity.toDomain() = Insight(
    id = id,
    kind = InsightKind.valueOf(kind),
    title = title,
    body = body,
    confidence = confidence,
    source = InsightSource.valueOf(source),
    status = InsightStatus.valueOf(status),
    createdAt = createdAt,
    periodStart = periodStart,
    periodEnd = periodEnd,
    relatedEntityIds = relatedEntityIds,
    relatedEntryIds = relatedEntryIds,
)

fun Insight.toEntity() = InsightEntity(
    id = id,
    kind = kind.name,
    title = title,
    body = body,
    confidence = confidence,
    source = source.name,
    status = status.name,
    createdAt = createdAt,
    periodStart = periodStart,
    periodEnd = periodEnd,
    relatedEntityIds = relatedEntityIds,
    relatedEntryIds = relatedEntryIds,
)

fun PatternEntity.toDomain() = Pattern(id, name, description, supportCount, firstSeenAt, lastSeenAt, entityIds, metricKey)

fun Pattern.toEntity() = PatternEntity(id, name, description, supportCount, firstSeenAt, lastSeenAt, entityIds, metricKey)

fun HypothesisEntity.toDomain() = Hypothesis(
    id, statement, rationale, confidence, HypothesisStatus.valueOf(status), evidenceEntryIds, createdAt, updatedAt,
    driverMetricKey, outcomeMetricKey, lagDays,
    direction?.let { CausalDirection.valueOf(it) },
    supportCount, contradictionCount, lastEvaluatedAt,
)

fun Hypothesis.toEntity() = HypothesisEntity(
    id, statement, rationale, confidence, status.name, evidenceEntryIds, createdAt, updatedAt,
    driverMetricKey, outcomeMetricKey, lagDays, direction?.name,
    supportCount, contradictionCount, lastEvaluatedAt,
)

fun Observation.toEntity() = ObservationEntity(id, statement, createdAt, entryIds, entityIds)

fun ObservationEntity.toDomain() = Observation(id, statement, createdAt, entryIds, entityIds)

fun PredictionEntity.toDomain() = Prediction(
    id = id,
    hypothesisId = hypothesisId,
    statement = statement,
    metricKey = metricKey,
    comparator = comparator?.let { PredictionComparator.valueOf(it) },
    threshold = threshold,
    conditionMetricKey = conditionMetricKey,
    conditionComparator = conditionComparator?.let { PredictionComparator.valueOf(it) },
    conditionThreshold = conditionThreshold,
    lagDays = lagDays,
    windowStartAt = windowStartAt,
    windowEndAt = windowEndAt,
    confidence = confidence,
    status = PredictionStatus.valueOf(status),
    createdAt = createdAt,
    verifiedAt = verifiedAt,
    outcomeNote = outcomeNote,
)

fun Prediction.toEntity() = PredictionEntity(
    id = id,
    hypothesisId = hypothesisId,
    statement = statement,
    metricKey = metricKey,
    comparator = comparator?.name,
    threshold = threshold,
    conditionMetricKey = conditionMetricKey,
    conditionComparator = conditionComparator?.name,
    conditionThreshold = conditionThreshold,
    lagDays = lagDays,
    windowStartAt = windowStartAt,
    windowEndAt = windowEndAt,
    confidence = confidence,
    status = status.name,
    createdAt = createdAt,
    verifiedAt = verifiedAt,
    outcomeNote = outcomeNote,
)

// endregion

// region Metrics & summaries

fun MetricEntity.toDomain() = Metric(id, MetricKey(key), value, unit, recordedAt, sourceEntryId, properties)

fun Metric.toEntity() = MetricEntity(id, key.value, value, unit, recordedAt, sourceEntryId, properties)

fun MetricPointRow.toDomain() = MetricPoint(recordedAt, value)

fun DailySummaryEntity.toDomain() = DailySummary(
    id, epochDay, summaryText, entryCount, dominantMood, moodValenceAvg, highlights, createdAt, updatedAt,
)

fun DailySummary.toEntity() = DailySummaryEntity(
    id, epochDay, summaryText, entryCount, dominantMood, moodValenceAvg, highlights, createdAt, updatedAt,
)

// endregion

// region Graph

fun GraphNodeEntity.toDomain() = GraphNode(id, entityId, label, type, weight, properties)

fun GraphNode.toEntity() = GraphNodeEntity(id, entityId, label, type, weight, properties)

fun GraphEdgeEntity.toDomain() = GraphEdge(id, sourceNodeId, targetNodeId, type, weight, properties)

fun GraphEdge.toEntity() = GraphEdgeEntity(id, sourceNodeId, targetNodeId, type, weight, properties)

fun EmbeddingReferenceEntity.toDomain() = EmbeddingReference(
    id, ownerId, EmbeddingOwnerType.valueOf(ownerType), model, dimensions, vectorUri, createdAt,
)

fun EmbeddingReference.toEntity() = EmbeddingReferenceEntity(
    id, ownerId, ownerType.name, model, dimensions, vectorUri, createdAt,
)

// endregion

// region Identity

fun IdentityProfileEntity.toDomain() = IdentityProfile(id, userId, narrative, coreValues, updatedAt)

fun IdentityProfile.toEntity() = IdentityProfileEntity(id, userId, narrative, coreValues, updatedAt)

fun BeliefEntity.toDomain() = Belief(
    id, statement, category, confidence, BeliefStatus.valueOf(status), firstExpressedAt, lastExpressedAt,
)

fun Belief.toEntity() = BeliefEntity(
    id, statement, category, confidence, status.name, firstExpressedAt, lastExpressedAt,
)

fun LifeThemeEntity.toDomain() = LifeTheme(id, name, description, salience, firstSeenAt, lastSeenAt, entityIds)

fun LifeTheme.toEntity() = LifeThemeEntity(id, name, description, salience, firstSeenAt, lastSeenAt, entityIds)

fun MemoryClusterEntity.toDomain() = MemoryCluster(id, label, description, entryIds, themeId, embeddingId, createdAt, updatedAt)

fun MemoryCluster.toEntity() = MemoryClusterEntity(id, label, description, entryIds, themeId, embeddingId, createdAt, updatedAt)

fun ConceptEntity.toDomain() = Concept(id, name, definition, salience, relatedEntityIds, createdAt)

fun Concept.toEntity() = ConceptEntity(id, name, definition, salience, relatedEntityIds, createdAt)

// endregion

// region Aggregates

fun LifeEntryWithRelations.toTimelineEntry() = TimelineEntry(
    entry = entry.toDomain(),
    tags = tags.map { it.toDomain() },
    entities = entities.map { it.toDomain() },
    events = events.map { it.toDomain() },
    checkIn = checkIns.firstOrNull()?.toDomain(),
    hasAudio = assets.any { it.type == AssetType.AUDIO.name },
)

fun LifeEntryWithRelations.toDetails(
    relationships: List<Relationship>,
    insights: List<Insight>,
) = LifeEntryDetails(
    entry = entry.toDomain(),
    transcript = transcripts.firstOrNull()?.toDomain(),
    assets = assets.map { it.toDomain() },
    attachments = attachments.map { it.toDomain() },
    events = events.map { it.toDomain() },
    entities = entities.map { it.toDomain() },
    relationships = relationships,
    insights = insights,
    tags = tags.map { it.toDomain() },
    checkIn = checkIns.firstOrNull()?.toDomain(),
)

// endregion
