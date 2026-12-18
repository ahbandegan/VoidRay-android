package ir.amirhesambandegan.voidray.di

import ir.amirhesambandegan.voidray.data.repository.ProfileRepositoryImpl
import ir.amirhesambandegan.voidray.data.repository.SettingsRepositoryImpl
import ir.amirhesambandegan.voidray.data.repository.SubscriptionRepositoryImpl
import ir.amirhesambandegan.voidray.data.repository.TrafficHistoryRepositoryImpl
import ir.amirhesambandegan.voidray.data.repository.VpnRepositoryImpl
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.domain.repository.SettingsRepository
import ir.amirhesambandegan.voidray.domain.repository.SubscriptionRepository
import ir.amirhesambandegan.voidray.domain.repository.TrafficHistoryRepository
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository
import ir.amirhesambandegan.voidray.engine.api.VpnEngineFactory
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val repositoryModule = module {
    single<ProfileRepository> {
        ProfileRepositoryImpl(
            dao = get(),
            mapper = get(),
            decoder = get(),
            engineFactory = get(),
        )
    }

    single<SubscriptionRepository> {
        SubscriptionRepositoryImpl(
            dao = get(),
            mapper = get(),
            fetcher = get(),
            decoder = get(),
            profileRepository = get(),
            engineFactory = get(),
        )
    }

    single<SettingsRepository> { SettingsRepositoryImpl(get()) }
    single<TrafficHistoryRepository> { TrafficHistoryRepositoryImpl(get()) }
    single<VpnRepository> {
        val factory: VpnEngineFactory = get()
        VpnRepositoryImpl(
            stateHolder = get(),
            serviceController = get(),
            profileRepository = get(),
            engineFactory = factory,
            latencyTester = get(),
            settingsRepository = get(),
            realDelayTester = factory.createRealDelayTester(androidContext()),
        )
    }
}
