# راهنمای اتصال UI (Jetpack Compose) به منطق VoidRay

این سند راهنمای عملی استفاده از تمام منطق پیاده‌سازی‌شده در لایه‌های `domain`، `data`، `services` و `di` داخل صفحات **Jetpack Compose** و **ViewModel**ها است.

> **قاعده طلایی:** در UI و ViewModelها هرگز مستقیماً سراغ `VoidRayVpnService`، `VoidRayDatabase`، `libbox` یا `libXray` نرو. همه‌چیز از طریق **UseCase**ها و helperهای ثبت‌شده در **Koin** در دسترس است و روی هر دو Flavor (`singbox` و `xray`) بدون تغییر در UI کار می‌کند.

---

## 1. فهرست کلاس‌های آماده تزریق با Koin

تمام این کلاس‌ها در [VoidRayApp.kt](app/src/main/java/ir/amirhesambandegan/voidray/VoidRayApp.kt) از طریق `allVoidRayModules` رجیستر شده‌اند:

| کلاس | نقش و کاربرد در UI |
|---|---|
| `ObserveVpnStateUseCase` | وضعیت زنده اتصال (`StateFlow<VpnConnectionState>`) |
| `ObserveVpnStatisticsUseCase` | آمار زنده سرعت و حجم مصرفی نشست فعلی (`StateFlow<VpnStatistics>`) |
| `ConnectVpnUseCase` | شروع اتصال به پروفایل انتخاب‌شده یا یک `profileId` مشخص |
| `DisconnectVpnUseCase` | قطع اتصال VPN و ذخیره خودکار آمار نشست در تاریخچه |
| `ToggleVpnUseCase` | اگر متصل است قطع می‌کند و اگر قطع است متصل می‌شود |
| `ReconnectVpnUseCase` | اتصال مجدد (مثلاً بعد از تغییر تنظیمات DNS/MTU) |
| `VpnPermissionManager` | بررسی/دریافت Intent مجوز VPN و مجوز اعلان Android 13+ |
| `GetProfilesUseCase` | مشاهده لیست سرورها (`Flow<List<ServerProfile>>`) و سرور انتخاب‌شده |
| `SelectProfileUseCase` | انتخاب یک سرور (با قابلیت reconnect خودکار اگر VPN روشن باشد) |
| `ImportProfileUseCase` | ایمپورت لینک (`vless://`, `vmess://`, `trojan://`, `ss://`, `hy2://`, `tuic://`, `wg://`)، متن چندخطی، Base64 یا JSON خام |
| `VpnConfigFileImporter` | ایمپورت فایل کانفیگ با Storage Access Framework (`Uri`) بدون نیاز به مجوز حافظه |
| `DeleteProfileUseCase` | حذف پروفایل (اگر همان سرور متصل باشد اول VPN را قطع می‌کند) |
| `ExportProfileUseCase` | خروجی گرفتن از پروفایل به‌صورت لینک یا JSON برای کپی/اشتراک‌گذاری |
| `TestProfileLatencyUseCase` | تست پینگ تکی (`testSingle`) یا گروهی موازی (`testAll`) و ذخیره خودکار در دیتابیس |
| `ManageSubscriptionUseCase` | افزودن، آپدیت تکی، آپدیت همه‌چیز و حذف اشتراک‌ها + خواندن سهمیه حجم و انقضا |
| `GetTrafficHistoryUseCase` | مشاهده لیست نشست‌های قبلی و مجموع مصرف کل یا از یک تاریخ مشخص |
| `ManageSettingsUseCase` | مشاهده و ویرایش همه تنظیمات (`AppSettings`) |
| `ObserveVpnLogsUseCase` | مشاهده لاگ‌های تصفیه‌شده (بدون لو رفتن UUID/رمز) و پاک کردن لاگ‌ها |
| `DeviceInfoProvider` | گرفتن اطلاعات دستگاه/نسخه/Flavor و لیست اپ‌های نصب‌شده برای Split Tunneling |
| `FormatExtensions` | تبدیل بایت به `KB/MB/GB`، سرعت به `KB/s` و زمان به `mm:ss` / `hh:mm:ss` |

---

## 2. نحوه ثبت ViewModelها در Koin

