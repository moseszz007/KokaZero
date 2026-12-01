# Сборка KokaZero

## Что нужно

| Инструмент | Версия | Примечание |
|---|---|---|
| JDK | 17 | Android Studio ставит свой |
| Android SDK | 36 (compileSdk) | minSdk 26 |
| Android NDK | r28+ (28.0.13004108) | обязателен для 16 КБ страниц |
| CMake | 3.22+ | ставится через SDK Tools |
| Ninja | любая | ставится вместе с CMake |
| git | любая | для клонирования ZeroTierOne |
| Gradle | 8.14 (wrapper) | `gradlew` в репозитории |

`ANDROID_NDK_HOME` должен указывать на корень NDK.

## Шаг 1. Нативное ядро

```powershell
.\scripts\build-native.ps1 `
    -Ndk "C:\Android\Sdk\ndk\28.0.13004108" `
    -Abi "arm64-v8a","armeabi-v7a" `
    -Tag "v1.16.2"
```

Скрипт:

1. клонирует `zerotier/ZeroTierOne` нужного тега в `third_party/ZeroTierOne`;
2. конфигурирует CMake с тулчейном NDK и `EXT_OSDEP=ON`;
3. собирает `libZeroTierOneJNI.so`;
4. копирует результат в `core/src/main/jniLibs/<abi>/`.

Для эмулятора добавьте `x86_64`. Для всех ABI — без `-Abi`.

> Каталог `third_party/` и `jniLibs/*.so` в `.gitignore`: исходники ядра не
> коммитятся, они собираются из upstream. Это важно для лицензионной чистоты и
> для размера репозитория.

## Шаг 2. Приложение

```powershell
.\gradlew :app:assembleDebug
```

Артефакт: `app\build\outputs\apk\debug\app-debug.apk`.

Для release нужен свой keystore:

```powershell
# keystore.properties в корне (не коммитить!)
# storeFile=koka-release.jks
# storePassword=...
# keyAlias=koka
# keyPassword=...
```

## Шаг 3. Установка

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Телефон: иконка **KokaZero** в лаунчере.

Android TV: `adb connect <ip>:5555`, затем `adb install`. На ТВ приложение
появится в строке приложений благодаря `LEANBACK_LAUNCHER`; баннер — из
`res/drawable/banner.xml` (замените на PNG 320×180 перед публикацией в Play).

## Частые проблемы

**`UnsatisfiedLinkError: dlopen failed: library "libZeroTierOneJNI.so" not found`**
Не выполнен шаг 1 либо ABI не совпадает. Проверьте
`core/src/main/jniLibs/<abi>/libZeroTierOneJNI.so` и `adb shell getprop ro.product.cpu.abi`.

**`ZN8ZeroTier...undefined symbol` при сборке .so**
Собран только JNI без `zerotier-core`. Убедитесь, что CMakeLists подключает
`node`, `osdep` и `ext` (см. `native/CMakeLists.txt`).

**`cmake: command not found`**
Поставьте CMake через Android Studio → SDK Manager → SDK Tools → CMake, либо
добавьте его в `PATH`.

**Приложение показывает «Ядро не собрано»**
Это ожидаемое поведение без шага 1: UI полностью функционален, VPN просто не
может стартовать.

**VPN подключается, но нет доступа к узлам**
Проверьте, что узел авторизован в контроллере (Managed IPs на экране деталей),
и что сеть не блокирует UDP 9993. В логах: `adb logcat -s KokaVpnService KokaZtEngine KokaTun`.

## Проверка качества сборки

```powershell
# 16 KB alignment (Android 15+)
py -3 -c "import struct;print(open('core/src/main/jniLibs/arm64-v8a/libZeroTierOneJNI.so','rb').read(4))"
```

Проще — `llvm-readelf -l <so>` и убедиться, что у LOAD-сегментов `Align 0x4000`.
