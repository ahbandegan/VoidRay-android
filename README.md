# VoidRay Android

Native Android multi-protocol VPN client for **VoidRay**, built with **Kotlin**, **Jetpack Compose Material 3**, **Navigation 3**, **Jetpack Glance**, **Room 3**, and **Koin**, featuring two side-by-side installable flavors (**`singbox`** and **`xray`**).

> Part of the [VoidRay](https://github.com/ahbandegan/VoidRay) multi-platform project (`VoidRay-desktop -> VoidRay <- VoidRay-android`).

## Flavors

| Flavor | Application ID | Core Engine |
| :--- | :--- | :--- |
| **`singbox`** | `ir.amirhesambandegan.voidray.singbox` | `libbox` (fetched via Maven/Gradle) |
| **`xray`** | `ir.amirhesambandegan.voidray.xray` | `libXray.aar` (placed in `app/libs/libXray.aar`) |

## Prerequisites (Xray Flavor Only)

`app/libs/libXray.aar` (~53 MB) is excluded from Git history to keep the repository lightweight. Before building the **`xray`** flavor on a fresh clone, download it into `app/libs/libXray.aar`:

```bash
mkdir -p app/libs
curl -fL -o app/libs/libXray.aar \
  https://github.com/ahbandegan/VoidRay/raw/v1.0.0/android/app/libs/libXray.aar
```

The **`singbox`** flavor resolves its native core automatically via Gradle and needs no manual download.

## Building & Testing (JDK 21)

```bash
# Run unit tests for both flavors
./gradlew testSingboxDebugUnitTest testXrayDebugUnitTest

# Build R8-optimized Release APKs
./gradlew assembleSingboxRelease
./gradlew assembleXrayRelease
```

## Repository Access

This repository is **public read-only** for transparency, auditing, and building from source. Push and write access are locked to the repository owner; you are free to clone, build, or fork the project under the MIT License.

## License

MIT License — see [LICENSE](LICENSE).