وقتی ViewModelهای خودت را ساختی، یک فایل مثلاً `di/ViewModelModule.kt` بساز و به `allVoidRayModules` اضافه کن:

```kotlin
package ir.amirhesambandegan.voidray.di

import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val viewModelModule = module {
    viewModel {
        HomeViewModel(
            observeVpnState = get(),
            observeVpnStatistics = get(),
            getProfiles = get(),
            connectVpn = get(),
            disconnectVpn = get(),
            toggleVpn = get(),
        )
    }
    // بقیه ViewModelها (ServersViewModel, SettingsViewModel, ...)
}
```

و در [UseCaseModule.kt](app/src/main/java/ir/amirhesambandegan/voidray/di/UseCaseModule.kt) آن را به `allVoidRayModules` اضافه کن.
بعد داخل Composable می‌توانی از `koinViewModel()` یا `koinInject()` استفاده کنی:

```kotlin
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
```

---

## 3. جریان مجوز VPN و اتصال (مهم‌ترین بخش HomeScreen)

قبل از اولین اتصال باید با `VpnPermissionManager` چک کنی که کاربر مجوز VPN را داده یا نه. همچنین روی Android 13+ می‌توانی مجوز `POST_NOTIFICATIONS` را بخواهی تا اعلان وضعیت و سرعت زنده نمایش داده شود.

```kotlin
@Composable
fun HomeRoute(
    viewModel: HomeViewModel = koinViewModel(),
    permissionManager: VpnPermissionManager = koinInject(),
) {
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val selectedProfile by viewModel.selectedProfile.collectAsStateWithLifecycle()

    // 1) لانچر دریافت مجوز VPN سیستم اندروید
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.connect()
        } else {
            // کاربر مجوز را رد کرد -> پیام مناسب در Snackbar نمایش بده
        }
    }

    // 2) لانچر اختیاری مجوز اعلان (Android 13+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // چه تایید شود چه نشود، اتصال VPN می‌تواند ادامه یابد
        val vpnIntent = permissionManager.prepareVpnIntent()
        if (vpnIntent != null) {
            vpnPermissionLauncher.launch(vpnIntent)
        } else {
            viewModel.connect()
        }
    }

    fun onConnectButtonClick() {
        if (vpnState.isActive) {
            viewModel.disconnect()
            return
        }

        val notifPermission = permissionManager.requiredNotificationPermissionOrNull()
        if (notifPermission != null) {
            notificationPermissionLauncher.launch(notifPermission)
            return
        }

        val vpnIntent = permissionManager.prepareVpnIntent()
        if (vpnIntent != null) {
            vpnPermissionLauncher.launch(vpnIntent)
        } else {
            viewModel.connect()
        }
    }

    // نمایش UI خودت با vpnState، stats، selectedProfile و onConnectButtonClick()
}
```

### نمونه کامل `HomeViewModel`

```kotlin
class HomeViewModel(
    observeVpnState: ObserveVpnStateUseCase,
    observeVpnStatistics: ObserveVpnStatisticsUseCase,
    getProfiles: GetProfilesUseCase,
    private val connectVpn: ConnectVpnUseCase,
    private val disconnectVpn: DisconnectVpnUseCase,
    private val toggleVpn: ToggleVpnUseCase,
) : ViewModel() {

    val vpnState: StateFlow<VpnConnectionState> = observeVpnState()
    val stats: StateFlow<VpnStatistics> = observeVpnStatistics()

    val selectedProfile: StateFlow<ServerProfile?> = getProfiles.observeSelected()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _errorMessage = MutableSharedFlow<String>()
    val errorMessage: SharedFlow<String> = _errorMessage.asSharedFlow()

    fun connect(profileId: String? = null) {
        viewModelScope.launch {
            connectVpn(profileId).onFailure { error ->
                _errorMessage.emit(error.message)
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            disconnectVpn()
        }
    }
}
```

### نمایش وضعیت‌ها و آمار زنده در Compose

