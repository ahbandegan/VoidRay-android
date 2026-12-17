package ir.amirhesambandegan.voidray.core.common

/**
 * Typed domain/application error hierarchy for VoidRay.
 */
sealed interface AppError {
    val message: String
    val cause: Throwable?
        get() = null

    data class Validation(
        override val message: String,
        override val cause: Throwable? = null,
    ) : AppError

    data class Parse(
        override val message: String,
        override val cause: Throwable? = null,
    ) : AppError

    data class Network(
        override val message: String,
        val httpCode: Int? = null,
        override val cause: Throwable? = null,
    ) : AppError

    data class Permission(
        override val message: String,
        override val cause: Throwable? = null,
    ) : AppError

    data class Engine(
        override val message: String,
        val engineName: String? = null,
        override val cause: Throwable? = null,
    ) : AppError

    data class UnsupportedEngine(
        override val message: String,
        val requestedEngine: String,
        val activeFlavorEngine: String,
    ) : AppError

    data class Storage(
        override val message: String,
        override val cause: Throwable? = null,
    ) : AppError

    data class Crypto(
        override val message: String,
        override val cause: Throwable? = null,
    ) : AppError

    data class Unknown(
        override val message: String,
        override val cause: Throwable? = null,
    ) : AppError
}
