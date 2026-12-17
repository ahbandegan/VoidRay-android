package ir.amirhesambandegan.voidray.data.mapper

import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.onFailure
import ir.amirhesambandegan.voidray.core.security.SecureStorage
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.data.local.database.dao.TrafficSummaryProjection
import ir.amirhesambandegan.voidray.data.local.database.entity.ServerProfileEntity
import ir.amirhesambandegan.voidray.data.local.database.entity.SubscriptionEntity
import ir.amirhesambandegan.voidray.data.local.database.entity.TrafficRecordEntity
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.Subscription
import ir.amirhesambandegan.voidray.domain.model.TrafficRecord
import ir.amirhesambandegan.voidray.domain.model.TrafficSummary

/**
 * Transparently encrypts sensitive profile configs, URIs, and subscription URLs on write,
 * and decrypts them on read using [SecureStorage] (Android Keystore AES-256-GCM).
 */
class ProfileEntityMapper(
    private val secureStorage: SecureStorage,
) {

    fun toEntity(profile: ServerProfile): AppResult<ServerProfileEntity> {
        val encryptedConfig = secureStorage.encryptSensitive(profile.rawConfig)
            .getOrNull()
            ?: return AppResult.Failure(AppError.Crypto("Unable to encrypt profile configuration"))

        val encryptedUri = if (!profile.rawUri.isNullOrEmpty()) {
            secureStorage.encryptSensitive(profile.rawUri).getOrNull()
                ?: return AppResult.Failure(AppError.Crypto("Unable to encrypt profile URI"))
        } else {
            null
        }

        return AppResult.Success(
            ServerProfileEntity(
                id = profile.id,
                name = profile.name,
                protocol = profile.protocol,
                serverAddress = profile.serverAddress,
                serverPort = profile.serverPort,
                engineType = profile.engineType,
                rawUriEncrypted = encryptedUri,
                rawConfigEncrypted = encryptedConfig,
                subscriptionId = profile.subscriptionId,
                latencyMs = profile.latencyMs,
                isSelected = profile.isSelected,
                createdAt = profile.createdAt,
                updatedAt = profile.updatedAt,
            ),
        )
    }

    fun toDomain(entity: ServerProfileEntity): ServerProfile? {
        val decryptedConfig = secureStorage.decryptSensitive(entity.rawConfigEncrypted)
            .onFailure { VoidRayLogger.e("ProfileMapper", "Failed to decrypt profile config id=${entity.id}") }
            .getOrNull()
            ?: return null

        val decryptedUri = entity.rawUriEncrypted?.let { cipher ->
            secureStorage.decryptSensitive(cipher).getOrNull()
        }

        return ServerProfile(
            id = entity.id,
            name = entity.name,
            protocol = entity.protocol,
            serverAddress = entity.serverAddress,
            serverPort = entity.serverPort,
            engineType = entity.engineType,
            rawUri = decryptedUri,
            rawConfig = decryptedConfig,
            subscriptionId = entity.subscriptionId,
            latencyMs = entity.latencyMs,
            isSelected = entity.isSelected,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
        )
    }
}

class SubscriptionEntityMapper(
    private val secureStorage: SecureStorage,
) {

    fun toEntity(sub: Subscription): AppResult<SubscriptionEntity> {
        val encryptedUrl = secureStorage.encryptSensitive(sub.url)
            .getOrNull()
            ?: return AppResult.Failure(AppError.Crypto("Unable to encrypt subscription URL"))

        return AppResult.Success(
            SubscriptionEntity(
                id = sub.id,
                name = sub.name,
                urlEncrypted = encryptedUrl,
                autoUpdate = sub.autoUpdate,
                updateIntervalHours = sub.updateIntervalHours,
                lastUpdatedAt = sub.lastUpdatedAt,
                profileCount = sub.profileCount,
                uploadUsedBytes = sub.uploadUsedBytes,
                downloadUsedBytes = sub.downloadUsedBytes,
                totalBytes = sub.totalBytes,
                expireTimestamp = sub.expireTimestamp,
                createdAt = sub.createdAt,
            ),
        )
    }

    fun toDomain(entity: SubscriptionEntity): Subscription? {
        val decryptedUrl = secureStorage.decryptSensitive(entity.urlEncrypted)
            .onFailure { VoidRayLogger.e("SubscriptionMapper", "Failed to decrypt subscription id=${entity.id}") }
            .getOrNull()
            ?: return null

        return Subscription(
            id = entity.id,
            name = entity.name,
            url = decryptedUrl,
            autoUpdate = entity.autoUpdate,
            updateIntervalHours = entity.updateIntervalHours,
            lastUpdatedAt = entity.lastUpdatedAt,
            profileCount = entity.profileCount,
            uploadUsedBytes = entity.uploadUsedBytes,
            downloadUsedBytes = entity.downloadUsedBytes,
            totalBytes = entity.totalBytes,
            expireTimestamp = entity.expireTimestamp,
            createdAt = entity.createdAt,
        )
    }
}

object TrafficRecordMapper {

    fun toEntity(record: TrafficRecord): TrafficRecordEntity = TrafficRecordEntity(
        id = record.id,
        profileId = record.profileId,
        profileName = record.profileName,
        engineType = record.engineType,
        startedAtMs = record.startedAtMs,
        endedAtMs = record.endedAtMs,
        uploadBytes = record.uploadBytes,
        downloadBytes = record.downloadBytes,
    )

    fun toDomain(entity: TrafficRecordEntity): TrafficRecord = TrafficRecord(
        id = entity.id,
        profileId = entity.profileId,
        profileName = entity.profileName,
        engineType = entity.engineType,
        startedAtMs = entity.startedAtMs,
        endedAtMs = entity.endedAtMs,
        uploadBytes = entity.uploadBytes,
        downloadBytes = entity.downloadBytes,
    )

    fun toSummary(projection: TrafficSummaryProjection): TrafficSummary = TrafficSummary(
        totalUploadBytes = projection.totalUploadBytes,
        totalDownloadBytes = projection.totalDownloadBytes,
        sessionCount = projection.sessionCount,
    )
}