```kotlin
val statusLabel = when (val s = vpnState) {
    VpnConnectionState.Disconnected -> "قطع"
    VpnConnectionState.Preparing -> "در حال بررسی مجوز..."
    is VpnConnectionState.Connecting -> "در حال اتصال به ${s.serverName}..."
    is VpnConnectionState.Connected -> "متصل به ${s.serverName} (${s.engineType.configKey})"
    is VpnConnectionState.Reconnecting -> "اتصال مجدد: ${s.reason}"
    is VpnConnectionState.Disconnecting -> "در حال قطع اتصال..."
    is VpnConnectionState.Error -> "خطا: ${s.message}"
}

val uploadSpeedText = FormatExtensions.formatSpeed(stats.uploadSpeedBytesPerSec)
val downloadSpeedText = FormatExtensions.formatSpeed(stats.downloadSpeedBytesPerSec)
val totalUploadText = FormatExtensions.formatBytes(stats.uploadBytes)
val totalDownloadText = FormatExtensions.formatBytes(stats.downloadBytes)
val durationText = FormatExtensions.formatDuration(stats.connectedDurationMs)
```

---

## 4. ایمپورت پروفایل (لینک، کلیپ‌بورد و فایل SAF)

### الف) ایمپورت از متن یا کلیپ‌بورد

`ImportProfileUseCase` به‌صورت خودکار تشخیص می‌دهد متن ورودی:
- لینک تکی (`vless://`, `vmess://`, `trojan://`, `ss://`, `hy2://`, `tuic://`, `wg://`, `socks5://`) است،
- یا لیست چندخطی از لینک‌هاست،
- یا یک رشته Base64 است،
- یا یک کانفیگ JSON خام برای sing-box یا Xray است.

```kotlin
viewModelScope.launch {
    when (val result = importProfile(clipboardText)) {
        is AppResult.Success -> {
            val count = result.value.importedProfiles.size
            val skipped = result.value.skippedCount
            // نمایش پیام: "$count سرور اضافه شد"
        }
        is AppResult.Failure -> {
            // نمایش خطا: result.error.message
        }
    }
}
```

### ب) ایمپورت فایل کانفیگ با Storage Access Framework (بدون مجوز حافظه)

```kotlin
val fileImporter: VpnConfigFileImporter = koinInject()
val scope = rememberCoroutineScope()

val filePickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
) { uri: Uri? ->
    if (uri != null) {
        scope.launch {
            when (val res = fileImporter.importFromUri(uri)) {
                is AppResult.Success -> { /* res.value.importedProfiles */ }
                is AppResult.Failure -> { /* res.error.message */ }
            }
        }
    }
}

// هنگام کلیک روی دکمه Import File:
filePickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
```

---

## 5. مدیریت لیست سرورها و تست پینگ

```kotlin
// مشاهده همه سرورها (سرور انتخاب‌شده همیشه بالاست)
val profiles: Flow<List<ServerProfile>> = getProfiles.observeAll()

// انتخاب یک سرور (اگر VPN متصل باشد خودکار روی سرور جدید reconnect می‌کند)
selectProfile(profileId = server.id, reconnectIfConnected = true)

// تست پینگ یک سرور
val pingRes = testProfileLatency.testSingle(server.id)
// نتیجه در دیتابیس هم آپدیت می‌شود -> server.latencyMs
// اگر server.latencyMs == null یعنی تست نشده
// اگر server.latencyMs == -1L یعنی غیرقابل دسترس (Timeout/Unreachable)
// اگر server.latencyMs >= 0L یعنی پینگ بر حسب میلی‌ثانیه

// تست پینگ همزمان همه سرورها (با همزمانی کنترل‌شده)
testProfileLatency.testAll()

// حذف سرور (اگر الان متصل باشد، اول VPN را امن قطع می‌کند)
deleteProfile(server.id)

// خروجی گرفتن از سرور برای کپی در کلیپ‌بورد یا ساخت QR Code
val exportedText = exportProfile(server.id).getOrNull()
```

---

## 6. مدیریت اشتراک‌ها (Subscriptions)

```kotlin
// مشاهده لیست اشتراک‌ها
val subscriptions: Flow<List<Subscription>> = manageSubscription.observeAll()

// افزودن اشتراک جدید و دریافت فوری سرورها + خواندن هدر Subscription-Userinfo
manageSubscription.addAndRefresh(
    name = "My Provider",
    url = "https://example.com/sub/...",
    autoUpdate = true,
    updateIntervalHours = 24,
)

// بروزرسانی یک اشتراک (سرورهای قبلی همین اشتراک جایگزین می‌شوند و انتخاب فعلی حفظ می‌شود)
manageSubscription.refresh(subscription.id)

// بروزرسانی همه اشتراک‌ها
manageSubscription.refreshAll()

// حذف اشتراک (به‌همراه سرورهایش)
manageSubscription.delete(subscription.id, deleteProfiles = true)
```

