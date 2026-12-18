package ir.amirhesambandegan.voidray

import android.app.Application
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.di.allVoidRayModules
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.services.VoidRaySystemUiSync
import ir.amirhesambandegan.voidray.services.VpnStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class VoidRayApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidLogger(if (BuildConfig.DEBUG) Level.INFO else Level.ERROR)
            androidContext(this@VoidRayApp)
            modules(allVoidRayModules)
        }

        observeSystemUiSync()

        VoidRayLogger.i(
            "VoidRayApp",
            "Initialized VoidRay ${BuildConfig.VERSION_NAME} (flavor=${BuildConfig.ENGINE})",
        )
    }

    private fun observeSystemUiSync() {
        val stateHolder: VpnStateHolder = get()
        val profileRepository: ProfileRepository = get()
        appScope.launch {
            combine(
                stateHolder.connectionState,
                profileRepository.observeSelectedProfile(),
            ) { state, profile ->
                Triple(state, profile?.id, profile?.latencyMs) to profile?.name
            }.distinctUntilChanged().collect {
                VoidRaySystemUiSync.refreshAll(this@VoidRayApp)
            }
        }
    }
}
