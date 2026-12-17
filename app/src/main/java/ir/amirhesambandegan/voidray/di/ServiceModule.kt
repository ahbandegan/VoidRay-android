package ir.amirhesambandegan.voidray.di

import ir.amirhesambandegan.voidray.services.VpnConfigFileImporter
import ir.amirhesambandegan.voidray.services.VpnConnectionManager
import ir.amirhesambandegan.voidray.services.VpnPermissionManager
import ir.amirhesambandegan.voidray.services.VpnServiceController
import ir.amirhesambandegan.voidray.services.VpnStateHolder
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val serviceModule = module {
    single { VpnStateHolder() }
    single { VpnPermissionManager(androidContext()) }
    single { VpnServiceController(androidContext(), get()) }
    single { VpnConnectionManager(get(), get()) }
    single { VpnConfigFileImporter(androidContext(), get()) }
}
