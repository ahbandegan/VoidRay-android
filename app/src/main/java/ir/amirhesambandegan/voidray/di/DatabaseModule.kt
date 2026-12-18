package ir.amirhesambandegan.voidray.di

import androidx.room3.Room
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.data.local.database.VoidRayDatabase
import ir.amirhesambandegan.voidray.data.local.preferences.FavoriteProfilesStore
import ir.amirhesambandegan.voidray.data.local.preferences.SettingsDataStore
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val databaseModule = module {
    single<VoidRayDatabase> {
        Room.databaseBuilder(
            context = androidContext(),
            klass = VoidRayDatabase::class.java,
            name = Constants.DATABASE_NAME,
        )
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    single { get<VoidRayDatabase>().serverProfileDao() }
    single { get<VoidRayDatabase>().subscriptionDao() }
    single { get<VoidRayDatabase>().trafficRecordDao() }
    single { SettingsDataStore(androidContext()) }
    single { FavoriteProfilesStore(androidContext()) }
}
