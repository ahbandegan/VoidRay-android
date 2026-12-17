# راهنمای پیاده‌سازی VPN در VoidRay

این سند راهنمای فایل‌های لایه VPN در پروژه VoidRay است. ساختار بر پایه
Kotlin، Android `VpnService` و دو Engine مستقل (sing-box و Xray) طراحی
شده است.

> **وضعیت پیاده‌سازی:** این ساختار اسکلت معماری و مدیریت اولیه سرویس است؛
> تا زمانی که Adapterهای native به API واقعی نسخه‌های libbox و Xray متصل
> نشده‌اند، اتصال VPN عملیاتی نیست.

## 1. ساختار پکیج‌ها

``` text
vpn/
├── service/
│   ├── VoidRayVpnService.kt
│   ├── VpnNotificationManager.kt
│   ├── VpnConnectionManager.kt
│   ├── VpnServiceController.kt
│   ├── VpnStatsManager.kt
│   └── VpnConfigManager.kt
├── engine/
│   ├── VpnEngine.kt
│   ├── VpnEngineFactory.kt
│   ├── singbox/
│   │   └── SingBoxEngine.kt
│   └── xray/
│       └── XrayEngine.kt
├── receiver/
│   └── BootReceiver.kt
├── state/
│   ├── VpnConnectionState.kt
│   └── VpnStats.kt
└── model/
    ├── VpnConfig.kt
    └── VpnEngineType.kt
```

Package نمونه در کدها:

``` kotlin
ir.amirhesambandegan.voidray.vpn
```

اگر `applicationId` یا package اصلی پروژه متفاوت است، تمام importها و
نام سرویس در Manifest را با package واقعی هماهنگ کنید.

## 2. مسئولیت فایل‌ها

  -----------------------------------------------------------------------
  فایل                                مسئولیت
  ----------------------------------- -----------------------------------
  `VoidRayVpnService`                 مالک چرخه عمر VPN، ساخت TUN و اجرای
                                      foreground

  `VpnNotificationManager`            ساخت و به‌روزرسانی اعلان اتصال

  `VpnConnectionManager`              درخواست اتصال و قطع اتصال از لایه
                                      اپ

  `VpnServiceController`              API ساده برای فراخوانی سرویس و
                                      بررسی مجوز VPN

  `VpnStatsManager`                   نمونه‌برداری از آمار Engine

  `VpnConfigManager`                  ذخیره و بازیابی ساده پروفایل

  `VpnEngine`                         قرارداد مشترک Engineها

  `VpnEngineFactory`                  انتخاب Engine بر اساس نوع

  `SingBoxEngine`                     Adapter هسته sing-box

  `XrayEngine`                        Adapter هسته Xray

  `BootReceiver`                      دریافت رویداد Boot؛ نه اتصال خودکار
                                      بدون منطق تکمیلی

  `VpnConnectionState`                مدل وضعیت اتصال

  `VpnStats`                          مدل آمار ترافیک

  `VpnConfig`                         مدل پروفایل VPN

  `VpnEngineType`                     نوع Engine انتخابی
  -----------------------------------------------------------------------

## 3. وابستگی‌ها

وابستگی‌های زیر را در Version Catalog پروژه تعریف کنید و نسخه‌ها را با
نسخه‌های فعلی Kotlin و Android Gradle Plugin هماهنگ کنید:

``` kotlin
implementation(libs.androidx.core.ktx)
implementation(libs.kotlinx.coroutines.android)
```

اگر aliasهای بالا در `libs.versions.toml` وجود ندارند، آن‌ها را با
نام‌گذاری فعلی Version Catalog اضافه کنید. از تعریف نسخه‌های تکراری در چند
محل خودداری کنید.

## 4. تنظیم AndroidManifest.xml

مجوزهای پایه شبکه و سرویس را فقط متناسب با قابلیت‌های واقعاً استفاده‌شده
اضافه کنید:

``` xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

سرویس VPN باید داخل `<application>` قرار بگیرد:

``` xml
<service
    android:name=".vpn.service.VoidRayVpnService"
    android:permission="android.permission.BIND_VPN_SERVICE"
    android:exported="true">
    <intent-filter>
        <action android:name="android.net.VpnService" />
    </intent-filter>
