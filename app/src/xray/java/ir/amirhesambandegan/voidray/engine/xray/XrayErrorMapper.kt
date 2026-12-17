package ir.amirhesambandegan.voidray.engine.xray

import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger

object XrayErrorMapper {

    fun map(message: String?, cause: Throwable? = null): AppError.Engine {
        val clean = message?.trim().orEmpty()
        val sanitized = if (clean.isNotEmpty()) {
            VoidRayLogger.sanitize(clean)
        } else {
            VoidRayLogger.sanitize(cause?.message.orEmpty()).ifBlank { "Xray engine error" }
        }
        return AppError.Engine(
            message = sanitized,
            engineName = "xray",
            cause = cause,
        )
    }
}
