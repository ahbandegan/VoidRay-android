package ir.amirhesambandegan.voidray

import android.app.Application
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.di.allVoidRayModules
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class VoidRayApp : Application() {

    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidLogger(if (BuildConfig.DEBUG) Level.INFO else Level.ERROR)
            androidContext(this@VoidRayApp)
            modules(allVoidRayModules)
        }

        VoidRayLogger.i(
            "VoidRayApp",
            "Initialized VoidRay ${BuildConfig.VERSION_NAME} (flavor=${BuildConfig.ENGINE})",
        )
    }
}