</service>
```

نکات مهم:

-   `BIND_VPN_SERVICE` ویژگی `android:permission` روی خود Service است؛
    آن را به‌عنوان `<uses-permission>` تعریف نکنید.
-   کاربر باید مجوز VPN را با `VpnService.prepare(context)` تأیید کند.
-   مجوز اعلان در Android 13 به بعد در صورت نیاز باید در زمان اجرا
    درخواست شود.
-   نوع Foreground Service و مجوز متناظر آن را بر اساس `targetSdk`، نسخه
    Android و سیاست توزیع اپ بررسی کنید. صرفاً کپی‌کردن `specialUse` بدون
    بررسی شرایط و الزامات آن صحیح نیست.
-   `RECEIVE_BOOT_COMPLETED` و Receiver را فقط وقتی اضافه کنید که قابلیت
    مرتبط واقعاً پیاده‌سازی شده باشد.
-   برای انتخاب فایل کانفیگ از Storage Access Framework استفاده کنید؛
    معمولاً مجوز عمومی خواندن حافظه لازم نیست.

## 5. جریان مجوز و اتصال

1.  کاربر در UI یک پروفایل انتخاب می‌کند.
2.  اپ `VpnService.prepare(context)` را فراخوانی می‌کند.
3.  اگر نتیجه `null` باشد، مجوز قبلاً داده شده است و می‌توان ادامه داد.
4.  اگر Intent برگردد، آن را با Activity Result API اجرا کنید.
5.  فقط پس از تأیید کاربر، سرویس را با
    `ContextCompat.startForegroundService()` راه‌اندازی کنید.
6.  سرویس باید سریع اعلان foreground را نمایش دهد.
7.  سرویس رابط TUN را با `Builder.establish()` ایجاد می‌کند.
8.  File Descriptor رابط TUN و callback محافظت از Socket به Engine تحویل
    داده می‌شود.
9.  هنگام قطع اتصال، ابتدا Engine متوقف و منابع native آزاد شوند؛ سپس
    TUN بسته و foreground متوقف شود.

نمونه بررسی مجوز:

``` kotlin
val permissionIntent = VpnService.prepare(context)

if (permissionIntent != null) {
    vpnPermissionLauncher.launch(permissionIntent)
} else {
    vpnServiceController.connect(config)
}
```

در callback موفق Activity Result نیز `connect(config)` را اجرا کنید. در
صورت لغو کاربر، اتصال را شروع نکنید.

## 6. قرارداد Engine

هر Engine باید این عملیات را پیاده‌سازی کند:

``` kotlin
interface VpnEngine {
    suspend fun start(
        config: VpnConfig,
        tunFd: Int,
        protectSocket: (Int) -> Boolean
    )

    suspend fun stop()

    fun isRunning(): Boolean

