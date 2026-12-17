# VoidRay — Android Project Architecture

## 1. Project overview

**VoidRay** is a native Android VPN client built with Kotlin and Jetpack Compose. It is designed to support two independent VPN engines:

- **sing-box** through `libbox`
- **Xray-core** through `libXray`

The UI and business logic should not depend directly on either engine. Both engines should be accessed through a shared `VpnEngine` contract.

### Core principles

- Native Android development; no Kotlin Multiplatform requirement.
- Kotlin + Jetpack Compose.
- Clean Architecture-inspired separation of concerns.
- Engine-independent UI and domain logic.
- Android `VpnService` owns the VPN/TUN lifecycle.
- Separate product flavors for sing-box and Xray to avoid loading both native Go-based runtimes into the same app variant/process.
- Keep the initial Gradle setup manageable; package-based organization is sufficient before extracting separate Gradle modules.

## 2. Recommended project structure

The following uses `com.voidray` as an example package. Replace it if the actual application ID/package differs.

```text
VoidRay/
├── android/
│   ├── app/
│   │   ├── libs/
│   │   │   └── libXray.aar
│   │   ├── src/
│   │   │   ├── main/
│   │   │   │   ├── java/com/voidray/
│   │   │   │   │   ├── VoidRayApp.kt
│   │   │   │   │   ├── MainActivity.kt
│   │   │   │   │   ├── core/
│   │   │   │   │   │   ├── common/
│   │   │   │   │   │   ├── designsystem/
│   │   │   │   │   │   │   ├── theme/
│   │   │   │   │   │   │   ├── typography/
│   │   │   │   │   │   │   ├── components/
│   │   │   │   │   │   │   └── icons/
│   │   │   │   │   │   ├── security/
│   │   │   │   │   │   └── util/
│   │   │   │   │   ├── data/
│   │   │   │   │   │   ├── local/
│   │   │   │   │   │   │   ├── database/
│   │   │   │   │   │   │   │   ├── dao/
│   │   │   │   │   │   │   │   └── entity/
│   │   │   │   │   │   │   ├── preferences/
│   │   │   │   │   │   │   └── secure/
│   │   │   │   │   │   ├── remote/
│   │   │   │   │   │   │   ├── subscription/
│   │   │   │   │   │   │   └── parser/
│   │   │   │   │   │   ├── repository/
│   │   │   │   │   │   └── mapper/
│   │   │   │   │   ├── domain/
│   │   │   │   │   │   ├── model/
│   │   │   │   │   │   ├── repository/
│   │   │   │   │   │   ├── usecase/
│   │   │   │   │   │   └── engine/
│   │   │   │   │   ├── engine/
│   │   │   │   │   │   ├── api/
│   │   │   │   │   │   ├── singbox/
│   │   │   │   │   └── xray/
│   │   │   │   ├── feature/
│   │   │   │   │   ├── home/
│   │   │   │   │   ├── servers/
│   │   │   │   │   ├── profiles/
│   │   │   │   │   ├── statistics/
│   │   │   │   │   ├── settings/
│   │   │   │   │   └── about/
│   │   │   │   ├── navigation/
│   │   │   │   ├── service/
│   │   │   │   ├── di/
│   │   │   │   └── platform/
│   │   │   ├── singbox/
│   │   │   └── xray/
│   │   └── build.gradle.kts
│   ├── build.gradle.kts
│   ├── settings.gradle.kts
│   └── gradle/
│       └── libs.versions.toml
└── README.md
```

`libbox` may be supplied as a Maven/JitPack dependency or as a local AAR. Do not create a placeholder `libbox.aar` unless you actually downloaded/built that file. If using a local AAR, place it under `app/libs/`. The example above shows `libXray.aar` as a local AAR; adapt it to the actual artifact delivery method.

## 3. Package responsibilities

### `core/`

Shared infrastructure and reusable code:

```text
core/
├── common/
│   ├── Result.kt
│   ├── Error.kt
│   └── Constants.kt
├── designsystem/
│   ├── theme/
│   ├── typography/
│   ├── components/
│   └── icons/
├── security/
│   ├── SecureStorage.kt
│   └── EncryptionUtils.kt
└── util/
    ├── Logger.kt
    ├── NetworkUtils.kt
    └── Extensions.kt
```

Keep this package focused on genuinely shared concerns. Avoid turning it into a dumping ground.

