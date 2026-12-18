package ir.amirhesambandegan.voidray.di

import ir.amirhesambandegan.voidray.domain.usecase.ConnectVpnUseCase
import ir.amirhesambandegan.voidray.domain.usecase.DeleteProfileUseCase
import ir.amirhesambandegan.voidray.domain.usecase.DisconnectVpnUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ExportProfileUseCase
import ir.amirhesambandegan.voidray.domain.usecase.GetProfilesUseCase
import ir.amirhesambandegan.voidray.domain.usecase.GetTrafficHistoryUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ImportProfileUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ManageSettingsUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ManageSubscriptionUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ObserveVpnLogsUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ObserveVpnStateUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ObserveVpnStatisticsUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ReconnectVpnUseCase
import ir.amirhesambandegan.voidray.domain.usecase.SelectProfileUseCase
import ir.amirhesambandegan.voidray.domain.usecase.TestProfileLatencyUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ToggleVpnUseCase
import ir.amirhesambandegan.voidray.domain.usecase.UpdateProfileUseCase
import org.koin.dsl.module

val useCaseModule = module {
    factory { ConnectVpnUseCase(get()) }
    factory { DisconnectVpnUseCase(get()) }
    factory { ToggleVpnUseCase(get()) }
    factory { ReconnectVpnUseCase(get()) }
    factory { ObserveVpnStateUseCase(get()) }
    factory { ObserveVpnStatisticsUseCase(get()) }
    factory { ObserveVpnLogsUseCase(get()) }
    factory { GetTrafficHistoryUseCase(get()) }
    factory { GetProfilesUseCase(get()) }
    factory { SelectProfileUseCase(get(), get()) }
    factory { ImportProfileUseCase(get()) }
    factory { DeleteProfileUseCase(get(), get()) }
    factory { ExportProfileUseCase(get()) }
    factory { UpdateProfileUseCase(get()) }
    factory { TestProfileLatencyUseCase(get()) }
    factory { ManageSubscriptionUseCase(get()) }
    factory { ManageSettingsUseCase(get()) }
}

val allVoidRayModules = listOf(
    coreModule,
    databaseModule,
    engineModule,
    repositoryModule,
    serviceModule,
    useCaseModule,
    viewModelModule
)