    fun getStatistics(): VpnStats
}
```

### الزامات Adapter واقعی

**sing-box:** - نسخه و API دقیق `libbox` تولیدشده را مشخص کنید. -
Platform Interface موردنیاز sing-box را پیاده‌سازی کنید. - callback
محافظت از Socket را به `VpnService.protect(fd)` وصل کنید. - نحوه تحویل
TUN و مالکیت File Descriptor را مطابق API همان نسخه تنظیم کنید. - شروع،
توقف، خطاها و آمار را به قرارداد `VpnEngine` نگاشت کنید.

**Xray:** - مشخص کنید هسته Xray چگونه در پروژه بسته‌بندی شده است (JNI،
باینری یا روش دیگر). - مسیر انتقال بسته‌ها بین TUN و هسته را طراحی و
پیاده‌سازی کنید؛ اجرای صرف هسته Xray به‌تنهایی TUN را پردازش نمی‌کند. -
Socketهای خروجی را از VPN محافظت کنید تا loop ایجاد نشود. - توقف کامل
پردازش‌ها و آزادسازی منابع را تضمین کنید.

متدهای `start()` در Adapterهای نمونه تا زمان اتصال واقعی native عمداً
پیاده‌سازی عملیاتی ندارند. آن‌ها را به‌عنوان VPN آماده انتشار در نظر
نگیرید.

## 7. نکات حیاتی درباره TUN و شبکه

کد نمونه با آدرس `10.111.0.1/30`، مسیر IPv4 پیش‌فرض و DNS عمومی صرفاً
نمونه اولیه است. پیش از استفاده واقعی:

-   آدرس‌دهی TUN را با طراحی packet path و تنظیمات Engine هماهنگ کنید.
-   IPv6 را یا به‌درستی پشتیبانی و route کنید یا با سیاست روشن از نشت
    IPv6 جلوگیری کنید.
-   DNS را با DNS داخلی/خروجی Engine هماهنگ کنید.
-   برای جلوگیری از loop، تمام Socketهای خروجی هسته را با `protect()` از
    VPN خارج کنید.
-   رفتار reconnect، تغییر شبکه، حالت airplane و revoke شدن مجوز را
    مدیریت کنید.
-   از بستن File Descriptor تا زمانی که Engine هنوز از آن استفاده می‌کند
    خودداری کنید.
-   خطاهای native و شکست `Builder.establish()` را به وضعیت قابل مشاهده
    در UI تبدیل کنید.

## 8. همگام‌سازی وضعیت با UI

`VpnConnectionManager` نمونه اولیه فقط فرمان اتصال و قطع را ارسال می‌کند.
برای نمایش وضعیت واقعی، یک مسیر ارتباطی واحد اضافه کنید؛ پیشنهاد:

-   `VpnService` وضعیت را در یک Repository مشترک یا از طریق Binder منتشر
    کند.
-   UI وضعیت را از `StateFlow<VpnConnectionState>` مشاهده کند.
-   وضعیت Connected فقط پس از موفقیت واقعی شروع Engine منتشر شود.
-   خطاها و علت قطع اتصال به UI منتقل شوند.

از نگهداری دو وضعیت مستقل و ناسازگار در Service و UI خودداری کنید.

## 9. آمار ترافیک

`VpnStatsManager` فقط مقادیر ارائه‌شده توسط Engine را نمونه‌برداری می‌کند.
تا وقتی Engine آمار واقعی را گزارش نکند، مقادیر آن واقعی نیستند.

سرعت نمونه در کد ساده بر حسب بایت بر ثانیه محاسبه می‌شود. برای نمایش
مناسب می‌توانید آن را در UI به KB/s یا MB/s تبدیل کنید. اختلاف شمارنده‌ها
پس از reset یا restart باید مدیریت شود.

## 10. ذخیره امن پروفایل‌ها

`VpnConfigManager` نمونه ساده مبتنی بر SharedPreferences است و برای
نگهداری بلندمدت کانفیگ‌های حساس مناسب نیست.

برای نسخه نهایی:

-   اطلاعات پروفایل را در Room نگهداری کنید.
-   اطلاعات حساس را با کلید محافظت‌شده توسط Android Keystore رمزنگاری
    کنید.
-   از ثبت متن کامل کانفیگ، UUID، رمز عبور و کلیدها در Logcat خودداری
    کنید.
-   واردکردن فایل را از طریق Storage Access Framework انجام دهید.
-   هنگام حذف پروفایل، داده‌های حساس مرتبط را نیز پاک کنید.

## 11. چک‌لیست تست

### تست سرویس Android

-   [ ] مجوز VPN در اولین اتصال نمایش داده می‌شود.
-   [ ] لغو مجوز باعث شروع نشدن اتصال می‌شود.
-   [ ] سرویس پس از درخواست اتصال foreground می‌شود.
-   [ ] اعلان وضعیت صحیح را نمایش می‌دهد.
-   [ ] قطع اتصال منابع Engine و TUN را آزاد می‌کند.
-   [ ] revoke شدن مجوز باعث توقف اتصال می‌شود.

### تست Engine

-   [ ] کانفیگ پیش از ارسال به هسته اعتبارسنجی می‌شود.
-   [ ] TUN به شکل صحیح به Engine تحویل داده می‌شود.
-   [ ] Socket protection کار می‌کند و loop ایجاد نمی‌شود.
-   [ ] DNS و IPv4 درست کار می‌کنند.
-   [ ] IPv6 نشت ترافیک ندارد.
-   [ ] آمار ترافیک با داده واقعی هسته به‌روزرسانی می‌شود.
-   [ ] خطای شروع و توقف به UI منتقل می‌شود.

### تست پایداری

-   [ ] تغییر Wi-Fi به دیتای موبایل
-   [ ] قطع و وصل شبکه
-   [ ] قفل‌شدن صفحه
-   [ ] جابه‌جایی بین اپ‌ها
-   [ ] توقف اجباری اپ
-   [ ] خاموش و روشن شدن دستگاه، در صورت پشتیبانی از auto-connect

## 12. ترتیب پیشنهادی توسعه

1.  تثبیت مدل‌ها و قرارداد `VpnEngine`.
2.  تکمیل `VpnService` و چرخه مجوز/اعلان/ساخت TUN.
3.  اتصال واقعی `SingBoxEngine` به نسخه libbox موجود.
4.  تست DNS، IPv4، IPv6 و Socket protection.
5.  پیاده‌سازی گزارش آمار و ارتباط وضعیت با UI.
6.  اتصال Xray به مسیر TUN.
7.  ذخیره امن پروفایل‌ها و مدیریت subscription.
8.  پیاده‌سازی reconnect و تست پایداری.
9.  بررسی الزامات Foreground Service و انتشار.

------------------------------------------------------------------------

**یادآوری:** این راهنما معماری و مراحل توسعه را مشخص می‌کند. برای
نهایی‌کردن کد `SingBoxEngine` و `XrayEngine` باید API و نسخه دقیق
هسته‌هایی که در پروژه VoidRay استفاده می‌شوند بررسی شوند.