### `domain/`

Contains application models, repository contracts, use cases, and the engine abstraction. It should not import Android UI classes or concrete sing-box/Xray SDK classes.

```text
domain/
├── model/
│   ├── Server.kt
│   ├── ProxyConfig.kt
│   ├── VpnStatus.kt
│   ├── VpnStatistics.kt
│   └── VpnEngineType.kt
├── repository/
│   ├── ServerRepository.kt
│   ├── ProfileRepository.kt
│   └── SettingsRepository.kt
├── usecase/
│   ├── ConnectVpnUseCase.kt
│   ├── DisconnectVpnUseCase.kt
│   ├── GetServersUseCase.kt
│   ├── ImportProfileUseCase.kt
│   └── GetStatisticsUseCase.kt
└── engine/
    └── VpnEngine.kt
```

### `engine/`

Contains the common engine API and engine-specific adapters.

```text
engine/
├── api/
│   ├── VpnEngine.kt
│   ├── VpnEngineFactory.kt
│   ├── EngineConfig.kt
│   └── EngineState.kt
├── singbox/
│   ├── SingBoxEngine.kt
│   ├── SingBoxConfigMapper.kt
│   ├── SingBoxController.kt
│   └── SingBoxErrorMapper.kt
└── xray/
    ├── XrayEngine.kt
    ├── XrayConfigMapper.kt
    ├── XrayController.kt
    └── XrayErrorMapper.kt
```

Example contract (adapt return types and lifecycle semantics as implementation details become clear):

```kotlin
interface VpnEngine {
    suspend fun initialize()
    suspend fun start(config: EngineConfig)
    suspend fun stop()
    fun observeState(): Flow<EngineState>
    suspend fun getStatistics(): VpnStatistics
    suspend fun release()
}
```

Use a single source of truth for connection state. Define how errors, initialization failures, reconnects, and engine shutdown are represented before implementing the concrete adapters.

### `data/`

Implements repository interfaces and owns persistence/parsing:

```text
data/
├── local/
│   ├── database/
│   │   ├── VoidRayDatabase.kt
│   │   ├── dao/
│   │   └── entity/
│   ├── preferences/
│   │   └── SettingsDataStore.kt
│   └── secure/
├── remote/
│   ├── subscription/
│   └── parser/
├── repository/
│   ├── ServerRepositoryImpl.kt
│   ├── ProfileRepositoryImpl.kt
│   └── SettingsRepositoryImpl.kt
└── mapper/
```

Use a local database for persisted profiles/servers and DataStore for app preferences. Store sensitive values carefully; do not log profile credentials, subscription URLs, or raw configuration secrets.

### `feature/`

Each user-facing feature owns its screen, state, ViewModel, and feature-specific components:

```text
feature/
├── home/
│   ├── HomeScreen.kt
│   ├── HomeViewModel.kt
│   ├── HomeState.kt
│   └── components/
├── servers/
│   ├── ServersScreen.kt
│   ├── ServersViewModel.kt
│   ├── ServersState.kt
│   └── components/
├── profiles/
│   ├── ProfilesScreen.kt
│   ├── ProfilesViewModel.kt
│   ├── ProfilesState.kt
│   ├── import/
│   └── components/
├── statistics/
│   ├── StatisticsScreen.kt
│   ├── StatisticsViewModel.kt
│   └── components/
├── settings/
│   ├── SettingsScreen.kt
│   ├── SettingsViewModel.kt
│   └── components/
└── about/
    ├── AboutScreen.kt
    └── AboutViewModel.kt
```

Keep Compose UI state separate from domain models. ViewModels should call use cases/repositories rather than talking directly to native engine SDKs.

### `service/`

Android VPN lifecycle integration:

```text
service/
├── VoidRayVpnService.kt
├── VpnNotificationManager.kt
├── VpnPermissionManager.kt
├── VpnServiceController.kt
└── VpnConnectionManager.kt
```

`VoidRayVpnService` extends Android `VpnService`. It is responsible for foreground-service lifecycle and coordinating the Android TUN interface with the selected engine. The exact TUN file-descriptor handoff differs by engine and must follow that engine's Android integration API. Do not assume the common interface alone handles this platform-specific detail.

### `navigation/`, `di/`, and `platform/`

