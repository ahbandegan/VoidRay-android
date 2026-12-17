package ir.amirhesambandegan.voidray.di

import ir.amirhesambandegan.voidray.core.security.AndroidKeystoreEncryptionUtils
import ir.amirhesambandegan.voidray.core.security.AndroidSecureStorage
import ir.amirhesambandegan.voidray.core.security.CryptoEngine
import ir.amirhesambandegan.voidray.core.security.SecureStorage
import ir.amirhesambandegan.voidray.core.util.NetworkUtils
import ir.amirhesambandegan.voidray.platform.AndroidVpnPlatform
import ir.amirhesambandegan.voidray.platform.DeviceInfoProvider
import kotlinx.serialization.json.Json
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val coreModule = module {
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
            prettyPrint = true
        }
    }
    single<CryptoEngine> { AndroidKeystoreEncryptionUtils() }
    single<SecureStorage> { AndroidSecureStorage(get()) }
    single { NetworkUtils(androidContext()) }
    single { DeviceInfoProvider(androidContext()) }
    single { AndroidVpnPlatform(androidContext()) }
}
