package ir.amirhesambandegan.voidray.engine.singbox

import io.nekohasekai.libbox.Libbox
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.data.mapper.UniversalConfigBuilder
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.engine.api.EngineConfig

class SingBoxConfigMapper(
    private val configBuilder: UniversalConfigBuilder,
) {

    fun mapToSingBoxJson(config: EngineConfig): AppResult<String> {
        return configBuilder.buildSingBoxJson(
            profile = config.profile,
            settings = config.settings,
            appPackageName = config.appPackageName,
        )
    }

    fun validateWithCore(configJson: String): AppResult<Unit> {
        return try {
            Libbox.checkConfig(configJson)
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Failure(SingBoxErrorMapper.map(t, "Invalid sing-box configuration"))
        }
    }

    fun buildAndValidate(
        profile: ServerProfile,
        settings: AppSettings,
        appPackageName: String,
    ): AppResult<String> {
        val built = configBuilder.buildSingBoxJson(profile, settings, appPackageName)
        val json = built.getOrNull() ?: return built
        return when (val check = validateWithCore(json)) {
            is AppResult.Success -> AppResult.Success(json)
            is AppResult.Failure -> check
        }
    }
}
