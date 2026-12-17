package ir.amirhesambandegan.voidray.di

import ir.amirhesambandegan.voidray.data.mapper.ProfileEntityMapper
import ir.amirhesambandegan.voidray.data.mapper.SubscriptionEntityMapper
import ir.amirhesambandegan.voidray.data.mapper.UniversalConfigBuilder
import ir.amirhesambandegan.voidray.data.remote.parser.ShareLinkParser
import ir.amirhesambandegan.voidray.data.remote.parser.ShareLinkSerializer
import ir.amirhesambandegan.voidray.data.remote.parser.SubscriptionDecoder
import ir.amirhesambandegan.voidray.data.remote.ping.LatencyTester
import ir.amirhesambandegan.voidray.data.remote.subscription.SubscriptionFetcher
import ir.amirhesambandegan.voidray.engine.FlavorEngineProvider
import ir.amirhesambandegan.voidray.engine.api.EngineProvider
import ir.amirhesambandegan.voidray.engine.api.VpnEngineFactory
import org.koin.dsl.module

val engineModule = module {
    single { ShareLinkParser(get()) }
    single { ShareLinkSerializer() }
    single { SubscriptionDecoder(get(), get()) }
    single { SubscriptionFetcher() }
    single { LatencyTester() }
    single { UniversalConfigBuilder(get(), get()) }
    single { ProfileEntityMapper(get()) }
    single { SubscriptionEntityMapper(get()) }

    // Resolves to `src/singbox/.../FlavorEngineProvider` or `src/xray/.../FlavorEngineProvider`
    single<EngineProvider> { FlavorEngineProvider(get()) }
    single { VpnEngineFactory(get()) }
}
