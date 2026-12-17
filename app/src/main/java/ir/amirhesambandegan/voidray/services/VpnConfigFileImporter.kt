package ir.amirhesambandegan.voidray.services

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.domain.model.ImportResult
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Imports VPN config files (`.json`, `.txt`, `.conf`) safely through Android Storage Access Framework
 * without requesting broad external storage permissions.
 */
class VpnConfigFileImporter(
    private val context: Context,
    private val profileRepository: ProfileRepository,
) {

    suspend fun importFromUri(uri: Uri): AppResult<ImportResult> = withContext(Dispatchers.IO) {
        val content = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val text = reader.readText()
                if (text.length > MAX_CONFIG_FILE_CHARS) {
                    return@withContext AppResult.Failure(
                        AppError.Validation("Configuration file exceeds maximum supported size (2 MB)"),
                    )
                }
                text
            }
        }.getOrElse { t ->
            return@withContext AppResult.Failure(
                AppError.Storage("Failed to read selected file: ${t.message}", t),
            )
        }

        if (content.isNullOrBlank()) {
            return@withContext AppResult.Failure(AppError.Validation("Selected configuration file is empty"))
        }

        val displayName = resolveDisplayName(uri)
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }

        profileRepository.importFromText(
            rawText = content,
            subscriptionId = null,
            fallbackName = displayName,
        )
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else {
                        null
                    }
                }
        }.getOrNull()
    }

    companion object {
        private const val MAX_CONFIG_FILE_CHARS = 2 * 1024 * 1024
    }
}
