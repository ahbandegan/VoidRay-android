package ir.amirhesambandegan.voidray.engine.api

sealed interface EngineState {
    data object Idle : EngineState
    data object Starting : EngineState
    data object Running : EngineState
    data object Stopping : EngineState
    data class Error(
        val message: String,
        val cause: Throwable? = null,
    ) : EngineState
}