فیلدهای آماده در مدل `Subscription` برای نمایش در کارت اشتراک:
- `subscription.profileCount` (تعداد سرورها)
- `subscription.usedBytes` / `subscription.totalBytes` / `subscription.remainingBytes`
- `subscription.expireTimestamp` (Unix timestamp انقضا)
- `subscription.lastUpdatedAt` (زمان آخرین بروزرسانی)

---

## 7. صفحه آمار (Statistics) و لاگ‌ها

```kotlin
// تاریخچه ۵۰ نشست اخیر VPN
val sessions: Flow<List<TrafficRecord>> = getTrafficHistory.observeSessions(limit = 50)

// مجموع کل آپلود و دانلود تمام نشست‌ها
val totalSummary: Flow<TrafficSummary> = getTrafficHistory.observeTotalSummary()

// مجموع مصرف امروز (۲۴ ساعت گذشته)
val todayStart = System.currentTimeMillis() - 24L * 60 * 60 * 1000
val todaySummary: Flow<TrafficSummary> = getTrafficHistory.observeSummarySince(todayStart)

// پاک کردن تاریخچه
getTrafficHistory.clearHistory()

// مشاهده لاگ‌های زنده (تصفیه‌شده و امن)
val logs: StateFlow<List<VoidRayLogEntry>> = observeVpnLogs()
observeVpnLogs.clear()
```

---

## 8. صفحه تنظیمات (Settings) و Split Tunneling

```kotlin
// مشاهده تنظیمات به‌صورت Reactive
val settings: Flow<AppSettings> = manageSettings.observe()

// تغییر هر تنظیم (به‌صورت Atomic در DataStore ذخیره می‌شود)
manageSettings.update { current ->
    current.copy(
        autoConnectOnBoot = true,
        reconnectOnNetworkChange = true,
        ipv6Enabled = false,
        ipv6BlockLeak = true,
        bypassLan = true,
        dnsPrimary = "1.1.1.1",
        dnsSecondary = "8.8.8.8",
        mtu = 1500,
        enableSniffing = true,
        enableFakeDns = false,
        routingMode = RoutingMode.BYPASS_LAN,
        logLevel = LogLevelPreference.WARN,
    )
}

// بازگشت به تنظیمات پیش‌فرض
manageSettings.resetDefaults()
```

### انتخاب اپلیکیشن‌ها برای Split Tunneling

```kotlin
// گرفتن لیست اپ‌های نصب‌شده (پکیج خود VoidRay خودکار حذف شده تا loop ایجاد نشود)
val installedApps: List<InstalledAppInfo> = withContext(Dispatchers.IO) {
    deviceInfoProvider.getInstalledApps(includeSystemApps = false)
}

// ذخیره انتخاب کاربر
manageSettings.update { current ->
    current.copy(
        splitTunnelMode = SplitTunnelMode.EXCLUDE_APPS, // یا INCLUDE_APPS یا DISABLED
        splitTunnelPackages = selectedPackageNames,
    )
}
```

### صفحه درباره ما (About)

```kotlin
val deviceInfo: DeviceInfo = deviceInfoProvider.getDeviceInfo()
// deviceInfo.appVersionName, deviceInfo.flavorEngine ("singbox" یا "xray")
// همچنین از VpnRepository.getEngineVersion() می‌توانی نسخه دقیق هسته native را بگیری
```

---

## 9. مدیریت خطاها (`AppResult` و `AppError`)

تمام عملیات‌هایی که ممکن است خطا بدهند `AppResult<T>` برمی‌گردانند:

```kotlin
when (val res = connectVpn()) {
    is AppResult.Success -> { /* موفق */ }
    is AppResult.Failure -> when (val err = res.error) {
        is AppError.Permission -> { /* درخواست مجوز VPN */ }
        is AppError.Validation -> { /* مثلاً پروفایلی انتخاب نشده */ }
        is AppError.Parse -> { /* لینک یا JSON نامعتبر */ }
        is AppError.Network -> { /* خطای شبکه / HTTP */ }
        is AppError.UnsupportedEngine -> { /* این کانفیگ خام متعلق به Flavor دیگر است */ }
        is AppError.Engine -> { /* خطای هسته sing-box یا Xray */ }
        is AppError.Storage, is AppError.Crypto, is AppError.Unknown -> { /* نمایش err.message */ }
    }
}
```

