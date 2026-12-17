package ir.amirhesambandegan.voidray.engine.singbox

import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger

object SingBoxErrorMapper {

    fun map(throwable: Throwable, fallbackMessage: String = "sing-box engine error"): AppError.Engine {
        val raw = throwable.message?.trim().orEmpty()
        val sanitized = if (raw.isNotEmpty()) VoidRayLogger.sanitize(raw) else fallbackMessage
        return AppError.Engine(
            message = sanitized,
            engineName = "sing-box",
            cause = throwable,
        )
    }
}
