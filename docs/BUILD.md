# Сборка KokaZero

## Что нужно

| Инструмент | Версия | Примечание |
|---|---|---|
| JDK | 17 | Android Studio ставит свой |
| Android SDK | 36 (compileSdk) | minSdk 26 |
| Android NDK | r28+ (проверено на 28.2.13676358) | обязателен для 16 КБ страниц |
| CMake | 3.22+ | `<sdk>\cmake\<ver>\bin` |
| Ninja | входит в пакет CMake | — |
| git | любая | для клонирования ZeroTierOne |
| Gradle | 8.14.3 (wrapper) | `gradlew` в репозитории |

`ANDROID_NDK_HOME` должен указывать на корень NDK.

> **Важно:** путь к проекту должен быть ASCII. NDK-тулчейн на Windows ломается
> на кириллице в пути (`C:\Users\user\Documents\Проект по умолчанию\...`), поэтому
> для сборки скопируйте проект, например, в `D:\KokaZeroBuild`.

## Шаг 1. Нативное ядро

```powershell
.\scripts\build-native.ps1 `
    -Ndk "D:\Android\Sdk\ndk\28.2.13676358" `
    -Abi "arm64-v8a","armeabi-v7a" `
    -Ref "dev"
```

Скрипт:

1. клонирует `zerotier/ZeroTierOne` (ветка `dev`, там же движок 1.16.2) в
   `third_party/ZeroTierOne`;
2. конфигурирует `native/CMakeLists.txt` с тулчейном NDK;
3. собирает `libZeroTierOneJNI.so`;
4. копирует результат в `core/src/main/jniLibs/<abi>/`.

### Почему не upstream-овый CMake

Верхнеуровневый `CMakeLists.txt` ZeroTierOne рассчитан на vcpkg, OpenSSL и сборку
полного демона с контроллером и HTTP-панелью. Мобильному клиенту нужен только
`node/` + JNI-обёртка, поэтому `native/CMakeLists.txt` компилирует:

- `node/*.cpp` (движок),
- `osdep/OSUtils.cpp`, `osdep/Http.cpp`,
- `java/jni/*.cpp` (мост `com.zerotier.sdk`),
- `ext/http-parser/http_parser.c`,
- заголовки vendored-зависимостей (`prometheus-cpp-lite`, `nlohmann`).

Флаг `ZT_EXTOSDEP=1` отключает создание kernel tap: кадры уходят в приложение
через JNI, как в официальном клиенте.

## Шаг 2. Приложение

```powershell
.\gradlew :app:assembleDebug
```

Артефакт: `app\build\outputs\apk\debug\app-debug.apk`.

Release:

```powershell
# keystore.properties в корне (не коммитить)
# storeFile=koka-release.jks
# storePassword=...
# keyAlias=koka
# keyPassword=...
.\gradlew :app:assembleRelease
```

## Шаг 3. Установка

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Телефон: иконка **KokaZero** в лаунчере.
Android TV: `adb connect <ip>:5555`, затем `adb install`; приложение появится в
строке приложений благодаря `LEANBACK_LAUNCHER`.

## Частые проблемы

**`library "libZeroTierOneJNI.so" not found`**
Не выполнен шаг 1 или ABI не совпадает. Проверьте
`core/src/main/jniLibs/<abi>/libZeroTierOneJNI.so` и
`adb shell getprop ro.product.cpu.abi`.

**`clang: error: version 'android26' in target triple ... is invalid`**
В `-DANDROID_PLATFORM` передан префикс `android`. Нужно просто `26`.

**`The source directory .../ext does not contain a CMakeLists.txt file`**
Собран старый вариант CMakeLists, который делал `add_subdirectory` на checkout.
Актуальный `native/CMakeLists.txt` компилирует исходники напрямую.

**`'prometheus/simpleapi.h' file not found`**
Потеряны include-пути `ext/prometheus-cpp-lite-1.0/{simpleapi,core}/include`.

**`bits/signal_types.h: duplicate member '_u'`**
В `target_include_directories` добавлены `${CMAKE_SYSROOT}/usr/include*` — так
делать нельзя, они конфликтуют с multiarch-путями NDK.

**Приложение показывает «Ядро не собрано»**
Ожидаемое поведение без шага 1: UI полностью работает, VPN не стартует.

## Проверка артефакта

```powershell
$ndk = "D:\Android\Sdk\ndk\28.2.13676358"
& "$ndk\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-readelf.exe" -l `
    core\src\main\jniLibs\arm64-v8a\libZeroTierOneJNI.so | Select-String LOAD
```

У всех LOAD-сегментов должно быть `0x4000` (16 КБ) — требование Android 15+.