---

## 10. استفاده از سیستم طراحی StarRay Dark System و Navigation 3

### توکن‌های دیزاین سیستم (`VoidRayTheme`)

پالت کامل، فونت‌های آفلاین (`Afacad Flux`، `Instrument Sans`، `Spline Sans Mono` با `tnum`)، شکل‌ها، فاصله‌گذاری و انیمیشن‌ها در `ui/theme/` ست شده‌اند:

```kotlin
// رنگ‌های Material 3 (پس‌زمینه #090D16، کارت #111827، کانتینر #161F30، Primary #06D6F0)
MaterialTheme.colorScheme.background
MaterialTheme.colorScheme.surface
MaterialTheme.colorScheme.surfaceContainer
MaterialTheme.colorScheme.surfaceContainerHigh
MaterialTheme.colorScheme.outlineVariant // برای Border 1dp ظریف کارت‌ها (#1E293B)

// رنگ‌های معنایی اختصاصی + گرادیانت برند
VoidRayTheme.colors.success
VoidRayTheme.colors.successContainer
VoidRayTheme.colors.warning
VoidRayTheme.colors.accentGradient // گرادیانت #06D6F0 -> #2563EB

// فونت Tabular Monospace برای سرعت، پینگ و تایمر بدون لرزش چیدمان
Text("48.2 MB/s", style = VoidRayTheme.mono.monoLg)
Text("24 ms", style = VoidRayTheme.mono.monoMd)

// فاصله‌گذاری و شکل‌ها
Modifier.padding(VoidRayTheme.spacing.pageMargin) // 16.dp
Modifier.clip(VoidRayTheme.shapes.md)             // 16.dp (کارت استاندارد)
Modifier.clip(VoidRayTheme.shapes.xl)             // 24.dp (کارت Hero)
Modifier.clip(VoidRayTheme.shapes.pill)           // قرصی کامل
```

### ناوبری Navigation 3 (`Home`, `Profiles`, `Settings`)

سه صفحه اصلی در مسیر `ui/screens/` قرار دارند و مستقیم به [VoidRayNavHost.kt](app/src/main/java/ir/amirhesambandegan/voidray/navigation/VoidRayNavHost.kt) وصل شده‌اند:
- [HomeScreen.kt](app/src/main/java/ir/amirhesambandegan/voidray/ui/screens/HomeScreen.kt)
- [ProfilesScreen.kt](app/src/main/java/ir/amirhesambandegan/voidray/ui/screens/ProfilesScreen.kt)
- [SettingsScreen.kt](app/src/main/java/ir/amirhesambandegan/voidray/ui/screens/SettingsScreen.kt)

کافی است UI خودت را داخل همین ۳ فایل بنویسی؛ انیمیشن جهت‌دار جابه‌جایی تب‌ها (`220ms` enter / `150ms` exit)، حفظ state صفحات، اسکوپ `ViewModel` در Navigation 3 و رفتار دکمه Back همه‌چیز آماده است. اگر صفحه فرعی جدیدی (مثل `SplitTunneling` یا `Logs`) خواستی اضافه کنی، یک `@Serializable data object` جدید داخل `VoidRayRoute` در [Routes.kt](app/src/main/java/ir/amirhesambandegan/voidray/navigation/Routes.kt) اضافه کن، در `entryProvider` داخل `VoidRayNavHost` ثبت کن و با `navigator.navigateTo(...)` بازش کن (نوار پایین خودکار مخفی می‌شود).

---

## 11. دستورات بیلد و تست دو Flavor

```powershell
# ساخت نسخه sing-box (با libbox 1.14.0)
.\gradlew assembleSingboxDebug

# ساخت نسخه Xray (با libXray.aar API v3)
.\gradlew assembleXrayDebug

# اجرای کل تست‌های واحد برای هر دو Flavor
.\gradlew testSingboxDebugUnitTest testXrayDebugUnitTest
```
