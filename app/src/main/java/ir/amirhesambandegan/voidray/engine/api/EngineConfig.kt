package ir.amirhesambandegan.voidray.engine.api

import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.ServerProfile

data class EngineConfig(
    val profile: ServerProfile,
    val settings: AppSettings,
    val workingDir: String,
    val cacheDir: String,
    val assetDir: String,
    val appPackageName: String,
)