```text
navigation/
├── VoidRayNavHost.kt
├── Routes.kt
└── BottomNavigation.kt

di/
├── AppModule.kt
├── DatabaseModule.kt
├── RepositoryModule.kt
├── EngineModule.kt
└── ServiceModule.kt

platform/
├── AndroidVpnPlatform.kt
├── NotificationPlatform.kt
└── DeviceInfoProvider.kt
```

Use the dependency-injection framework already selected by the project. Koin or Hilt can work; avoid adding both without a clear reason.

## 4. Engine separation with product flavors

The recommended initial setup is two product flavors:

- `singbox`: includes the sing-box integration.
- `xray`: includes the Xray integration.

This keeps the two native engine integrations out of the same app variant. It is a packaging/build separation; it does not by itself guarantee runtime isolation if both libraries are manually loaded into one process through another path.

Example:

```kotlin
android {
    flavorDimensions += "engine"

    productFlavors {
        create("singbox") {
            dimension = "engine"
            applicationIdSuffix = ".singbox"
            versionNameSuffix = "-singbox"
        }

        create("xray") {
            dimension = "engine"
            applicationIdSuffix = ".xray"
            versionNameSuffix = "-xray"
        }
    }
}
```

Attach each dependency to the matching flavor configuration:

```kotlin
dependencies {
    // Use this form if libbox is provided as a local AAR:
    add("singboxImplementation", files("libs/libbox.aar"))

    // Example for a local Xray AAR:
    add("xrayImplementation", files("libs/libXray.aar"))
}
```

If `libbox` was added from GitHub through a Maven/JitPack coordinate, use that actual dependency declaration instead of `files("libs/libbox.aar")`, and place it on the sing-box flavor configuration. The exact coordinate must match the repository/release instructions; do not guess it.

Build variants:

```powershell
.\gradlew assembleSingboxDebug
.\gradlew assembleXrayDebug
```

If the project does not define these flavors, the configurations `singboxImplementation` and `xrayImplementation` will not exist. Define the flavors before adding dependencies to those configurations.

## 5. Android manifest and VPN service

Declare the VPN service in the app manifest. A typical starting point is:

```xml
<service
    android:name=".service.VoidRayVpnService"
    android:permission="android.permission.BIND_VPN_SERVICE"
    android:exported="true">
    <intent-filter>
        <action android:name="android.net.VpnService" />
    </intent-filter>
</service>
```

Also configure foreground-service permissions/types and notification behavior according to the Android target SDK and current platform requirements. Verify the exact requirements for the project's target SDK before release.

## 6. Suggested implementation order

1. Create the package structure and verify the Gradle project syncs.
2. Set up Compose, app theme, typography, and shared UI components.
3. Define domain models and the `VpnEngine` contract.
4. Implement the Android `VpnService` lifecycle and VPN permission flow.
5. Integrate `libbox` and implement `SingBoxEngine`.
6. Integrate `libXray` and implement `XrayEngine`.
7. Implement profile parsing/import and persistence.
8. Build Home and server management screens.
9. Add traffic statistics and connection monitoring.
10. Complete settings, security hardening, and tests.

## 7. Future modularization

Do not split the project into many Gradle modules immediately. Start with the package structure above. Once the boundaries are stable, consider extracting modules such as:

```text
:app
:core:common
:core:designsystem
:core:domain
:core:data
:engine:api
:engine:singbox
:engine:xray
:feature:home
:feature:servers
:feature:profiles
:feature:statistics
:feature:settings
```

This is a future option, not a requirement for the first working build.

## 8. Important engineering notes

- Keep engine-specific SDK types inside their respective adapters.
- Do not let Compose screens call `libbox` or `libXray` directly.
- Treat VPN service lifecycle, TUN ownership, file descriptors, and native engine shutdown as explicit design concerns.
- Ensure only one engine is selected and started for a given app variant.
- Handle permission denial, invalid profiles, engine startup failure, unexpected process/service termination, and reconnect behavior.
- Never log credentials, subscription links, or sensitive configuration content.
- Add unit tests for parsers, config mappers, state transitions, and use cases; add device/instrumentation tests for VPN lifecycle.
- Review the licenses and redistribution obligations of sing-box and Xray-core before distributing VoidRay.

---

**Recommended first milestone:** get the two flavors syncing and building, then implement the shared engine API and a minimal VPN service lifecycle before building the full UI.
